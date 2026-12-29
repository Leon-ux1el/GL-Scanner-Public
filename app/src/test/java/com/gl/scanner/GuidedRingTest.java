package com.gl.scanner;
import android.graphics.*;import android.os.*;import android.view.*;
import java.io.*;import java.lang.reflect.*;import java.time.Duration;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.annotation.*;
import static org.junit.Assert.*;import static org.robolectric.Shadows.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28,qualifiers="w360dp-h800dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class GuidedRingTest {
 @Test public void halfHoldDrawsArcAndLostTrackingClearsIt()throws Exception{
  try(ActivityController<CameraActivity> controller=Robolectric.buildActivity(CameraActivity.class).create()){
   CameraActivity activity=controller.get();float[] dots={.5f,.5f,.8f,.2f,.8f,.8f,.2f,.8f};
   set(activity,"guidedReady",true);set(activity,"liveDots",dots);AutoCaptureGate gate=(AutoCaptureGate)get(activity,"gate");
   View root=((ViewGroup)activity.findViewById(android.R.id.content)).getChildAt(0);InterfaceTest.layout(root);View guide=(View)get(activity,"guide");
   org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofSeconds(2));long now=SystemClock.elapsedRealtime();
   gate.update(dots,new boolean[4],now-600);gate.update(dots,new boolean[4],now-300);gate.update(dots,new boolean[4],now);set(activity,"trackedAt",now);
   assertEquals(.5f,gate.progress(SystemClock.elapsedRealtime()),.01f);Bitmap half=draw(guide);int cx=guide.getWidth()/2,cy=guide.getHeight()/2,r=ScannerUi.dp(activity,31);
   int green=half.getPixel(cx+r,cy),empty=half.getPixel(cx-r,cy);assertTrue(Color.green(green)>Color.green(empty)+50);
   File output=new File("build/guided-ring-half.png");try(FileOutputStream out=new FileOutputStream(output)){half.compress(Bitmap.CompressFormat.PNG,100,out);}half.recycle();
   gate.update(null,new boolean[4],SystemClock.elapsedRealtime());Bitmap cleared=draw(guide);assertTrue(Color.green(cleared.getPixel(cx+r,cy))<Color.green(green)-50);cleared.recycle();
  }
 }
 private Bitmap draw(View view){Bitmap b=Bitmap.createBitmap(view.getWidth(),view.getHeight(),Bitmap.Config.ARGB_8888);view.draw(new Canvas(b));return b;}
 private Object get(Object object,String name)throws Exception{Field field=CameraActivity.class.getDeclaredField(name);field.setAccessible(true);return field.get(object);}
 private void set(Object object,String name,Object value)throws Exception{Field field=CameraActivity.class.getDeclaredField(name);field.setAccessible(true);field.set(object,value);}
}
