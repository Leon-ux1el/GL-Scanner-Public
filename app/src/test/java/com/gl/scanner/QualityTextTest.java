package com.gl.scanner;
import android.content.*;import android.graphics.*;import android.graphics.pdf.*;import android.os.*;import android.view.*;import android.widget.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.annotation.*;
import java.io.*;import java.nio.charset.StandardCharsets;import java.nio.file.Files;import java.util.*;
import static org.junit.Assert.*;import static org.robolectric.Shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=28) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class QualityTextTest {
 @Test public void highResolutionCaptureIsNotRecompressedOnImport()throws Exception{
  Context context=RuntimeEnvironment.getApplication();Session session=new Session(context);Bitmap b=Bitmap.createBitmap(3200,2400,Bitmap.Config.ARGB_8888);b.eraseColor(Color.WHITE);File photo=new File(context.getCacheDir(),"high-res.jpg");ScanEngine.jpeg(b,photo,100);b.recycle();byte[] before=Files.readAllBytes(photo.toPath());Session.Page page=session.addNormalizedFile(photo);assertArrayEquals(before,Files.readAllBytes(session.source(page).toPath()));BitmapFactory.Options options=new BitmapFactory.Options();options.inJustDecodeBounds=true;BitmapFactory.decodeFile(session.source(page).getPath(),options);assertEquals(3200,options.outWidth);assertEquals(2400,options.outHeight);
 }
 @Test public void cameraQualityChoicePersists(){try(ActivityController<MainActivity> c=Robolectric.buildActivity(MainActivity.class).setup()){
  MainActivity main=c.get();main.photoQualityDialog();android.app.AlertDialog dialog=org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog();org.robolectric.shadows.ShadowAlertDialog shadow=shadowOf(dialog);shadow.clickOnItem(PhotoQuality.MAXIMUM);assertEquals(PhotoQuality.MAXIMUM,main.getSharedPreferences(PhotoQuality.PREFS,0).getInt("quality",-1));
 }}
 @Test public void recognizedRussianTextCanBeEditedAndRestored()throws Exception{
  Context context=RuntimeEnvironment.getApplication();File dir=new File(context.getFilesDir(),"textdocs");dir.mkdirs();String id=UUID.randomUUID()+".txt";File text=new File(dir,id);Files.write(text.toPath(),"Мир меняется быстро".getBytes(StandardCharsets.UTF_8));Intent intent=new Intent(context,TextDocumentActivity.class).putExtra("textId",id);
  ActivityController<TextDocumentActivity> c=Robolectric.buildActivity(TextDocumentActivity.class,intent).setup();TextDocumentActivity activity=c.get();EditText edit=findEdit(activity.getWindow().getDecorView(),"Мир меняется быстро");assertNotNull(edit);edit.setText("Исправленный рукописный текст.");c.pause().stop().destroy();assertEquals("Исправленный рукописный текст.",new String(Files.readAllBytes(text.toPath()),StandardCharsets.UTF_8));
 }
 @Test public void printedPdfPaginatesRussianText()throws Exception{
  File out=new File("build/printed-text-check.pdf");out.getParentFile().mkdirs();StringBuilder text=new StringBuilder();for(int i=0;i<160;i++)text.append("Русский рукописный текст стал печатным. Строка ").append(i+1).append('.').append('\n');int pages;try(InputStream font=RuntimeEnvironment.getApplication().getAssets().open("fonts/GLSans.ttf")){pages=PrintedPdf.write(text.toString(),out,font);}assertTrue(pages>=3);byte[] bytes=Files.readAllBytes(out.toPath());assertTrue(bytes.length>1000);assertEquals("%PDF-",new String(bytes,0,5,StandardCharsets.US_ASCII));
 }
 private EditText findEdit(View v,String text){if(v instanceof EditText&&text.contentEquals(((EditText)v).getText()))return (EditText)v;if(v instanceof ViewGroup){ViewGroup g=(ViewGroup)v;for(int i=0;i<g.getChildCount();i++){EditText found=findEdit(g.getChildAt(i),text);if(found!=null)return found;}}return null;}
}
