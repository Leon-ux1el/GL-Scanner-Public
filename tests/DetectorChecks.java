import com.gl.scanner.Detector;
import java.util.*;
public class DetectorChecks {
    static int checks=0;
    static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
    static boolean inside(float x,float y,float[] q){for(int i=0;i<4;i++){int j=(i+1)%4;if((q[j*2]-q[i*2])*(y-q[i*2+1])-(q[j*2+1]-q[i*2+1])*(x-q[i*2])<0)return false;}return true;}
    static void page(float[] q,boolean shadow){int w=260,h=340;int[] p=new int[w*h];for(int y=0;y<h;y++)for(int x=0;x<w;x++){boolean paper=inside(x/(float)(w-1),y/(float)(h-1),q);int gray=paper?(shadow?195+(x*50/w):235):48;if(paper&&y>90&&y<250&&y%16<3&&x>75&&x<175)gray=55;p[y*w+x]=gray;}float[] found=Detector.detect(p,w,h);check(found!=null,"Page not found "+Arrays.toString(q));for(int i=0;i<8;i++)check(Math.abs(found[i]-q[i])<.045,"Corner mismatch "+Arrays.toString(found));check(Detector.valid(found),"Detected polygon invalid");}
    public static void main(String[] args){
        check(Detector.valid(Detector.full()),"Full frame invalid");
        check(!Detector.valid(new float[]{0,0,1,1,1,0,0,1}),"Crossed polygon accepted");
        check(!Detector.valid(new float[]{0,0,1,0,1,0,0,1}),"Duplicate corners accepted");
        check(!Detector.valid(new float[]{Float.NaN,0,1,0,1,1,0,1}),"NaN accepted");
        page(new float[]{.15f,.12f,.84f,.12f,.84f,.87f,.15f,.87f},false);
        page(new float[]{.25f,.08f,.87f,.17f,.76f,.92f,.10f,.78f},false);
        page(new float[]{.16f,.11f,.81f,.10f,.88f,.88f,.12f,.9f},true);
        int[] blank=new int[240*320];Arrays.fill(blank,235);check(Detector.detect(blank,240,320)==null,"Full white background must require manual crop");Arrays.fill(blank,24);check(Detector.detect(blank,240,320)==null,"Dark blank image detected as paper");
        System.out.println("PASS: "+checks+" geometry and automatic detection checks");
    }
}
