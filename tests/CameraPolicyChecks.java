import com.gl.scanner.CameraPolicy;
public final class CameraPolicyChecks {
 static int checks;
 static void check(boolean ok,String label){checks++;if(!ok)throw new AssertionError(label);}
 public static void main(String[] args){
  check(CameraPolicy.previewRotation(90,0,false)==90,"portrait preview");
  check(CameraPolicy.jpegRotation(90,0,false)==90,"portrait JPEG");
  check(CameraPolicy.previewRotation(90,90,false)==0,"landscape preview");
  check(CameraPolicy.jpegRotation(90,90,false)==180,"landscape JPEG");
  for(int sensor:new int[]{0,90,180,270})for(int display:new int[]{0,90,180,270})for(boolean front:new boolean[]{false,true}){
   int p=CameraPolicy.previewRotation(sensor,display,front),j=CameraPolicy.jpegRotation(sensor,display,front);
   check(p>=0&&p<360&&p%90==0,"valid preview rotation");check(j>=0&&j<360&&j%90==0,"valid JPEG rotation");
  }
  int[][] pictures={{640,480},{3264,2448},{4000,3000},{8000,6000},{1920,1080}};
  check(CameraPolicy.picture(pictures)==1,"8MP picture choice");
  int[][] previews={{1920,1080},{1280,720},{1440,1080},{640,480}};
  check(CameraPolicy.preview(previews,3264,2448)==2,"preview matching document ratio");
  check(CameraPolicy.picture(new int[][]{{640,480}})==0,"small-camera fallback");
  check(CameraPolicy.picture(new int[][]{})==-1,"missing sizes");
  int[][] tallPreviews={{1920,1080},{1280,720}};
  check(CameraPolicy.picture(new int[][]{{4000,3000},{4000,2250}},tallPreviews,1)==1,"match capture to wide-only preview when resolution is comparable");
  check(CameraPolicy.picture(new int[][]{{4000,3000},{1920,1080}},tallPreviews,1)==0,"avoid drastic JPEG resolution loss");
  check(CameraPolicy.preview(new int[][]{{352,288},{640,480}},4000,3000)==1,"prefer proportional preview even at a small size");
  for(int w:new int[]{360,480,1080})for(int h:new int[]{320,700,1920})for(double ratio:new double[]{.75,9.0/16,4.0/3,16.0/9}){
   int[] fit=CameraPolicy.fit(w,h,ratio);check(fit[0]<=w&&fit[1]<=h,"preview stays in frame");check(Math.abs(fit[0]/(double)fit[1]-ratio)<.01,"preview not stretched");
  }
  System.out.println("PASS: "+checks+" camera size, rotation and aspect-ratio checks");
 }
}
