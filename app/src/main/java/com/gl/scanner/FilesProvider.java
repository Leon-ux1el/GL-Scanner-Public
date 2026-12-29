package com.gl.scanner;
import android.content.*;
import android.database.*;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import java.io.*;

/** Grants access only to the dedicated capture file and exported PDFs. */
public class FilesProvider extends ContentProvider {
    public boolean onCreate(){return true;}
    public static Uri capture(){return Uri.parse("content://com.gl.scanner.files/capture.jpg");}
    public static Uri pdf(String name){return Uri.parse("content://com.gl.scanner.files/pdf/"+Uri.encode(name));}
    private File resolve(Uri u)throws FileNotFoundException{
        File root=getContext().getFilesDir();
        if("/capture.jpg".equals(u.getPath()))return new File(root,"capture.jpg");
        if(u.getPathSegments().size()==2&&"pdf".equals(u.getPathSegments().get(0))){
            String name=u.getLastPathSegment();
            if(name!=null&&!name.contains("/")&&!name.contains("\\")&&name.endsWith(".pdf")&&!name.contains(".."))return new File(new File(root,"exports"),name);
        }
        throw new FileNotFoundException("Недопустимый файл");
    }
    public ParcelFileDescriptor openFile(Uri u,String mode)throws FileNotFoundException{
        File f=resolve(u);
        if(mode.equals("r"))return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY);
        if(!"/capture.jpg".equals(u.getPath()))throw new FileNotFoundException("Только чтение");
        if(!mode.equals("w")&&!mode.equals("rw")&&!mode.equals("rwt"))throw new FileNotFoundException("Режим недоступен");
        return ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_WRITE|ParcelFileDescriptor.MODE_CREATE|(mode.equals("rw")?0:ParcelFileDescriptor.MODE_TRUNCATE));
    }
    public String getType(Uri u){return "/capture.jpg".equals(u.getPath())?"image/jpeg":"application/pdf";}
    public Cursor query(Uri u,String[] projection,String s,String[] a,String order){
        try{File f=resolve(u);String[] cols=projection==null?new String[]{OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE}:projection;MatrixCursor c=new MatrixCursor(cols);Object[] row=new Object[cols.length];for(int i=0;i<cols.length;i++)row[i]=cols[i].equals(OpenableColumns.DISPLAY_NAME)?f.getName():cols[i].equals(OpenableColumns.SIZE)?f.length():null;c.addRow(row);return c;}catch(Exception e){return null;}
    }
    public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
    public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
    public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
