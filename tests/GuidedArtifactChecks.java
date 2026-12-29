import com.gl.scanner.*;
import org.opencv.core.*;import org.opencv.imgproc.*;import org.opencv.imgcodecs.*;
import java.io.*;import java.nio.file.*;import java.util.*;

/** Regressions for seams, noisy false sharpness, clipping and original JPEG preservation. */
public final class GuidedArtifactChecks {
 static int checks;static void check(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 static void same(File a,File b,String label)throws Exception{check(Arrays.equals(Files.readAllBytes(a.toPath()),Files.readAllBytes(b.toPath())),label);}
 public static void main(String[] args)throws Exception{
  nu.pattern.OpenCV.loadLocally();File dir=new File(args[0]);dir.mkdirs();
  Mat clean=new Mat(2800,2100,CvType.CV_8UC3,Scalar.all(32));Imgproc.rectangle(clean,new Point(150,160),new Point(1950,2640),Scalar.all(245),-1);
  Random layout=new Random(741);for(int y=260;y<2600;y+=70){Imgproc.putText(clean,"GL "+layout.nextInt(99999999)+" Document "+y,new Point(210,y),Imgproc.FONT_HERSHEY_SIMPLEX,1.05,Scalar.all(15),2);for(int j=0;j<4;j++)Imgproc.circle(clean,new Point(220+layout.nextInt(1600),y+20),3+layout.nextInt(6),Scalar.all(40),-1);}
  File original=new File(dir,"original.jpg"),noiseFile=new File(dir,"noise.jpg"),croppedFile=new File(dir,"cropped.jpg"),out=new File(dir,"output.jpg");Imgcodecs.imwrite(original.getPath(),clean);
  Mat noisy=clean.clone();byte[] pixels=new byte[(int)(noisy.total()*3)];noisy.get(0,0,pixels);Random random=new Random(7001);for(int i=0;i<pixels.length;i++){int v=(pixels[i]&255)+(int)Math.round(random.nextGaussian()*28);pixels[i]=(byte)Math.max(0,Math.min(255,v));}noisy.put(0,0,pixels);Imgcodecs.imwrite(noiseFile.getPath(),noisy);
  float[] quad={150/2100f,160/2800f,1950/2100f,160/2800f,1950/2100f,2640/2800f,150/2100f,2640/2800f};
  try(GuidedEngine engine=new GuidedEngine()){
   check(engine.begin(original,quad,1200),"reference trackable");engine.finish(out);same(original,out,"initial output is original JPEG, even with legacy 1200 limit");
   check(engine.add(noiseFile),"noisy same page is trackable");engine.finish(out);same(original,out,"noise must not beat clean text or produce a mosaic");
   Mat sharp=new Mat();Imgproc.GaussianBlur(clean,sharp,new Size(3,3),.4);Mat h=Mat.eye(3,3,CvType.CV_64F);h.put(0,2,360);h.put(1,2,470);Mat cropped=new Mat();Imgproc.warpPerspective(sharp,cropped,h,clean.size());Imgcodecs.imwrite(croppedFile.getPath(),cropped);
   boolean partialTracked=engine.add(croppedFile);engine.finish(out);same(original,out,"clipped point must not replace complete page, even when it is rejected during registration");
   check(engine.count()==(partialTracked?3:2),"only registered point captures counted");sharp.release();h.release();cropped.release();
  }
  Mat decoded=Imgcodecs.imread(out.getPath());check(decoded.cols()==2100&&decoded.rows()==2800,"no series-only downsampling");decoded.release();clean.release();noisy.release();
  check(dir.listFiles((d,n)->n.startsWith("gl-guided-best-")).length==0,"working JPEGs removed on close");
  int[][] previews={{640,480},{1280,960},{1920,1440},{3840,2160}};check(CameraPolicy.preview(previews,4000,3000)==2,"use detailed aspect-matched preview");
  System.out.println("PASS: "+checks+" artifact/noise/clipping/resolution/cleanup/preview checks");
 }
}
