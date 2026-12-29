package com.gl.scanner;
import android.content.Context;
import android.graphics.*;
import android.view.*;

public final class CropView extends View {
    Bitmap image;float[] q;private final Paint paint=new Paint(3);private final RectF bounds=new RectF();private final Path polygon=new Path(),clip=new Path();private final Matrix magnify=new Matrix();private int active=-1;private final float density;
    CropView(Context c,Bitmap b,float[] corners){super(c);image=b;q=corners;density=getResources().getDisplayMetrics().density;setLayerType(View.LAYER_TYPE_SOFTWARE,null);setContentDescription("Границы документа. Перетаскивай четыре зелёных угла пальцем.");}
    protected void onDraw(Canvas c){super.onDraw(c);if(image==null||image.isRecycled())return;
        c.drawColor(Color.BLACK);float s=Math.min((getWidth()-40*density)/image.getWidth(),(getHeight()-40*density)/image.getHeight());float w=image.getWidth()*s,h=image.getHeight()*s;bounds.set((getWidth()-w)/2,(getHeight()-h)/2,(getWidth()+w)/2,(getHeight()+h)/2);
        paint.setColor(Color.WHITE);paint.setStyle(Paint.Style.FILL);c.drawBitmap(image,null,bounds,paint);
        polygon.reset();polygon.moveTo(x(0),y(0));for(int i=1;i<4;i++)polygon.lineTo(x(i),y(i));polygon.close();
        c.save();c.clipOutPath(polygon);paint.setColor(0xA0000000);c.drawRect(bounds,paint);c.restore();
        paint.setStyle(Paint.Style.STROKE);paint.setColor(Detector.valid(q)?0xFF55E6A5:0xFFFF7777);paint.setStrokeWidth(2*density);c.drawPath(polygon,paint);
        paint.setStyle(Paint.Style.FILL);for(int i=0;i<4;i++){paint.setColor(0xFF55E6A5);c.drawCircle(x(i),y(i),10*density,paint);paint.setColor(0xFF000000);c.drawCircle(x(i),y(i),4*density,paint);}
        if(active>=0){float radius=48*density,cx=getWidth()/2f,cy=58*density;clip.reset();clip.addCircle(cx,cy,radius,Path.Direction.CW);c.save();c.clipPath(clip);c.drawColor(Color.WHITE);float zoom=s*2.8f;magnify.reset();magnify.setScale(zoom,zoom);magnify.postTranslate(cx-q[active*2]*image.getWidth()*zoom,cy-q[active*2+1]*image.getHeight()*zoom);c.drawBitmap(image,magnify,paint);paint.setColor(0xFF55E6A5);paint.setStrokeWidth(density);c.drawLine(cx-12*density,cy,cx+12*density,cy,paint);c.drawLine(cx,cy-12*density,cx,cy+12*density,paint);c.restore();paint.setStyle(Paint.Style.STROKE);c.drawCircle(cx,cy,radius,paint);paint.setStyle(Paint.Style.FILL);}
    }
    private float x(int i){return bounds.left+q[i*2]*bounds.width();}private float y(int i){return bounds.top+q[i*2+1]*bounds.height();}
    public boolean onTouchEvent(android.view.MotionEvent e){
        if(bounds.width()<=0)return false;
        switch(e.getActionMasked()){
            case MotionEvent.ACTION_DOWN:float best=Float.MAX_VALUE;for(int i=0;i<4;i++){float d=(float)Math.hypot(e.getX()-x(i),e.getY()-y(i));if(d<best){best=d;active=i;}}if(best>80*density){active=-1;return false;}getParent().requestDisallowInterceptTouchEvent(true);invalidate();return true;
            case MotionEvent.ACTION_MOVE:if(active<0)return false;q[active*2]=Math.max(0,Math.min(1,(e.getX()-bounds.left)/bounds.width()));q[active*2+1]=Math.max(0,Math.min(1,(e.getY()-bounds.top)/bounds.height()));invalidate();return true;
            case MotionEvent.ACTION_UP:case MotionEvent.ACTION_CANCEL:active=-1;invalidate();performClick();return true;
        }return true;
    }
    public boolean performClick(){super.performClick();return true;}
}
