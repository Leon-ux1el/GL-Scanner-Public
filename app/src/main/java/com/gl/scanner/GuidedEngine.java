package com.gl.scanner;

import org.opencv.core.*;
import org.opencv.features2d.*;
import org.opencv.calib3d.Calib3d;
import org.opencv.imgproc.Imgproc;
import org.opencv.imgcodecs.Imgcodecs;
import java.io.*;
import java.util.*;

/** Tracking uses small registered previews; output is one complete original JPEG, never a mosaic. */
public final class GuidedEngine implements AutoCloseable {
    private final ORB orb=ORB.create(1600,1.2f,8,19,0,2,ORB.HARRIS_SCORE,31,10);
    private final DescriptorMatcher matcher=DescriptorMatcher.create(DescriptorMatcher.BRUTEFORCE_HAMMING);
    private Mat reference;
    private File bestFile;
    private float[] documentQuad;
    private double bestScore;
    private int scoreWidth,scoreHeight;
    private Features trackingReference,photoReference;
    private final float[] targets=new float[8];
    private int photographs;
    private static final class Features implements AutoCloseable {
        Mat descriptors=new Mat();MatOfKeyPoint keys=new MatOfKeyPoint();int width,height;
        public void close(){descriptors.release();keys.release();}
    }
    public boolean begin(File file,float[] quad)throws IOException {return begin(file,quad,2400);}
    public boolean begin(File file,float[] quad,int limit)throws IOException {
        // The compatibility limit parameter no longer downsamples the delivered photograph.
        reference=analysis(file);
        documentQuad=Detector.valid(quad)?quad.clone():Detector.full();
        double width=Math.max(distance(documentQuad,0,1),distance(documentQuad,3,2));
        double height=Math.max(distance(documentQuad,0,3),distance(documentQuad,1,2));
        double scale=Math.min(1,1400.0/Math.max(width,height));
        scoreWidth=Math.max(32,(int)Math.round(width*scale));scoreHeight=Math.max(32,(int)Math.round(height*scale));
        bestScore=quality(reference,documentQuad);
        bestFile=File.createTempFile("gl-guided-best-",".jpg",file.getParentFile());copy(file,bestFile);photographs=1;
        Mat gray=new Mat();Imgproc.cvtColor(reference,gray,Imgproc.COLOR_BGR2GRAY);
        trackingReference=features(gray,640);photoReference=features(gray,1100);gray.release();
        float[] q=Detector.valid(quad)?quad:Detector.full();double[][] uv={{.25,.25},{.75,.25},{.75,.75},{.25,.75}};
        for(int i=0;i<4;i++){double u=uv[i][0],v=uv[i][1];targets[i*2]=(float)((1-u)*(1-v)*q[0]+u*(1-v)*q[2]+u*v*q[4]+(1-u)*v*q[6]);targets[i*2+1]=(float)((1-u)*(1-v)*q[1]+u*(1-v)*q[3]+u*v*q[5]+(1-u)*v*q[7]);}
        return trackingReference.keys.rows()>=24&&photoReference.keys.rows()>=24;
    }
    private Features features(Mat input,int limit){
        Mat gray=new Mat();if(input.channels()==1)input.copyTo(gray);else Imgproc.cvtColor(input,gray,Imgproc.COLOR_BGR2GRAY);
        if(Math.max(gray.cols(),gray.rows())>limit){double scale=limit/(double)Math.max(gray.cols(),gray.rows());Imgproc.resize(gray,gray,new Size(Math.round(gray.cols()*scale),Math.round(gray.rows()*scale)));}
        Features f=new Features();f.width=gray.cols();f.height=gray.rows();Mat mask=new Mat();try{orb.detectAndCompute(gray,mask,f.keys,f.descriptors);}finally{mask.release();gray.release();}return f;
    }
    private Mat match(Features source,Features destination){
        if(source.descriptors.empty()||destination.descriptors.empty()||destination.keys.rows()<18)return null;
        List<MatOfDMatch> groups=new ArrayList<>();ArrayList<Point> from=new ArrayList<>(),to=new ArrayList<>();KeyPoint[] a=source.keys.toArray(),b=destination.keys.toArray();
        try{matcher.knnMatch(source.descriptors,destination.descriptors,groups,2);HashSet<Integer> used=new HashSet<>();for(MatOfDMatch group:groups){DMatch[] pair=group.toArray();if(pair.length==2&&pair[0].distance<.72f*pair[1].distance&&pair[0].distance<70&&used.add(pair[0].trainIdx)){from.add(a[pair[0].queryIdx].pt);to.add(b[pair[0].trainIdx].pt);}}}finally{for(MatOfDMatch group:groups)group.release();}
        if(from.size()<18)return null;
        MatOfPoint2f src=new MatOfPoint2f(),dst=new MatOfPoint2f();src.fromList(from);dst.fromList(to);Mat mask=new Mat(),h=null;
        try{h=Calib3d.findHomography(src,dst,Calib3d.RANSAC,2.5,mask,1500,.995);if(h.empty()||Core.countNonZero(mask)<14||Core.countNonZero(mask)<from.size()*.50){h.release();return null;}
            byte[] inliers=new byte[from.size()];mask.get(0,0,inliers);double minX=Double.MAX_VALUE,minY=Double.MAX_VALUE,maxX=0,maxY=0;for(int i=0;i<from.size();i++)if(inliers[i]!=0){Point p=from.get(i);minX=Math.min(minX,p.x);maxX=Math.max(maxX,p.x);minY=Math.min(minY,p.y);maxY=Math.max(maxY,p.y);}
            if(maxX-minX<source.width*.12||maxY-minY<source.height*.12){h.release();return null;}
            double[] matrix=new double[9];h.get(0,0,matrix);for(double value:matrix)if(!Double.isFinite(value)){h.release();return null;}
            MatOfPoint2f corners=new MatOfPoint2f(new Point(0,0),new Point(source.width,0),new Point(source.width,source.height),new Point(0,source.height)),projected=new MatOfPoint2f();
            try{Core.perspectiveTransform(corners,projected,h);Point[] p=projected.toArray();double area=0;for(int i=0;i<4;i++){int j=(i+1)%4,k=(i+2)%4;double cross=(p[j].x-p[i].x)*(p[k].y-p[j].y)-(p[j].y-p[i].y)*(p[k].x-p[j].x);if(!Double.isFinite(cross)||cross<=0){h.release();return null;}area+=p[i].x*p[j].y-p[j].x*p[i].y;}area/=2;if(area<destination.width*destination.height*.12||area>destination.width*destination.height*8.0){h.release();return null;}}finally{corners.release();projected.release();}
            return h;
        }finally{src.release();dst.release();mask.release();}
    }
    /** Input grayscale has already been rotated to match the portrait preview. */
    public float[] track(Mat gray){
        if(trackingReference==null)return null;Features live=features(gray,640);Mat h=null;try{
            h=match(trackingReference,live);if(h==null)return null;
            Point[] dots=new Point[4];for(int i=0;i<4;i++)dots[i]=new Point(targets[i*2]*trackingReference.width,targets[i*2+1]*trackingReference.height);
            MatOfPoint2f src=new MatOfPoint2f(dots),dst=new MatOfPoint2f();try{Core.perspectiveTransform(src,dst,h);Point[] mapped=dst.toArray();float[] result=new float[8];for(int i=0;i<4;i++){result[i*2]=(float)(mapped[i].x/live.width);result[i*2+1]=(float)(mapped[i].y/live.height);if(!Float.isFinite(result[i*2])||!Float.isFinite(result[i*2+1]))return null;}return result;}finally{src.release();dst.release();}
        }finally{if(h!=null)h.release();live.close();}
    }
    /** Register every point for tracking, but only replace output with a sharper, complete page. */
    public boolean add(File file)throws IOException {
        if(photographs>=5)throw new IOException("Все точки уже сняты");
        Mat photo=analysis(file);Features current=null;Mat h=null;
        try{
            current=features(photo,1100);h=match(photoReference,current);if(h==null)return false;
            float[] quad=mappedQuad(h,current);
            if(quad!=null){
                double candidate=quality(photo,quad);
                // A substantial gain is required. Sensor noise is not treated as useful detail.
                if(candidate>bestScore*1.12+.20){copy(file,bestFile);bestScore=candidate;}
            }
            photographs++;return true;
        }finally{photo.release();if(current!=null)current.close();if(h!=null)h.release();}
    }
    private float[] mappedQuad(Mat h,Features current){
        Point[] points=new Point[4];for(int i=0;i<4;i++)points[i]=new Point(documentQuad[i*2]*(photoReference.width-1),documentQuad[i*2+1]*(photoReference.height-1));
        MatOfPoint2f from=new MatOfPoint2f(points),to=new MatOfPoint2f();
        try{Core.perspectiveTransform(from,to,h);Point[] mapped=to.toArray();float[] q=new float[8];double area=0;
            for(int i=0;i<4;i++){q[i*2]=(float)(mapped[i].x/(current.width-1));q[i*2+1]=(float)(mapped[i].y/(current.height-1));
                // A clipped point photograph may guide focus; it must never replace a full page.
                if(q[i*2]<-.006||q[i*2]>1.006||q[i*2+1]<-.006||q[i*2+1]>1.006)return null;
                int j=(i+1)%4;area+=mapped[i].x*mapped[j].y-mapped[j].x*mapped[i].y;
                q[i*2]=Math.max(0,Math.min(1,q[i*2]));q[i*2+1]=Math.max(0,Math.min(1,q[i*2+1]));
            }
            return Detector.valid(q)&&area*.5>=current.width*current.height*.15?q:null;
        }finally{from.release();to.release();}
    }
    private double distance(float[] q,int a,int b){return Math.hypot((q[a*2]-q[b*2])*reference.cols(),(q[a*2+1]-q[b*2+1])*reference.rows());}
    private Mat analysis(File file)throws IOException{
        Mat image=Imgcodecs.imread(file.getPath());if(image.empty()){image.release();throw new IOException("Не удалось прочитать снимок");}
        if(Math.max(image.cols(),image.rows())>2200){double scale=2200.0/Math.max(image.cols(),image.rows());Imgproc.resize(image,image,new Size(Math.round(image.cols()*scale),Math.round(image.rows()*scale)),0,0,Imgproc.INTER_AREA);}return image;
    }
    private double quality(Mat image,float[] q){
        MatOfPoint2f src=new MatOfPoint2f(new Point(q[0]*(image.cols()-1),q[1]*(image.rows()-1)),new Point(q[2]*(image.cols()-1),q[3]*(image.rows()-1)),new Point(q[4]*(image.cols()-1),q[5]*(image.rows()-1)),new Point(q[6]*(image.cols()-1),q[7]*(image.rows()-1)));
        MatOfPoint2f dst=new MatOfPoint2f(new Point(0,0),new Point(scoreWidth-1,0),new Point(scoreWidth-1,scoreHeight-1),new Point(0,scoreHeight-1));
        Mat transform=Imgproc.getPerspectiveTransform(src,dst),gray=new Mat(),page=new Mat(),smooth=new Mat(),gx=new Mat(),gy=new Mat(),magnitude=new Mat(),residual=new Mat(),flat=new Mat();
        try{
            Imgproc.cvtColor(image,gray,Imgproc.COLOR_BGR2GRAY);Imgproc.warpPerspective(gray,page,transform,new Size(scoreWidth,scoreHeight),Imgproc.INTER_LINEAR,Core.BORDER_REPLICATE);
            page.convertTo(page,CvType.CV_32F);Imgproc.GaussianBlur(page,smooth,new Size(5,5),1.2);
            Imgproc.Sobel(smooth,gx,CvType.CV_32F,1,0,3);Imgproc.Sobel(smooth,gy,CvType.CV_32F,0,1,3);Core.magnitude(gx,gy,magnitude);
            Core.absdiff(page,smooth,residual);Core.compare(magnitude,Scalar.all(16),flat,Core.CMP_LT);
            double noise=Core.countNonZero(flat)>page.total()*.1?Core.mean(residual,flat).val[0]:0;
            Core.subtract(magnitude,Scalar.all(noise*4+3),magnitude);Imgproc.threshold(magnitude,magnitude,0,0,Imgproc.THRESH_TOZERO);
            Core.multiply(magnitude,magnitude,magnitude);return Core.mean(magnitude).val[0];
        }finally{src.release();dst.release();transform.release();gray.release();page.release();smooth.release();gx.release();gy.release();magnitude.release();residual.release();flat.release();}
    }
    private static void copy(File input,File output)throws IOException{
        File temp=new File(output.getPath()+".part");
        try{try(InputStream in=new FileInputStream(input);FileOutputStream out=new FileOutputStream(temp)){byte[] bytes=new byte[65536];int n;while((n=in.read(bytes))!=-1)out.write(bytes,0,n);out.getFD().sync();}
            if(!temp.renameTo(output))throw new IOException("Не удалось сохранить чёткий снимок");
        }finally{temp.delete();}
    }
    public int count(){return photographs;}
    public void finish(File output)throws IOException {if(bestFile==null||!bestFile.isFile())throw new IOException("Снимок не найден");copy(bestFile,output);}
    @Override public void close(){if(reference!=null)reference.release();if(bestFile!=null){bestFile.delete();new File(bestFile.getPath()+".part").delete();}if(trackingReference!=null)trackingReference.close();if(photoReference!=null)photoReference.close();orb.clear();matcher.clear();reference=null;bestFile=null;trackingReference=null;photoReference=null;}
}
