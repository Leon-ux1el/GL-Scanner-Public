package com.gl.scanner;
import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public final class Session {
    public static class Page {
        String id; float[] corners=Detector.full();int mode=0,rotation=0;boolean detected=false;
        Page(String id){this.id=id;}
        Page copy(){Page n=new Page(id);n.corners=corners.clone();n.mode=mode;n.rotation=rotation;n.detected=detected;return n;}
    }
    final ArrayList<Page> pages=new ArrayList<>();final File dir;final AtomicFile state;
    Session(Context c){dir=new File(c.getFilesDir(),"draft");dir.mkdirs();state=new AtomicFile(new File(dir,"session.json"));}
    File source(Page p){return new File(dir,p.id+".jpg");}
    void load()throws Exception{
        pages.clear();if(!state.getBaseFile().exists())return;
        JSONArray a=new JSONArray(new String(state.readFully(),StandardCharsets.UTF_8));
        for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);String id=o.getString("id");if(!id.matches("[a-f0-9-]+"))continue;Page p=new Page(id);p.mode=o.optInt("mode");p.rotation=o.optInt("rotation");p.detected=o.optBoolean("detected");JSONArray q=o.getJSONArray("corners");for(int j=0;j<8;j++)p.corners[j]=(float)q.getDouble(j);if(Detector.valid(p.corners)&&source(p).isFile()){p.mode=Math.max(0,Math.min(ScanEngine.MODE_LABELS.length-1,p.mode));p.rotation=Math.floorMod(p.rotation,4);pages.add(p);}}
    }
    void save()throws Exception{
        JSONArray a=new JSONArray();for(Page p:pages){JSONObject o=new JSONObject();o.put("id",p.id);o.put("mode",p.mode);o.put("rotation",p.rotation);o.put("detected",p.detected);JSONArray q=new JSONArray();for(float v:p.corners)q.put(v);o.put("corners",q);a.put(o);}
        FileOutputStream out=null;try{out=state.startWrite();out.write(a.toString().getBytes(StandardCharsets.UTF_8));state.finishWrite(out);}catch(Exception e){if(out!=null)state.failWrite(out);throw e;}
    }
    Page add(android.graphics.Bitmap b)throws Exception{return add(b,98);}
    Page add(android.graphics.Bitmap b,int jpegQuality)throws Exception{
        Page p=new Page(UUID.randomUUID().toString());float[] q=ScanEngine.detect(b);if(q!=null){p.corners=q;p.detected=true;}
        ScanEngine.jpeg(b,source(p),jpegQuality);pages.add(p);try{save();}catch(Exception e){pages.remove(p);source(p).delete();throw e;}return p;
    }
    Page addNormalizedFile(File file)throws Exception{
        Page p=new Page(UUID.randomUUID().toString());android.graphics.Bitmap preview=ScanEngine.load(file,1200);
        try{float[] q=ScanEngine.detect(preview);if(q!=null){p.corners=q;p.detected=true;}}finally{preview.recycle();}
        File destination=source(p);try{try(InputStream in=new FileInputStream(file);OutputStream out=new FileOutputStream(destination)){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);}pages.add(p);try{save();}catch(Exception e){pages.remove(p);throw e;}return p;}catch(Exception e){destination.delete();throw e;}
    }
    void remove(int i)throws Exception {Page p=pages.remove(i);try{save();}catch(Exception e){pages.add(i,p);throw e;}source(p).delete();}
    void clear()throws Exception{ArrayList<Page> old=new ArrayList<>(pages);pages.clear();try{save();}catch(Exception e){pages.addAll(old);throw e;}for(Page p:old)source(p).delete();}
}
