package com.gl.scanner;
import ai.onnxruntime.*;
import org.opencv.core.*;
import org.opencv.imgproc.Imgproc;
import org.opencv.imgcodecs.Imgcodecs;
import java.io.*;
import java.nio.FloatBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;

/** Offline text detection + a Cyrillic recognizer trained on printed and handwritten lines. */
public final class OcrEngine implements AutoCloseable {
    public interface Progress {void update(int current,int total);}
    public interface Cancelled {boolean get();}
    public static final class Result {public final String text;public final int lines,uncertain;Result(String t,int l,int u){text=t;lines=l;uncertain=u;}}
    private static final class Box {Point[] points;double x,y,height;Box(Point[] p){points=p;for(Point a:p){x+=a.x/4;y+=a.y/4;}height=Math.max(distance(p[0],p[3]),distance(p[1],p[2]));}}
    private static final class Row {ArrayList<Box> boxes=new ArrayList<>();double y,height;Row(Box b){boxes.add(b);y=b.y;height=b.height;}}
    private final OrtEnvironment environment;
    private final OrtSession detector,recognizer;
    private final List<String> alphabet=new ArrayList<>();
    private final String detInput,recInput;
    public OcrEngine(File det,File rec,File keys)throws Exception {
        environment=OrtEnvironment.getEnvironment(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR);try{environment.setTelemetry(false);}catch(OrtException ignored){}
        OrtSession first=null,second=null;
        try(OrtSession.SessionOptions options=new OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(2);options.setInterOpNumThreads(1);options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);options.setSessionLogLevel(OrtLoggingLevel.ORT_LOGGING_LEVEL_ERROR);
            first=environment.createSession(det.getPath(),options);second=environment.createSession(rec.getPath(),options);
        }catch(Exception e){if(first!=null)first.close();if(second!=null)second.close();throw e;}
        detector=first;recognizer=second;detInput=detector.getInputNames().iterator().next();recInput=recognizer.getInputNames().iterator().next();
        alphabet.add("");alphabet.addAll(Files.readAllLines(keys.toPath(),StandardCharsets.UTF_8));alphabet.add(" ");
    }
    private static void check(Cancelled cancel)throws InterruptedIOException {if(cancel!=null&&cancel.get())throw new InterruptedIOException("Распознавание отменено");}
    public Result recognize(File image,Progress progress,Cancelled cancel)throws Exception {
        check(cancel);Mat source=Imgcodecs.imread(image.getPath());if(source.empty()){source.release();throw new IOException("Не удалось открыть страницу для распознавания");}
        try{
            List<Box> boxes=detect(source);check(cancel);List<Row> rows=rows(boxes);int regions=0;for(Row row:rows){row.boxes.sort(Comparator.comparingDouble(a->a.x));row.boxes=new ArrayList<>(lineGroups(row.boxes));regions+=row.boxes.size();}StringBuilder text=new StringBuilder();int processed=0,lines=0,uncertain=0;double previousY=0,previousHeight=0;
            for(Row row:rows){StringBuilder line=new StringBuilder();double score=0;int words=0;boolean lowConfidence=false;
                row.boxes.sort(Comparator.comparingDouble(a->a.x));
                for(Box box:row.boxes){check(cancel);Mat crop=crop(source,box.points);try{CtcDecoder.Text recognized=readLine(crop);if(!recognized.value.isEmpty()&&recognized.confidence>=.35){if(line.length()>0)line.append(' ');line.append(recognized.value);score+=recognized.confidence;words++;if(recognized.confidence<.85)lowConfidence=true;}}finally{crop.release();}processed++;if(progress!=null)progress.update(processed,regions);}
                if(line.length()>0){if(text.length()>0){text.append('\n');if(row.y-previousY>Math.max(previousHeight,row.height)*2.1)text.append('\n');}text.append(line);lines++;if(lowConfidence||score/Math.max(1,words)<.85)uncertain++;previousY=row.y;previousHeight=row.height;}
            }
            return new Result(text.toString(),lines,uncertain);
        }finally{source.release();}
    }
    public CtcDecoder.Text readLine(Mat image)throws Exception {
        return readPreparedLine(image,true);
    }
    private CtcDecoder.Text readPreparedLine(Mat image,boolean retry)throws Exception {
        Mat trimmed=trimLine(image);try{CtcDecoder.Text first=inferLine(trimmed);if(!retry||first.confidence>=.90)return first;Mat gray=new Mat(),enhanced=new Mat();org.opencv.imgproc.CLAHE contrast=Imgproc.createCLAHE(2.0,new Size(8,8));try{Imgproc.cvtColor(trimmed,gray,Imgproc.COLOR_BGR2GRAY);contrast.apply(gray,gray);Imgproc.cvtColor(gray,enhanced,Imgproc.COLOR_GRAY2BGR);CtcDecoder.Text second=inferLine(enhanced);return !second.value.isEmpty()&&second.confidence>first.confidence+.04?second:first;}finally{gray.release();enhanced.release();contrast.collectGarbage();contrast.clear();}}finally{trimmed.release();}
    }
    private CtcDecoder.Text inferLine(Mat image)throws Exception {
        int resizedWidth=Math.max(8,Math.min(3072,(int)Math.ceil(48.0*image.cols()/image.rows())));
        int width=Math.min(3072,Math.max(640,((int)Math.ceil(resizedWidth*1.5)+31)/32*32));
        Mat resized=new Mat();Imgproc.resize(image,resized,new Size(resizedWidth,48));float[] data=new float[3*48*width];byte[] pixels=new byte[resizedWidth*48*3];resized.get(0,0,pixels);resized.release();
        for(int y=0;y<48;y++)for(int x=0;x<resizedWidth;x++)for(int c=0;c<3;c++)data[c*48*width+y*width+x]=(pixels[(y*resizedWidth+x)*3+c]&255)/127.5f-1;
        try(OnnxTensor tensor=OnnxTensor.createTensor(environment,FloatBuffer.wrap(data),new long[]{1,3,48,width});OrtSession.Result result=recognizer.run(Collections.singletonMap(recInput,tensor))){float[][] probabilities=((float[][][])result.get(0).getValue())[0];CtcDecoder.Text greedy=CtcDecoder.decode(probabilities,alphabet);return greedy.confidence>=.90?greedy:CtcDecoder.beam(probabilities,alphabet);}
    }
    private List<Box> detect(Mat source)throws Exception {
        double scale=Math.min(1280.0/Math.min(source.cols(),source.rows()),1920.0/Math.max(source.cols(),source.rows()));int w=Math.max(32,(int)Math.round(source.cols()*scale/32)*32),h=Math.max(32,(int)Math.round(source.rows()*scale/32)*32);
        Mat resized=new Mat();Imgproc.resize(source,resized,new Size(w,h));byte[] pixels=new byte[w*h*3];resized.get(0,0,pixels);resized.release();float[] data=new float[3*w*h];for(int i=0;i<w*h;i++)for(int c=0;c<3;c++)data[c*w*h+i]=(pixels[i*3+c]&255)/127.5f-1;
        Mat probabilities=new Mat(),binary=new Mat(),hierarchy=new Mat(),kernel=new Mat();ArrayList<MatOfPoint> contours=new ArrayList<>();
        try{
            float[][] map;
            try(OnnxTensor tensor=OnnxTensor.createTensor(environment,FloatBuffer.wrap(data),new long[]{1,3,h,w});OrtSession.Result result=detector.run(Collections.singletonMap(detInput,tensor))){map=((float[][][][])result.get(0).getValue())[0][0];}
            int rows=map.length,cols=map[0].length;float[] flat=new float[rows*cols];byte[] threshold=new byte[rows*cols];for(int y=0;y<rows;y++)for(int x=0;x<cols;x++){flat[y*cols+x]=map[y][x];threshold[y*cols+x]=map[y][x]>.3?(byte)255:0;}
            probabilities=new Mat(rows,cols,CvType.CV_32FC1);probabilities.put(0,0,flat);binary=new Mat(rows,cols,CvType.CV_8UC1);binary.put(0,0,threshold);kernel=Mat.ones(2,2,CvType.CV_8UC1);Imgproc.dilate(binary,binary,kernel);Imgproc.findContours(binary,contours,hierarchy,Imgproc.RETR_LIST,Imgproc.CHAIN_APPROX_SIMPLE);
            ArrayList<Box> boxes=new ArrayList<>();for(MatOfPoint contour:contours){if(contour.rows()<3)continue;MatOfPoint2f polygon=new MatOfPoint2f(contour.toArray());RotatedRect rect;try{rect=Imgproc.minAreaRect(polygon);}finally{polygon.release();}if(Math.min(rect.size.width,rect.size.height)<3||rect.size.area()<12)continue;
                Point[] raw=new Point[4];rect.points(raw);Mat mask=Mat.zeros(rows,cols,CvType.CV_8UC1);MatOfPoint area=new MatOfPoint(raw);double score;try{Imgproc.fillConvexPoly(mask,area,Scalar.all(255));score=Core.mean(probabilities,mask).val[0];}finally{mask.release();area.release();}if(score<.5)continue;
                double delta=rect.size.area()*1.6/(2*(rect.size.width+rect.size.height));rect.size.width+=2*delta;rect.size.height+=2*delta;rect.points(raw);
                Point[] ordered=order(raw);for(Point p:ordered){p.x=Math.max(0,Math.min(source.cols()-1,p.x*source.cols()/cols));p.y=Math.max(0,Math.min(source.rows()-1,p.y*source.rows()/rows));}
                if(distance(ordered[0],ordered[1])<5||distance(ordered[0],ordered[3])<5)continue;boxes.add(new Box(ordered));
            }
            if(boxes.size()>500)throw new IOException("Слишком много мелких областей. Сними страницу ближе или раздели её на части.");return boxes;
        }finally{for(MatOfPoint c:contours)c.release();probabilities.release();binary.release();hierarchy.release();kernel.release();}
    }
    private static Mat trimLine(Mat image){
        Mat gray=new Mat(),mask=new Mat(),points=new Mat();try{Imgproc.cvtColor(image,gray,Imgproc.COLOR_BGR2GRAY);Imgproc.threshold(gray,mask,0,255,Imgproc.THRESH_BINARY_INV|Imgproc.THRESH_OTSU);Core.findNonZero(mask,points);if(points.empty())return image.clone();Rect box=Imgproc.boundingRect(points);int margin=Math.max(2,box.height/10);int top=Math.max(0,box.y-margin),bottom=Math.min(image.rows(),box.y+box.height+margin);if(bottom-top<5||bottom-top<image.rows()*.25)return image.clone();Mat part=image.submat(new Rect(0,top,image.cols(),bottom-top));try{return part.clone();}finally{part.release();}}finally{gray.release();mask.release();points.release();}
    }
    private static List<Box> lineGroups(List<Box> sorted){
        ArrayList<Box> result=new ArrayList<>(),group=new ArrayList<>();double right=0,height=0;
        for(Box box:sorted){double left=Arrays.stream(box.points).mapToDouble(p->p.x).min().orElse(box.x);if(!group.isEmpty()&&left-right>Math.max(height,box.height)*3){result.add(merge(group));group.clear();height=0;}
            group.add(box);right=Arrays.stream(box.points).mapToDouble(p->p.x).max().orElse(box.x);height=Math.max(height,box.height);}
        if(!group.isEmpty())result.add(merge(group));return result;
    }
    private static Box merge(List<Box> boxes){if(boxes.size()==1)return boxes.get(0);ArrayList<Point> points=new ArrayList<>();for(Box box:boxes)Collections.addAll(points,box.points);MatOfPoint2f all=new MatOfPoint2f();all.fromList(points);try{Point[] corners=new Point[4];Imgproc.minAreaRect(all).points(corners);return new Box(order(corners));}finally{all.release();}}
    private static List<Row> rows(List<Box> boxes){boxes.sort(Comparator.comparingDouble(a->a.y));ArrayList<Row> rows=new ArrayList<>();for(Box box:boxes){Row match=null;for(int i=rows.size()-1;i>=Math.max(0,rows.size()-3);i--){Row row=rows.get(i);if(Math.abs(box.y-row.y)<Math.min(box.height,row.height)*.5){match=row;break;}}if(match==null)rows.add(new Row(box));else{int count=match.boxes.size();match.y=(match.y*count+box.y)/(count+1);match.height=Math.max(match.height,box.height);match.boxes.add(box);}}return rows;}
    private static Point[] order(Point[] input){double cx=0,cy=0;for(Point p:input){cx+=p.x/4;cy+=p.y/4;}final double x=cx,y=cy;Arrays.sort(input,Comparator.comparingDouble(p->Math.atan2(p.y-y,p.x-x)));int first=0;for(int i=1;i<4;i++)if(input[i].x+input[i].y<input[first].x+input[first].y)first=i;Point[] result=new Point[4];for(int i=0;i<4;i++)result[i]=input[(first+i)%4];return result;}
    private static double distance(Point a,Point b){return Math.hypot(a.x-b.x,a.y-b.y);}
    private static Mat crop(Mat image,Point[] p){int w=Math.max(8,(int)Math.round(Math.max(distance(p[0],p[1]),distance(p[3],p[2])))),h=Math.max(8,(int)Math.round(Math.max(distance(p[0],p[3]),distance(p[1],p[2]))));MatOfPoint2f from=new MatOfPoint2f(p),to=new MatOfPoint2f(new Point(0,0),new Point(w-1,0),new Point(w-1,h-1),new Point(0,h-1));Mat transform=Imgproc.getPerspectiveTransform(from,to),result=new Mat();try{Imgproc.warpPerspective(image,result,transform,new Size(w,h),Imgproc.INTER_CUBIC,Core.BORDER_REPLICATE);if(h>w*1.5)Core.rotate(result,result,Core.ROTATE_90_CLOCKWISE);return result;}finally{from.release();to.release();transform.release();}}
    @Override public void close()throws OrtException{detector.close();recognizer.close();}
}
