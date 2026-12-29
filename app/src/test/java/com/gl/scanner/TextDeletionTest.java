package com.gl.scanner;
import android.app.*;import android.content.*;import android.os.*;import android.widget.*;import java.io.*;import java.nio.file.*;import java.nio.charset.*;import java.time.Duration;import java.util.*;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.android.controller.ActivityController;import org.robolectric.annotation.*;import static org.junit.Assert.*;import static org.robolectric.Shadows.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=28) @GraphicsMode(GraphicsMode.Mode.NATIVE)
public class TextDeletionTest {
 @Test public void deletingOpenTextDoesNotResurrectItOnAutosaveOrPause()throws Exception{
  Context context=RuntimeEnvironment.getApplication();String id=UUID.randomUUID()+".txt";File file=TextDocuments.file(context,id);file.getParentFile().mkdirs();Files.write(file.toPath(),"Текст для удаления".getBytes(StandardCharsets.UTF_8));File pdf=new File(context.getFilesDir(),"keep.pdf");Files.write(pdf.toPath(),new byte[]{1,2,3});
  ActivityController<TextDocumentActivity> controller=Robolectric.buildActivity(TextDocumentActivity.class,new Intent(context,TextDocumentActivity.class).putExtra("textId",id)).setup();TextDocumentActivity activity=controller.get();java.lang.reflect.Field field=TextDocumentActivity.class.getDeclaredField("editor");field.setAccessible(true);((EditText)field.get(activity)).setText("Правки перед удалением");
  java.lang.reflect.Method delete=TextDocumentActivity.class.getDeclaredMethod("deleteText");delete.setAccessible(true);delete.invoke(activity);org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();controller.pause().stop().destroy();shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));
  assertFalse(file.exists());assertFalse(new File(file+".bak").exists());assertFalse(new File(file+".new").exists());assertTrue(pdf.isFile());
 }
 @Test public void historyOffersDeleteAndRemovesOnlyChosenText()throws Exception{
  try(ActivityController<MainActivity> controller=Robolectric.buildActivity(MainActivity.class).setup()){
   MainActivity a=controller.get();String id=UUID.randomUUID()+".txt",keep=UUID.randomUUID()+".txt";File file=TextDocuments.file(a,id),other=TextDocuments.file(a,keep);file.getParentFile().mkdirs();Files.write(file.toPath(),"Удаляемый".getBytes(StandardCharsets.UTF_8));Files.write(other.toPath(),"Оставляемый".getBytes(StandardCharsets.UTF_8));
   a.textOptions(file,"Удаляемый");shadowOf(org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog()).clickOnItem(1);org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();shadowOf(Looper.getMainLooper()).idle();assertFalse(file.exists());assertTrue(other.isFile());
  }
 }
 @Test public void staleEditorCannotRestoreTextDeletedFromHistory()throws Exception{Context context=RuntimeEnvironment.getApplication();String id=UUID.randomUUID()+".txt";File file=TextDocuments.file(context,id);file.getParentFile().mkdirs();Files.write(file.toPath(),"Текст".getBytes(StandardCharsets.UTF_8));ActivityController<TextDocumentActivity> c=Robolectric.buildActivity(TextDocumentActivity.class,new Intent(context,TextDocumentActivity.class).putExtra("textId",id)).setup();TextDocuments.delete(context,id);c.pause().stop().destroy();shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(2));assertFalse(file.exists());}
 @Test public void pathTraversalIsRejected()throws Exception{try{TextDocuments.delete(RuntimeEnvironment.getApplication(),"../outside.txt");fail();}catch(IOException expected){}}
}
