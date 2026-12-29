package com.gl.scanner;
import android.content.*;import java.io.*;import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import static org.junit.Assert.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=28)
public class OcrModelIntegrityTest {
 @Test public void truncatedCachedRecognizerIsReplacedAndValidCacheIsReused()throws Exception{
  Context c=RuntimeEnvironment.getApplication();File directory=new File(c.getFilesDir(),"ocr-models-s003");directory.mkdirs();File bad=new File(directory,"ru_handwriting.onnx");try(FileOutputStream out=new FileOutputStream(bad)){out.write(new byte[]{8,7,58});}
  File[] models=OcrModels.prepare(c);assertEquals(62762162L,models[1].length());assertEquals(4745517L,models[0].length());assertTrue(models[1].setLastModified(123456000L));OcrModels.prepare(c);assertEquals(123456000L,models[1].lastModified());
 }
}
