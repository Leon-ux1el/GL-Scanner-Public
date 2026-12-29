package com.gl.scanner;

import android.Manifest;
import android.graphics.*;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.time.Duration;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28,qualifiers="w360dp-h800dp-xxhdpi") @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class InterfaceTest {
 @Test public void homeIconsRemainAccessibleAndOpenCamera()throws Exception{
  try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
   MainActivity a=c.get();View root=a.root;
   root.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2200,View.MeasureSpec.EXACTLY));root.layout(0,0,1080,2200);
   Button camera=find(root,"Камера");assertNotNull(camera);assertEquals("Камера",camera.getText().toString());assertEquals("Камера",camera.getTooltipText());
   assertNotNull(find(root,"Качество"));assertNotNull(find(root,"Сохранённые PDF"));assertNotNull(find(root,"Текстовые документы"));
   captions(root);shot(root,"interface-home.png");camera.setPressed(true);shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(180));shot(root,"interface-pressed.png");camera.setPressed(false);
   shadowOf(a.getApplication()).grantPermissions(Manifest.permission.CAMERA);camera.performClick();assertEquals(CameraActivity.class.getName(),shadowOf(a).getNextStartedActivityForResult().intent.getComponent().getClassName());
  }
 }
 @Test public void editorToolsFitCompactWidthAndKeepSaveAction()throws Exception{
  try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
   MainActivity a=c.get();Bitmap bitmap=Bitmap.createBitmap(600,800,Bitmap.Config.ARGB_8888);bitmap.eraseColor(Color.WHITE);Session.Page page=a.session.add(bitmap);a.editorBitmap=bitmap;a.working=page.copy();a.editorIndex=0;a.editing=true;a.editorScreen();
   // Render the same editor controls used after decoding a page.
   View root=a.root;root.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2200,View.MeasureSpec.EXACTLY));root.layout(0,0,1080,2200);
   assertNotNull(find(root,"Готово"));assertNotNull(find(root,"Обработка: Цветной"));captions(root);shot(root,"interface-editor.png");
  }
 }
 @Test public void cameraAndTextActionsHaveReadableCaptions()throws Exception{
  shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.CAMERA);
  try(ActivityController<CameraActivity> c=Robolectric.buildActivity(CameraActivity.class).setup()){
   View root=((ViewGroup)c.get().findViewById(android.R.id.content)).getChildAt(0);layout(root);captions(root);shot(root,"interface-camera.png");
  }
  android.content.Context context=RuntimeEnvironment.getApplication();File dir=new File(context.getFilesDir(),"textdocs");dir.mkdirs();String id=java.util.UUID.randomUUID()+".txt";
  java.nio.file.Files.write(new File(dir,id).toPath(),"Распознанный текст документа. Проверь результат перед сохранением.".getBytes(java.nio.charset.StandardCharsets.UTF_8));
  android.content.Intent intent=new android.content.Intent(context,TextDocumentActivity.class).putExtra("textId",id);
  try(ActivityController<TextDocumentActivity> c=Robolectric.buildActivity(TextDocumentActivity.class,intent).setup()){
   View root=((ViewGroup)c.get().findViewById(android.R.id.content)).getChildAt(0);layout(root);captions(root);shot(root,"interface-text.png");
  }
 }
 static void layout(View root){root.measure(View.MeasureSpec.makeMeasureSpec(1080,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(2200,View.MeasureSpec.EXACTLY));root.layout(0,0,1080,2200);}
 static void captions(View root){if(root.getVisibility()!=View.VISIBLE)return;if(root instanceof ScannerUi.IconButton){Button b=(Button)root;assertFalse(b.getText().toString().trim().isEmpty());assertTrue(b.getHeight()>=ScannerUi.dp(b.getContext(),48));assertNotNull(b.getLayout());assertTrue(b.getLayout().getHeight()<=b.getHeight()-b.getPaddingTop()-b.getPaddingBottom());}if(root instanceof ViewGroup){ViewGroup group=(ViewGroup)root;for(int i=0;i<group.getChildCount();i++)captions(group.getChildAt(i));}}
 static Button find(View v,String label){if(v instanceof Button&&label.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return (Button)v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){Button b=find(g.getChildAt(i),label);if(b!=null)return b;}}return null;}
 static void shot(View root,String name)throws Exception{Bitmap image=Bitmap.createBitmap(root.getWidth(),root.getHeight(),Bitmap.Config.ARGB_8888);root.draw(new Canvas(image));File f=new File("build/"+name);try(FileOutputStream out=new FileOutputStream(f)){image.compress(Bitmap.CompressFormat.PNG,100,out);}image.recycle();}
}
