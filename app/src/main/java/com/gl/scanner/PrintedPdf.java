package com.gl.scanner;
import java.io.*;
import java.nio.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.zip.DeflaterOutputStream;

/** Selectable Unicode text PDF with an embedded TrueType font; no cloud or platform PDF bridge. */
public final class PrintedPdf {
    private PrintedPdf(){}
    public static int write(String text,File destination,InputStream fontStream)throws IOException {
        if(text==null||text.trim().isEmpty())throw new IOException("Нет текста для PDF");
        String normalized=text.replace("\r\n","\n").replace('\r','\n').replace("\t","    ");
        ByteArrayOutputStream bytes=new ByteArrayOutputStream();byte[] chunk=new byte[16384];int n;while((n=fontStream.read(chunk))!=-1)bytes.write(chunk,0,n);byte[] fontBytes=bytes.toByteArray();Font font=new Font(fontBytes);
        LinkedHashMap<Integer,Integer> codes=new LinkedHashMap<>();for(int offset=0;offset<normalized.length();){int cp=normalized.codePointAt(offset);offset+=Character.charCount(cp);if(cp!='\n'&&!codes.containsKey(cp)){if(codes.size()>=65534)throw new IOException("Слишком много разных символов");codes.put(cp,codes.size()+1);}}
        List<String> lines=wrap(normalized,font);int pages=Math.max(1,(lines.size()+43)/44),total=9+pages*2;
        try(Writer pdf=new Writer(destination,total)){
            StringBuilder kids=new StringBuilder();for(int i=0;i<pages;i++)kids.append(9+i*2).append(" 0 R ");
            pdf.object(1,"<< /Type /Catalog /Pages 2 0 R >>");pdf.object(2,"<< /Type /Pages /Count "+pages+" /Kids ["+kids+"] >>");
            pdf.object(3,"<< /Type /Font /Subtype /Type0 /BaseFont /DejaVuSans /Encoding /Identity-H /DescendantFonts [4 0 R] /ToUnicode 8 0 R >>");
            StringBuilder widths=new StringBuilder();byte[] glyphs=new byte[(codes.size()+1)*2];for(Map.Entry<Integer,Integer> e:codes.entrySet()){int glyph=font.glyph(e.getKey()),id=e.getValue();glyphs[id*2]=(byte)(glyph>>8);glyphs[id*2+1]=(byte)glyph;widths.append(Math.round(font.advance(glyph)*1000.0/font.units)).append(' ');}
            pdf.object(4,"<< /Type /Font /Subtype /CIDFontType2 /BaseFont /DejaVuSans /CIDSystemInfo << /Registry (Adobe) /Ordering (Identity) /Supplement 0 >> /FontDescriptor 5 0 R /CIDToGIDMap 7 0 R /DW 600 /W [1 ["+widths+"]] >>");
            pdf.object(5,"<< /Type /FontDescriptor /FontName /DejaVuSans /Flags 32 /ItalicAngle 0 /Ascent "+font.scaled(font.ascent)+" /Descent "+font.scaled(font.descent)+" /CapHeight "+font.scaled(font.yMax)+" /StemV 80 /FontBBox ["+font.scaled(font.xMin)+" "+font.scaled(font.yMin)+" "+font.scaled(font.xMax)+" "+font.scaled(font.yMax)+"] /FontFile2 6 0 R >>");
            pdf.stream(6,deflate(fontBytes)," /Filter /FlateDecode /Length1 "+fontBytes.length);pdf.stream(7,deflate(glyphs)," /Filter /FlateDecode");
            StringBuilder cmap=new StringBuilder("/CIDInit /ProcSet findresource begin\n12 dict begin\nbegincmap\n/CIDSystemInfo << /Registry (Adobe) /Ordering (UCS) /Supplement 0 >> def\n/CMapName /GL-Unicode def\n/CMapType 2 def\n1 begincodespacerange\n<0000> <FFFF>\nendcodespacerange\n");List<Map.Entry<Integer,Integer>> entries=new ArrayList<>(codes.entrySet());for(int i=0;i<entries.size();i+=100){int count=Math.min(100,entries.size()-i);cmap.append(count).append(" beginbfchar\n");for(int j=0;j<count;j++){Map.Entry<Integer,Integer> e=entries.get(i+j);cmap.append('<').append(hex4(e.getValue())).append("> <");for(char c:Character.toChars(e.getKey()))cmap.append(hex4(c));cmap.append(">\n");}cmap.append("endbfchar\n");}cmap.append("endcmap\nCMapName currentdict /CMap defineresource pop\nend\nend\n");pdf.stream(8,cmap.toString().getBytes(StandardCharsets.US_ASCII),"");
            for(int page=0;page<pages;page++){int id=9+page*2;pdf.object(id,"<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 3 0 R >> >> /Contents "+(id+1)+" 0 R >>");StringBuilder content=new StringBuilder("BT\n/F1 12 Tf\n17 TL\n42 788 Td\n");for(int i=page*44;i<Math.min(lines.size(),(page+1)*44);i++){content.append('<');String line=lines.get(i);for(int at=0;at<line.length();){int cp=line.codePointAt(at);at+=Character.charCount(cp);content.append(hex4(codes.get(cp)));}content.append("> Tj\nT*\n");}content.append("ET\n");pdf.stream(id+1,content.toString().getBytes(StandardCharsets.US_ASCII),"");}pdf.finish();
        }return pages;
    }
    private static List<String> wrap(String text,Font font){ArrayList<String> lines=new ArrayList<>();StringBuilder line=new StringBuilder();double width=0;for(int at=0;at<text.length();){int cp=text.codePointAt(at);at+=Character.charCount(cp);if(cp=='\n'){lines.add(line.toString());line.setLength(0);width=0;continue;}int count=Character.charCount(cp);line.appendCodePoint(cp);width+=font.advance(font.glyph(cp))*12.0/font.units;if(width>511&&line.length()>count){int space=line.lastIndexOf(" ",line.length()-count-1);if(space>0){lines.add(line.substring(0,space));line=new StringBuilder(line.substring(space+1));}else{String last=line.substring(line.length()-count);line.setLength(line.length()-count);lines.add(line.toString());line=new StringBuilder(last);}width=0;for(int i=0;i<line.length();){int c=line.codePointAt(i);i+=Character.charCount(c);width+=font.advance(font.glyph(c))*12.0/font.units;}}}if(line.length()>0||lines.isEmpty())lines.add(line.toString());return lines;}
    private static String hex4(int value){String s=Integer.toHexString(value&65535).toUpperCase(Locale.ROOT);return "0000".substring(s.length())+s;}
    private static byte[] deflate(byte[] input)throws IOException{ByteArrayOutputStream b=new ByteArrayOutputStream();try(DeflaterOutputStream out=new DeflaterOutputStream(b)){out.write(input);}return b.toByteArray();}
    private static final class Font {
        final ByteBuffer b;final int units,xMin,yMin,xMax,yMax,ascent,descent,metrics,hmtx,cmap,cmapFormat;
        Font(byte[] bytes)throws IOException{b=ByteBuffer.wrap(bytes).order(ByteOrder.BIG_ENDIAN);if(bytes.length<100)throw new IOException("Повреждён шрифт PDF");int tables=u16(4);HashMap<String,Integer> offsets=new HashMap<>();for(int i=0;i<tables;i++){int p=12+16*i;if(p+16>b.limit())throw new IOException("Повреждён шрифт PDF");byte[] tag=new byte[4];System.arraycopy(bytes,p,tag,0,4);int offset=b.getInt(p+8),length=b.getInt(p+12);if(offset<0||length<0||offset>(long)b.limit()-length)throw new IOException("Повреждён шрифт PDF");offsets.put(new String(tag,StandardCharsets.US_ASCII),offset);}Integer head=offsets.get("head"),hhea=offsets.get("hhea"),hm=offsets.get("hmtx"),cm=offsets.get("cmap");if(head==null||hhea==null||hm==null||cm==null)throw new IOException("В шрифте нет метрик");units=u16(head+18);xMin=b.getShort(head+36);yMin=b.getShort(head+38);xMax=b.getShort(head+40);yMax=b.getShort(head+42);ascent=b.getShort(hhea+4);descent=b.getShort(hhea+6);metrics=u16(hhea+34);hmtx=hm;int chosen=-1,format=0;for(int i=0;i<u16(cm+2);i++){int record=cm+4+i*8,sub=cm+b.getInt(record+4),f=u16(sub);if(f==12){chosen=sub;format=12;break;}if(f==4&&chosen<0){chosen=sub;format=4;}}if(chosen<0||units<=0||metrics<1)throw new IOException("Не найден Unicode-шрифт");cmap=chosen;cmapFormat=format;}
        int u16(int offset){return b.getShort(offset)&65535;}
        int scaled(int value){return (int)Math.round(value*1000.0/units);}
        int advance(int glyph){return u16(hmtx+4*Math.min(Math.max(0,glyph),metrics-1));}
        int glyph(int cp){if(cmapFormat==12){int low=0,high=b.getInt(cmap+12)-1;while(low<=high){int mid=(low+high)>>>1,p=cmap+16+12*mid,start=b.getInt(p),end=b.getInt(p+4);if(cp<start)high=mid-1;else if(cp>end)low=mid+1;else return b.getInt(p+8)+cp-start;}return 0;}if(cp>65535)return 0;int count=u16(cmap+6)/2,end=cmap+14,start=end+2*count+2,delta=start+2*count,range=delta+2*count;for(int i=0;i<count;i++){if(cp>u16(end+i*2))continue;if(cp<u16(start+i*2))return 0;int d=b.getShort(delta+i*2),r=u16(range+i*2);if(r==0)return (cp+d)&65535;int p=range+i*2+r+2*(cp-u16(start+i*2));if(p<0||p+2>b.limit())return 0;int value=u16(p);return value==0?0:(value+d)&65535;}return 0;}
    }
    private static final class Writer implements Closeable {
        final OutputStream output;final long[] offsets;long position;
        Writer(File path,int objects)throws IOException{output=new BufferedOutputStream(new FileOutputStream(path));offsets=new long[objects];write("%PDF-1.4\n%\u00e2\u00e3\u00cf\u00d3\n");}
        void write(String text)throws IOException{write(text.getBytes(StandardCharsets.ISO_8859_1));}void write(byte[] bytes)throws IOException{output.write(bytes);position+=bytes.length;}
        void object(int id,String body)throws IOException{offsets[id]=position;write(id+" 0 obj\n"+body+"\nendobj\n");}
        void stream(int id,byte[] bytes,String extra)throws IOException{offsets[id]=position;write(id+" 0 obj\n<< /Length "+bytes.length+extra+" >>\nstream\n");write(bytes);write("\nendstream\nendobj\n");}
        void finish()throws IOException{long start=position;write("xref\n0 "+offsets.length+"\n0000000000 65535 f \n");for(int i=1;i<offsets.length;i++)write(String.format(Locale.US,"%010d 00000 n \n",offsets[i]));write("trailer\n<< /Size "+offsets.length+" /Root 1 0 R >>\nstartxref\n"+start+"\n%%EOF\n");output.flush();}public void close()throws IOException{output.close();}
    }
}
