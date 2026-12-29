package com.gl.scanner;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.pdf.PdfRenderer;
import android.media.ExifInterface;
import android.os.*;
import java.io.*;
import java.util.concurrent.atomic.AtomicReference;

public class ScannerInstrumentation extends Instrumentation {
    int checks=0;
    void check(boolean b,String s){checks++;if(!b)throw new AssertionError(s);}
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){Bundle result=new Bundle();try{
        Context ctx=getTargetContext();
        Bitmap white=Bitmap.createBitmap(100,140,Bitmap.Config.ARGB_8888);white.eraseColor(Color.WHITE);Bitmap whiteGray=ScanEngine.render(white,Detector.full(),0,1,400);check(Color.red(whiteGray.getPixel(40,40))>240,"blank white page remains white in grayscale");white.recycle();whiteGray.recycle();
        Bitmap raw=Bitmap.createBitmap(700,1000,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(raw);c.drawColor(Color.rgb(40,55,44));Paint paint=new Paint(3);paint.setColor(Color.WHITE);Path path=new Path();path.moveTo(130,80);path.lineTo(600,140);path.lineTo(570,900);path.lineTo(70,850);path.close();c.drawPath(path,paint);paint.setColor(Color.BLACK);paint.setTextSize(30);for(int y=240;y<780;y+=60)c.drawText("GL Scanner - PDF check",145,y,paint);
        float[] q=ScanEngine.detect(raw);check(q!=null,"automatic detection on real bitmap");
        Bitmap gray=ScanEngine.render(raw,q,0,1,1500);check(gray.getWidth()<700&&gray.getHeight()<1000,"perspective crop dimensions");int px=gray.getPixel(gray.getWidth()/2,gray.getHeight()/2);check(Color.red(px)==Color.green(px)&&Color.green(px)==Color.blue(px),"grayscale channels");gray.recycle();
        Bitmap bw=ScanEngine.render(raw,q,1,2,1500);check(bw.getWidth()>bw.getHeight(),"90 degree rotation");for(int y=0;y<bw.getHeight();y+=19)for(int x=0;x<bw.getWidth();x+=19){int v=Color.red(bw.getPixel(x,y));check(v==0||v==255,"binary filter");}bw.recycle();
        File exif=new File(ctx.getCacheDir(),"exif-test.jpg");ScanEngine.jpeg(raw,exif);ExifInterface e=new ExifInterface(exif.getPath());e.setAttribute(ExifInterface.TAG_ORIENTATION,"6");e.saveAttributes();Bitmap decoded=ScanEngine.load(exif,2800);decoded=ScanEngine.orient(decoded,exif);check(decoded.getWidth()==1000&&decoded.getHeight()==700,"EXIF orientation");decoded.recycle();exif.delete();
        MainActivity activity=(MainActivity)startActivitySync(new Intent(ctx,MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        runOnMainSync(()->{try{activity.session.clear();activity.session.add(raw);activity.session.add(raw);activity.home();}catch(Exception err){throw new RuntimeException(err);}});raw.recycle();
        Session reopened=new Session(ctx);reopened.load();check(reopened.pages.size()==2,"draft persisted");check(Detector.valid(reopened.pages.get(0).corners),"corners persisted");
        runOnMainSync(()->activity.edit(0));waitIdle(activity);check(activity.editing,"editor opened");
        runOnMainSync(()->{activity.working.mode=2;activity.working.rotation=1;activity.renderPreview();});waitIdle(activity);check(activity.previewBitmap!=null,"preview rendered");check(activity.previewBitmap.getWidth()>activity.previewBitmap.getHeight(),"preview rotated");
        runOnMainSync(activity::commitEdit);check(!activity.editing,"editor committed");reopened.load();check(reopened.pages.get(0).mode==2&&reopened.pages.get(0).rotation==1,"edit settings persisted");
        runOnMainSync(()->{activity.quality=0;activity.export("Integration_check");});waitIdle(activity);check(activity.lastPdf!=null&&activity.lastPdf.length()>100,"PDF saved");
        File pdf=activity.lastPdf;try(FileInputStream in=new FileInputStream(pdf)){byte[] header=new byte[5];check(in.read(header)==5&&new String(header).equals("%PDF-"),"PDF header");}
        try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(pdf,ParcelFileDescriptor.MODE_READ_ONLY);PdfRenderer renderer=new PdfRenderer(fd)){check(renderer.getPageCount()==2,"multipage PDF");for(int i=0;i<2;i++){try(PdfRenderer.Page p=renderer.openPage(i)){Bitmap rendered=Bitmap.createBitmap(p.getWidth(),p.getHeight(),Bitmap.Config.ARGB_8888);p.render(rendered,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);check(rendered.getWidth()>500,"PDF render size");rendered.recycle();}}}
        try(InputStream in=ctx.getContentResolver().openInputStream(FilesProvider.pdf(pdf.getName()))){check(in!=null&&in.read()==37,"PDF sharing provider");}
        boolean denied=false;try{ctx.getContentResolver().openInputStream(android.net.Uri.parse("content://com.gl.scanner.files/pdf/..%2Fsession.json"));}catch(FileNotFoundException err){denied=true;}check(denied,"provider traversal blocked");
        result.putString("stream","PASS: "+checks+" checks; editor, EXIF, filters, persisted draft, PDF export + rendering, provider. PDF="+pdf.getName());finish(Activity.RESULT_OK,result);
    }catch(Throwable err){result.putString("stream","FAIL after "+checks+" checks: "+android.util.Log.getStackTraceString(err));finish(Activity.RESULT_CANCELED,result);}}
    void waitIdle(MainActivity activity)throws Exception{for(int i=0;i<300;i++){final boolean[] active={true};runOnMainSync(()->active[0]=activity.busy);if(!active[0]){waitForIdleSync();return;}Thread.sleep(100);}throw new AssertionError("Task did not finish");}
}
