package com.gl.scanner;
import android.graphics.*;
import android.media.ExifInterface;
import java.io.*;

public final class ScanEngine {
    public static final int EVEN_LIGHT=3;
    static final String[] MODE_LABELS={"Цветной","Серый","Ч/б","Без теней"};
    private ScanEngine(){}
    /** Preserve the camera JPEG when rotation and size already satisfy the selected quality. */
    public static void normalizeCapture(File source,File output,int limit,int quality)throws IOException {
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeFile(source.getPath(),bounds);
        if(bounds.outWidth<=0||bounds.outHeight<=0)throw new IOException("Не удалось прочитать снимок камеры");
        int orientation=new ExifInterface(source.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
        if((orientation==ExifInterface.ORIENTATION_NORMAL||orientation==ExifInterface.ORIENTATION_UNDEFINED)&&Math.max(bounds.outWidth,bounds.outHeight)<=limit){
            try(InputStream in=new FileInputStream(source);FileOutputStream out=new FileOutputStream(output)){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);out.getFD().sync();}return;
        }
        Bitmap image=load(source,limit);try{image=orient(image,source);jpeg(image,output,quality);}finally{image.recycle();}
    }
    public static Bitmap load(File f,int limit)throws IOException {
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(f.getPath(),o);
        if(o.outWidth<=0||o.outHeight<=0)throw new IOException("Не удалось прочитать изображение");
        o.inJustDecodeBounds=false;o.inSampleSize=1;o.inPreferredConfig=Bitmap.Config.ARGB_8888;
        while(Math.max(o.outWidth,o.outHeight)/o.inSampleSize>limit*2)o.inSampleSize*=2;
        Bitmap b=BitmapFactory.decodeFile(f.getPath(),o);
        if(b==null)throw new IOException("Изображение повреждено");
        if(Math.max(b.getWidth(),b.getHeight())>limit){float s=limit/(float)Math.max(b.getWidth(),b.getHeight());Bitmap n=Bitmap.createScaledBitmap(b,Math.max(1,Math.round(b.getWidth()*s)),Math.max(1,Math.round(b.getHeight()*s)),true);if(n!=b)b.recycle();b=n;}
        return b;
    }
    public static Bitmap orient(Bitmap b,File f)throws IOException {
        int tag;try{tag=new ExifInterface(f.getPath()).getAttributeInt(ExifInterface.TAG_ORIENTATION,1);}catch(IOException unsupported){return b;}Matrix m=new Matrix();
        switch(tag){case 2:m.setScale(-1,1);break;case 3:m.setRotate(180);break;case 4:m.setScale(1,-1);break;case 5:m.setRotate(90);m.postScale(-1,1);break;case 6:m.setRotate(90);break;case 7:m.setRotate(-90);m.postScale(-1,1);break;case 8:m.setRotate(-90);break;default:return b;}
        Bitmap n=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);if(n!=b)b.recycle();return n;
    }
    public static float[] detect(Bitmap b){
        float s=Math.min(1,360f/Math.max(b.getWidth(),b.getHeight()));Bitmap small=Bitmap.createScaledBitmap(b,Math.max(2,Math.round(b.getWidth()*s)),Math.max(2,Math.round(b.getHeight()*s)),true);
        int w=small.getWidth(),h=small.getHeight();int[] p=new int[w*h];small.getPixels(p,0,w,0,0,w,h);
        for(int i=0;i<p.length;i++){int c=p[i];p[i]=((c>>16&255)*77+(c>>8&255)*150+(c&255)*29)>>8;}
        float[] q=Detector.detect(p,w,h);if(small!=b)small.recycle();return q;
    }
    public static Bitmap render(Bitmap src,float[] q,int rotation,int mode,int limit){
        if(!Detector.valid(q))throw new IllegalArgumentException("Проверь четыре угла документа");
        float[] pts=q.clone();for(int i=0;i<4;i++){pts[i*2]*=src.getWidth()-1;pts[i*2+1]*=src.getHeight()-1;}
        int w=Math.max(32,Math.round(Math.max(dist(pts,0,1),dist(pts,3,2))));int h=Math.max(32,Math.round(Math.max(dist(pts,0,3),dist(pts,1,2))));
        float scale=Math.min(1,limit/(float)Math.max(w,h));w=Math.max(2,Math.round(w*scale));h=Math.max(2,Math.round(h*scale));
        Matrix m=new Matrix();if(!m.setPolyToPoly(pts,0,new float[]{0,0,w-1,0,w-1,h-1,0,h-1},0,4))throw new IllegalArgumentException("Не удалось выровнять страницу");
        Bitmap out=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(out);c.drawColor(Color.WHITE);c.drawBitmap(src,m,new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG));
        if(rotation%4!=0){Matrix r=new Matrix();r.setRotate((rotation%4)*90);Bitmap n=Bitmap.createBitmap(out,0,0,w,h,r,true);if(n!=out)out.recycle();out=n;}
        if(mode==EVEN_LIGHT)evenLight(out);
        else if(mode>0)filter(out,mode);
        return out;
    }
    private static float dist(float[] q,int a,int b){return (float)Math.hypot(q[a*2]-q[b*2],q[a*2+1]-q[b*2+1]);}
    /** Estimate paper brightness from light pixels in each tile, then apply a smooth gain map. */
    private static void evenLight(Bitmap image){
        int width=image.getWidth(),height=image.getHeight();
        int tile=Math.max(8,Math.min(width,height)/64);
        int columns=(width+tile-1)/tile,rows=(height+tile-1)/tile;
        float[] paper=new float[columns*rows];
        int[] line=new int[width];
        for(int row=0;row<rows;row++){
            int top=row*tile,bottom=Math.min(height,top+tile);
            int[][] counts=new int[columns][256];
            int stride=Math.max(1,tile/12);
            for(int y=top;y<bottom;y+=stride){
                image.getPixels(line,0,width,0,y,width,1);
                for(int column=0;column<columns;column++){
                    int start=column*tile,end=Math.min(width,start+tile);
                    for(int x=start;x<end;x+=stride){
                        int color=line[x];
                        int light=Math.max(color>>16&255,Math.max(color>>8&255,color&255));
                        counts[column][light]++;
                    }
                }
            }
            for(int column=0;column<columns;column++){
                int[] histogram=counts[column];
                int sampleCount=0;
                for(int count:histogram)sampleCount+=count;
                int brightSamples=Math.max(1,(sampleCount+7)/8);
                int light=255;
                while(light>0&&histogram[light]<brightSamples){
                    brightSamples-=histogram[light--];
                }
                paper[row*columns+column]=Math.max(96,light);
            }
        }
        int[] left=new int[width];
        float[] horizontalWeight=new float[width];
        for(int x=0;x<width;x++){
            float column=Math.max(0,Math.min(columns-1,(x+.5f)/tile-.5f));
            left[x]=(int)column;
            horizontalWeight[x]=column-left[x];
        }
        float[] rowLight=new float[columns];
        for(int y=0;y<height;y++){
            float row=Math.max(0,Math.min(rows-1,(y+.5f)/tile-.5f));
            int upper=(int)row,lower=Math.min(rows-1,upper+1);
            float weight=row-upper;
            for(int column=0;column<columns;column++){
                float a=paper[upper*columns+column];
                rowLight[column]=a+(paper[lower*columns+column]-a)*weight;
            }
            image.getPixels(line,0,width,0,y,width,1);
            for(int x=0;x<width;x++){
                int column=left[x];
                float a=rowLight[column];
                float light=a+(rowLight[Math.min(columns-1,column+1)]-a)*horizontalWeight[x];
                float gain=Math.max(1f,248f/light);
                int color=line[x];
                line[x]=Color.rgb(lift(color>>16&255,gain),lift(color>>8&255,gain),lift(color&255,gain));
            }
            image.setPixels(line,0,width,0,y,width,1);
        }
    }
    private static int lift(int channel,float gain){
        return Math.min(255,Math.round(channel*gain));
    }
    private static void filter(Bitmap b,int mode){
        int w=b.getWidth(),h=b.getHeight();int[] p=new int[w*h];b.getPixels(p,0,w,0,0,w,h);int[] hist=new int[256];
        for(int i=0;i<p.length;i++){int c=p[i];int v=((c>>16&255)*77+(c>>8&255)*150+(c&255)*29)>>8;p[i]=v;hist[v]++;}
        int low=0,high=255,n=0;while(low<254&&(n+=hist[low])<p.length/100)low++;n=0;while(high>low+1&&(n+=hist[high])<p.length/100)high--;
        if(high-low<24){low=0;high=255;}
        if(mode==1){for(int i=0;i<p.length;i++){int v=Math.max(0,Math.min(255,(p[i]-low)*255/Math.max(1,high-low)));p[i]=Color.rgb(v,v,v);}}
        else {
            int step=8,gw=(w+step-1)/step,gh=(h+step-1)/step,stride=gw+1;long[] integral=new long[stride*(gh+1)];
            for(int y=0;y<gh;y++){long sum=0;for(int x=0;x<gw;x++){int total=0,count=0;for(int yy=y*step;yy<Math.min(h,(y+1)*step);yy++)for(int xx=x*step;xx<Math.min(w,(x+1)*step);xx++){total+=p[yy*w+xx];count++;}sum+=total/count;integral[(y+1)*stride+x+1]=integral[y*stride+x+1]+sum;}}
            int radius=Math.max(2,Math.min(w,h)/90/step);
            for(int y=0;y<h;y++){int y0=Math.max(0,y/step-radius),y1=Math.min(gh,y/step+radius+1);for(int x=0;x<w;x++){int x0=Math.max(0,x/step-radius),x1=Math.min(gw,x/step+radius+1);long sum=integral[y1*stride+x1]-integral[y0*stride+x1]-integral[y1*stride+x0]+integral[y0*stride+x0];int mean=(int)(sum/((x1-x0)*(y1-y0)));int v=p[y*w+x];v=(v<mean-12 || v<Math.min(75,high/3))?0:255;p[y*w+x]=Color.rgb(v,v,v);}}
        }
        b.setPixels(p,0,w,0,0,w,h);
    }
    public static void jpeg(Bitmap b,File f)throws IOException{jpeg(b,f,98);}
    public static void jpeg(Bitmap b,File f,int quality)throws IOException{try(FileOutputStream out=new FileOutputStream(f)){if(!b.compress(Bitmap.CompressFormat.JPEG,quality,out))throw new IOException("Не удалось сохранить изображение");}}
}
