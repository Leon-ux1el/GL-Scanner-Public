package com.gl.scanner;
import android.content.Context;import android.util.AtomicFile;import java.io.*;

final class TextDocuments {
    private TextDocuments(){}
    static File file(Context context,String id)throws IOException{
        if(id==null||!id.matches("[a-f0-9-]+\\.txt"))throw new IOException("Недопустимое имя текста");
        return new File(new File(context.getFilesDir(),"textdocs"),id);
    }
    static void delete(Context context,String id)throws IOException{
        File f=file(context,id);new AtomicFile(f).delete();
        for(String suffix:new String[]{"",".bak",".new"}){File part=new File(f.getPath()+suffix);if(part.exists()&&!part.delete())throw new IOException("Не удалось удалить текст");}
    }
}
