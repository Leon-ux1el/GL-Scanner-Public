package com.gl.scanner;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

/** Streams JPEG pages to PDF 1.4, retaining only the current page in memory. */
public final class JpegPdf implements Closeable {
    private final OutputStream out;private final long[] offsets;private final int pages;private int added;private long position;private boolean finished;
    public JpegPdf(File file,int pageCount)throws IOException {
        if(pageCount<1||pageCount>50)throw new IllegalArgumentException("Недопустимое число страниц");
        pages=pageCount;offsets=new long[3+pageCount*3];out=new BufferedOutputStream(new FileOutputStream(file));write("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n");
    }
    private void write(String s)throws IOException{byte[] bytes=s.getBytes(StandardCharsets.ISO_8859_1);write(bytes);}
    private void write(byte[] bytes)throws IOException{out.write(bytes);position+=bytes.length;}
    private void object(int id,String value)throws IOException{offsets[id]=position;write(id+" 0 obj\n"+value+"\nendobj\n");}
    public void add(byte[] jpeg,int pixelWidth,int pixelHeight,int pageWidth,int pageHeight,int margin)throws IOException{
        if(finished||added>=pages)throw new IOException("PDF уже завершён");
        if(jpeg==null||jpeg.length<3||pixelWidth<1||pixelHeight<1)throw new IOException("Пустая страница");
        int page=3+added*3,content=page+1,image=page+2;
        double scale=Math.min((pageWidth-margin*2.0)/pixelWidth,(pageHeight-margin*2.0)/pixelHeight),w=pixelWidth*scale,h=pixelHeight*scale,x=(pageWidth-w)/2,y=(pageHeight-h)/2;
        String stream=String.format(Locale.US,"q\n%.4f 0 0 %.4f %.4f %.4f cm\n/Im0 Do\nQ\n",w,h,x,y);
        object(page,"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 "+pageWidth+" "+pageHeight+"] /Resources << /XObject << /Im0 "+image+" 0 R >> >> /Contents "+content+" 0 R >>");
        object(content,"<< /Length "+stream.length()+" >>\nstream\n"+stream+"endstream");
        offsets[image]=position;write(image+" 0 obj\n<< /Type /XObject /Subtype /Image /Width "+pixelWidth+" /Height "+pixelHeight+" /ColorSpace /DeviceRGB /BitsPerComponent 8 /Filter /DCTDecode /Length "+jpeg.length+" >>\nstream\n");write(jpeg);write("\nendstream\nendobj\n");added++;
    }
    public void finish()throws IOException{
        if(finished)return;if(added!=pages)throw new IOException("Не все страницы добавлены");
        StringBuilder kids=new StringBuilder();for(int i=0;i<pages;i++)kids.append(3+i*3).append(" 0 R ");
        object(2,"<< /Type /Pages /Count "+pages+" /Kids ["+kids+"] >>");object(1,"<< /Type /Catalog /Pages 2 0 R >>");long xref=position;
        write("xref\n0 "+offsets.length+"\n0000000000 65535 f \n");for(int i=1;i<offsets.length;i++)write(String.format(Locale.US,"%010d 00000 n \n",offsets[i]));
        write("trailer\n<< /Size "+offsets.length+" /Root 1 0 R >>\nstartxref\n"+xref+"\n%%EOF\n");out.flush();finished=true;
    }
    @Override public void close()throws IOException{out.close();}
}
