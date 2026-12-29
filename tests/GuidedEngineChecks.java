import com.gl.scanner.*;
import org.opencv.core.*;
import org.opencv.imgproc.Imgproc;
import org.opencv.imgcodecs.Imgcodecs;
import java.io.*;
import java.util.*;

public class GuidedEngineChecks {
 static int checks;
 static void check(boolean b,String msg){checks++;if(!b)throw new AssertionError(msg);}
 public static void main(String[] args)throws Exception{
  nu.pattern.OpenCV.loadLocally();File dir=new File(args[0]);dir.mkdirs();
  Mat ref=new Mat(1400,1000,CvType.CV_8UC3,new Scalar(44,51,39));Imgproc.rectangle(ref,new Point(120,110),new Point(880,1290),new Scalar(245,245,245),-1);
  Random random=new Random(741);for(int y=190;y<1200;y+=64){Imgproc.putText(ref,"GL "+y+"  Doc "+random.nextInt(999999),new Point(165,y),Imgproc.FONT_HERSHEY_SIMPLEX,.7,new Scalar(25,25,25),2);for(int k=0;k<4;k++)Imgproc.circle(ref,new Point(170+random.nextInt(640),y+20),3+random.nextInt(5),new Scalar(50,55,65),-1);}
  File original=new File(dir,"reference.jpg");Imgcodecs.imwrite(original.getPath(),ref);
  try(GuidedEngine engine=new GuidedEngine()){
   float[] q={.12f,.08f,.88f,.08f,.88f,.92f,.12f,.92f};check(engine.begin(original,q),"reference features");
   Mat h=Mat.eye(3,3,CvType.CV_64F);h.put(0,2,190);h.put(1,2,294);Mat moved=new Mat();Imgproc.warpPerspective(ref,moved,h,ref.size());Mat gray=new Mat();Imgproc.cvtColor(moved,gray,Imgproc.COLOR_BGR2GRAY);float[] dots=engine.track(gray);check(dots!=null,"tracking translated document");check(Math.abs(dots[0]-.5)<.025&&Math.abs(dots[1]-.5)<.025,"target remains anchored to paper");
   File point=new File(dir,"point.jpg");Imgcodecs.imwrite(point.getPath(),moved);check(engine.add(point),"translated photo registered");check(engine.count()==2,"registered photo counted");
   Mat blank=Mat.zeros(ref.rows(),ref.cols(),CvType.CV_8UC3);File unrelated=new File(dir,"blank.jpg");Imgcodecs.imwrite(unrelated.getPath(),blank);check(!engine.add(unrelated),"blank/unrelated photo rejected");check(engine.count()==2,"rejected photo not counted");
   for(int n=1;n<4;n++){
    double px=(n==1||n==2?.69:.31)*1000,py=(n>=2?.71:.29)*1400;
    double p=.000025,qv=-.000018,d=1+p*px+qv*py;
    Mat projective=Mat.eye(3,3,CvType.CV_64F);projective.put(0,0,1.02,.02,500*d-1.02*px-.02*py,-.01,1.01,700*d+.01*px-1.01*py,p,qv,1);
    Mat other=new Mat();Imgproc.warpPerspective(ref,other,projective,ref.size());other.convertTo(other,-1,.98+n*.01);File f=new File(dir,"point"+n+".jpg");Imgcodecs.imwrite(f.getPath(),other);check(engine.add(f),"perspective point "+n+" registered");other.release();projective.release();
   }
   check(engine.count()==5,"four points plus initial shot combined");
   File output=new File(dir,"combined.jpg");engine.finish(output);Mat combined=Imgcodecs.imread(output.getPath());check(combined.cols()==1000&&combined.rows()==1400,"combined page retains reference dimensions");Mat difference=new Mat();Core.absdiff(ref,combined,difference);Scalar mean=Core.mean(difference);double error=(mean.val[0]+mean.val[1]+mean.val[2])/3;System.out.println("Mean registration/fusion error: "+error);check(error<5,"aligned text must not become a panorama/stack");
   combined.release();difference.release();blank.release();gray.release();moved.release();h.release();
  }
  ref.release();
  AutoCaptureGate gate=new AutoCaptureGate();boolean[] done=new boolean[4];float[] centered={.5f,.5f,.8f,.2f,.8f,.8f,.2f,.8f};check(gate.update(centered,done,0)==-1,"not immediate");check(gate.update(centered,done,400)==-1,"wait while settling");check(gate.update(centered,done,800)==-1,"hold still in progress");check(gate.update(centered,done,1200)==0,"stable point requests capture");check(gate.update(centered,done,1300)==-1,"cooldown prevents duplicate");
  gate.reset();done[0]=true;check(gate.update(centered,done,3000)==-1,"completed point ignored");done[0]=false;check(gate.update(null,done,3200)==-1,"lost tracking never captures");
  gate=new AutoCaptureGate();for(int i=0;i<10;i++){float[] moving=centered.clone();moving[0]=.45f+i*.009f;check(gate.update(moving,done,i*200)==-1,"moving camera must not capture");}
  System.out.println("PASS: "+checks+" visual tracking, fusion, rejection and auto-capture checks");
 }
}
