package com.gl.scanner;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.view.Gravity;
import android.text.TextUtils;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.Button;
import java.util.Locale;

/** Shared, resolution-independent controls. Labels remain available to TalkBack and long press. */
final class ScannerUi {
    static final int BLUE=0xFF438CFF, GREEN=0xFF42E6A0, WHITE=0xFFEAF0FA;
    static int dp(Context c,float n){return Math.round(c.getResources().getDisplayMetrics().density*n);}
    static Button button(Context c,String label,Runnable action){
        return button(c,label,action,false);
    }
    static Button tile(Context c,String label,Runnable action){
        return button(c,label,action,true);
    }
    private static Button button(Context c,String label,Runnable action,boolean tile){
        IconButton b=new IconButton(c,tile);
        b.setText(label);
        b.setOnClickListener(v->action.run());
        return b;
    }
    private static float tileSide(float width,float density){
        return Math.max(0,Math.min(80*density,width-6*density));
    }
    static String symbol(String s){
        s=s.toLowerCase(Locale.ROOT);
        if(s.contains("качество")||s.contains("калибровка")||s.equals("настройки камеры"))return "quality";
        if(s.contains("подсветка"))return "flash";
        if(s.contains("камер")||s.contains("сфотограф")||s.contains("снять точку"))return "camera";
        if(s.contains("галереи"))return "gallery";
        if(s.contains("сохранённые"))return "archive";
        if(s.contains("текстовые"))return "texts";
        if(s.contains("распознать")||s.equals("текст"))return "ocr";
        if(s.contains("очистить")||s.contains("удалить"))return "trash";
        if(s.equals("открыть"))return "open";
        if(s.contains("поделиться"))return "share";
        if(s.contains("копию")||s.equals("txt"))return "download";
        if(s.contains("копировать"))return "copy";
        if(s.contains("pdf"))return "pdf";
        if(s.contains("назад"))return "back";
        if(s.equals("↑"))return "up";
        if(s.equals("↓"))return "down";
        if(s.contains("90"))return "rotate";
        if(s.equals("авто"))return "auto";
        if(s.contains("кадр")||s.contains("границы"))return "crop";
        if(s.contains("готово"))return "check";
        if(s.contains("править"))return "edit";
        if(s.contains("цветной"))return "color";
        if(s.equals("без теней"))return "light";
        if(s.contains("серый"))return "gray";
        if(s.contains("ч/б"))return "bw";
        return "eye";
    }
    static String caption(String label){
        String kind=symbol(label);
        if(label.equals("Настройки камеры"))return "Настройки";
        if(label.startsWith("Калибровка"))return label.contains("стоп")?"Стоп":"Калибровка";
        if(label.startsWith("Добавить"))return "Добавить фото";
        if(label.startsWith("Снять точку"))return "Снять точку";
        if(label.startsWith("Сфотографировать"))return "Снимок";
        if(label.startsWith("Сохранить PDF"))return "Сохранить PDF";
        if(label.startsWith("Печатный PDF"))return "Печатный PDF";
        if(label.equals("TXT"))return "В TXT";
        switch(kind){
            case "camera":return "Камера";case "gallery":return "Галерея";
            case "quality":return "Качество";case "archive":return "PDF-архив";
            case "texts":return "Документы TXT";case "ocr":return "Текст";
            case "trash":return label.startsWith("Очистить")?"Очистить":"Удалить";
            case "share":return "Поделиться";case "download":return "В папку";
            case "copy":return "Копировать";case "back":return "Назад";
            case "up":return "Выше";case "down":return "Ниже";
            case "rotate":return "Поворот";case "auto":return "Автоуглы";
            case "crop":return label.equals("Границы")?"Углы":"Весь кадр";
            case "check":return "Готово";case "edit":return "Править";
            case "flash":return label.contains("вкл")?"Свет вкл.":"Подсветка";
            default:return label;
        }
    }
    static final class IconButton extends Button {
        String kind="eye";
        private Drawable icon;
        private final boolean tile;
        IconButton(Context c,boolean tile){
            super(c);this.tile=tile;setAllCaps(false);setMinimumWidth(0);setMinWidth(0);setMinHeight(dp(c,60));setMinimumHeight(dp(c,60));
            setTextSize(11);setIncludeFontPadding(false);setGravity(Gravity.TOP|Gravity.CENTER_HORIZONTAL);setMaxLines(2);setEllipsize(TextUtils.TruncateAt.END);
            setTextColor(new ColorStateList(new int[][]{new int[]{-android.R.attr.state_enabled},new int[]{android.R.attr.state_pressed},new int[]{android.R.attr.state_selected},new int[]{}},new int[]{0xFF596475,GREEN,GREEN,0xFFADB9CB}));
            setBackgroundTintList(null);setBackground(new Outline(c,tile));setPadding(dp(c,3),dp(c,tile?88:39),dp(c,3),dp(c,3));setStateListAnimator(null);setFocusable(true);
        }
        @Override public void setText(CharSequence label,BufferType type){
            String text=label==null?"":label.toString();kind=symbol(text);icon=iconDrawable(getContext(),kind);super.setText(caption(text),type);setContentDescription(text);setTooltipText(text);if(text.startsWith("Подсветка"))setSelected(text.contains("вкл"));invalidate();
        }
        @Override protected void onDraw(Canvas c){
            super.onDraw(c);
            float density=getResources().getDisplayMetrics().density;
            float side=tile?tileSide(getWidth(),density):0;
            float size=tile?Math.min(40*density,side*.65f):dp(getContext(),25);
            float centerY=tile?2*density+side/2:dp(getContext(),18);
            if(icon==null)return;
            int left=Math.round((getWidth()-size)/2),top=Math.round(centerY-size/2);
            icon.setBounds(left,top,left+Math.round(size),top+Math.round(size));
            icon.setAlpha(isEnabled()?255:90);
            icon.draw(c);
        }
    }
    static final class Outline extends Drawable {
        final Paint p=new Paint(3);final float density;float amount;boolean active;ValueAnimator anim;
        private final boolean tile;
        Outline(Context c,boolean tile){
            density=c.getResources().getDisplayMetrics().density;
            this.tile=tile;
        }
        @Override public boolean isStateful(){return true;}
        @Override protected boolean onStateChange(int[] states){
            boolean pressed=false,enabled=false;
            for(int s:states){if(s==android.R.attr.state_pressed||s==android.R.attr.state_selected)pressed=true;if(s==android.R.attr.state_enabled)enabled=true;}
            boolean next=enabled&&pressed;active=enabled;
            float target=next?1:0;
            if(anim!=null)anim.cancel();anim=ValueAnimator.ofFloat(amount,target);anim.setDuration(next?130:420);
            anim.addUpdateListener(a->{amount=(float)a.getAnimatedValue();invalidateSelf();});anim.start();invalidateSelf();return true;
        }
        @Override public void draw(Canvas c){
            Rect b=getBounds();
            float top=b.top+2*density,radius=(tile?15:10)*density;
            RectF r;
            if(tile){
                float side=tileSide(b.width(),density),left=b.exactCenterX()-side/2;
                r=new RectF(left,top,left+side,top+side);
            }else{
                r=new RectF(b.left+3*density,top,b.right-3*density,b.top+34*density);
            }
            p.setStyle(Paint.Style.FILL);p.setColor(active?blend(0xFF0B0E14,0xFF09251B,amount):0xFF080A0D);c.drawRoundRect(r,radius,radius,p);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.1f*density);p.setColor(active?blend(BLUE,GREEN,amount):0xFF273244);c.drawRoundRect(r,radius,radius,p);
        }
        @Override public boolean setVisible(boolean visible,boolean restart){if(!visible&&anim!=null){anim.cancel();amount=0;}return super.setVisible(visible,restart);}
        @Override public void setAlpha(int n){}@Override public void setColorFilter(ColorFilter f){}@Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
    }
    static int blend(int a,int b,float f){return Color.rgb((int)(Color.red(a)+(Color.red(b)-Color.red(a))*f),(int)(Color.green(a)+(Color.green(b)-Color.green(a))*f),(int)(Color.blue(a)+(Color.blue(b)-Color.blue(a))*f));}
    static Drawable iconDrawable(Context context,String kind){
        int resource;
        switch(kind){
            case "camera":resource=R.drawable.gl_camera;break;
            case "gallery":resource=R.drawable.gl_gallery;break;
            case "quality":resource=R.drawable.gl_quality;break;
            case "archive":resource=R.drawable.gl_archive;break;
            case "texts":resource=R.drawable.gl_texts;break;
            case "ocr":resource=R.drawable.gl_ocr;break;
            case "pdf":resource=R.drawable.gl_pdf;break;
            case "trash":resource=R.drawable.gl_trash;break;
            case "share":resource=R.drawable.gl_share;break;
            case "download":resource=R.drawable.gl_download;break;
            case "copy":resource=R.drawable.gl_copy;break;
            case "back":resource=R.drawable.gl_back;break;
            case "up":resource=R.drawable.gl_up;break;
            case "down":resource=R.drawable.gl_down;break;
            case "check":resource=R.drawable.gl_check;break;
            case "rotate":resource=R.drawable.gl_rotate;break;
            case "auto":resource=R.drawable.gl_auto;break;
            case "crop":resource=R.drawable.gl_crop;break;
            case "edit":resource=R.drawable.gl_edit;break;
            case "flash":resource=R.drawable.gl_flash;break;
            case "color":resource=R.drawable.gl_color;break;
            case "gray":resource=R.drawable.gl_gray;break;
            case "bw":resource=R.drawable.gl_bw;break;
            case "light":resource=R.drawable.gl_light;break;
            case "open":resource=R.drawable.gl_open;break;
            default:resource=R.drawable.gl_eye;
        }
        return context.getDrawable(resource).mutate();
    }
}
