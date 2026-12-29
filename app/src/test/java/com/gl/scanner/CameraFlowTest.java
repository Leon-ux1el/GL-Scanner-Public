package com.gl.scanner;
import android.Manifest;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import java.io.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=28)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CameraFlowTest {
 @Test public void cameraOpensInsideOurApp(){
  try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
   MainActivity app=controller.get();shadowOf(app.getApplication()).grantPermissions(Manifest.permission.CAMERA);
   app.camera();org.robolectric.shadows.ShadowActivity.IntentForResult started=shadowOf(app).getNextStartedActivityForResult();
   assertNotNull(started);assertEquals(CameraActivity.class.getName(),started.intent.getComponent().getClassName());assertNull(started.intent.getAction());assertEquals(101,started.requestCode);
  }
 }
 @Test public void requestsPermissionBeforeOpeningCamera(){
  try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
   MainActivity app=controller.get();shadowOf(app.getApplication()).denyPermissions(Manifest.permission.CAMERA);app.camera();assertArrayEquals(new String[]{Manifest.permission.CAMERA},shadowOf(app).getLastRequestedPermission().requestedPermissions);Intent permission=shadowOf(app).getNextStartedActivity();assertNotNull(permission);assertEquals("android.content.pm.action.REQUEST_PERMISSIONS",permission.getAction());assertEquals(201,shadowOf(app).getLastRequestedPermission().requestCode);assertNull(shadowOf(app).getNextStartedActivity());
  }
 }
 @Test public void galleryDoesNotNeedCameraPermission(){
  try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
   MainActivity app=controller.get();shadowOf(app.getApplication()).denyPermissions(Manifest.permission.CAMERA);app.gallery();assertEquals(Intent.ACTION_OPEN_DOCUMENT,shadowOf(app).getNextStartedActivity().getAction());
  }
 }
 @Test public void denialDoesNotOpenExternalCamera(){
  try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
   MainActivity app=controller.get();app.onRequestPermissionsResult(201,new String[]{Manifest.permission.CAMERA},new int[]{PackageManager.PERMISSION_DENIED});assertNull(shadowOf(app).getNextStartedActivity());assertNotNull(org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog());
  }
 }
 @Test public void builtInCameraScreenCreatesCaptureControls(){
  shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.CAMERA);
  try(ActivityController<CameraActivity> controller=Robolectric.buildActivity(CameraActivity.class).setup()){
   assertTrue(containsText(controller.get().getWindow().getDecorView(),"Сфотографировать"));assertTrue(containsText(controller.get().getWindow().getDecorView(),"Съёмка по четырём точкам"));
  }
 }
 private boolean containsText(android.view.View view,String text){if(text.contentEquals(view.getContentDescription()==null?"":view.getContentDescription())||(view instanceof android.widget.TextView&&text.contentEquals(((android.widget.TextView)view).getText())))return true;if(view instanceof android.view.ViewGroup){android.view.ViewGroup group=(android.view.ViewGroup)view;for(int i=0;i<group.getChildCount();i++)if(containsText(group.getChildAt(i),text))return true;}return false;}
 @Test public void adaptiveIconFillsLauncherMask()throws Exception{
  Context app=RuntimeEnvironment.getApplication();Drawable icon=app.getApplicationInfo().loadIcon(app.getPackageManager());assertTrue(icon instanceof AdaptiveIconDrawable);AdaptiveIconDrawable adaptive=(AdaptiveIconDrawable)icon;assertNotNull(adaptive.getBackground());assertNotNull(adaptive.getForeground());
  Bitmap bitmap=Bitmap.createBitmap(360,360,Bitmap.Config.ARGB_8888);adaptive.setBounds(0,0,360,360);adaptive.draw(new Canvas(bitmap));assertTrue(Color.alpha(bitmap.getPixel(180,10))>0);assertTrue(Color.green(bitmap.getPixel(180,180))>0);File file=new File("build/icon-preview.png");file.getParentFile().mkdirs();try(FileOutputStream out=new FileOutputStream(file)){bitmap.compress(Bitmap.CompressFormat.PNG,100,out);}bitmap.recycle();
 }
}
