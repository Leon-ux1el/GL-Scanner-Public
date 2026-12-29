package com.gl.scanner;
import android.content.*;import android.graphics.*;import android.media.ExifInterface;
import java.io.*;import java.nio.file.*;import org.junit.*;import org.junit.runner.RunWith;
import org.robolectric.*;import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class) @Config(sdk=28) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class CaptureQualityTest {
 @Test public void normalizedCameraJpegKeepsItsOriginalBytes()throws Exception{
  Context c=RuntimeEnvironment.getApplication();File original=new File(c.getCacheDir(),"camera.jpg"),out=new File(c.getCacheDir(),"normalized.jpg");
  Bitmap b=Bitmap.createBitmap(4000,3000,Bitmap.Config.ARGB_8888);b.eraseColor(Color.WHITE);Canvas canvas=new Canvas(b);Paint p=new Paint();p.setColor(Color.BLACK);p.setTextSize(36);canvas.drawText("Document detail 12345",100,150,p);ScanEngine.jpeg(b,original,98);b.recycle();
  ScanEngine.normalizeCapture(original,out,4000,98);assertArrayEquals(Files.readAllBytes(original.toPath()),Files.readAllBytes(out.toPath()));
 }
 @Test public void rotatedCaptureIsPhysicallyOrientedOnce()throws Exception{
  Context c=RuntimeEnvironment.getApplication();File original=new File(c.getCacheDir(),"rotated.jpg"),out=new File(c.getCacheDir(),"portrait.jpg");Bitmap b=Bitmap.createBitmap(800,600,Bitmap.Config.ARGB_8888);b.eraseColor(Color.WHITE);ScanEngine.jpeg(b,original);b.recycle();
  ExifInterface exif=new ExifInterface(original.getPath());exif.setAttribute(ExifInterface.TAG_ORIENTATION,"6");exif.saveAttributes();ScanEngine.normalizeCapture(original,out,4000,98);
  BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeFile(out.getPath(),bounds);assertEquals(600,bounds.outWidth);assertEquals(800,bounds.outHeight);
 }
}
