package com.gl.scanner;

import android.Manifest;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk=35,qualifiers="w360dp-h560dp-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LightingAndPreviewTest {
    @Test public void lightCorrectionReducesShadowAndPreservesDarkInk() throws Exception {
        Bitmap source=Bitmap.createBitmap(480,640,Bitmap.Config.ARGB_8888);
        for(int y=0;y<640;y++){
            for(int x=0;x<480;x++){
                int paper=115+x*130/479;
                int tone=y>=310&&y<313 ? paper/5 : paper;
                source.setPixel(x,y,Color.rgb(tone,tone,tone));
            }
        }
        Bitmap corrected=ScanEngine.render(source,Detector.full(),0,ScanEngine.EVEN_LIGHT,640);
        assertTrue(Color.red(corrected.getPixel(40,160))>=240);
        assertTrue(Math.abs(Color.red(corrected.getPixel(40,160))
                -Color.red(corrected.getPixel(430,160)))<8);
        assertTrue(Color.red(corrected.getPixel(40,311))<85);
        assertEquals(Color.rgb(125,125,125),source.getPixel(40,160));
        Session session=new Session(RuntimeEnvironment.getApplication());
        Session.Page page=session.add(source);
        page.mode=ScanEngine.EVEN_LIGHT;
        session.save();
        session.load();
        assertEquals(ScanEngine.EVEN_LIGHT,session.pages.get(0).mode);
        session.clear();
        corrected.recycle();
        source.recycle();
    }

    @Test public void compactCameraGivesPreviewAndGuideTheSameUncroppedArea(){
        shadowOf(RuntimeEnvironment.getApplication()).grantPermissions(Manifest.permission.CAMERA);
        try(ActivityController<CameraActivity> controller=Robolectric.buildActivity(CameraActivity.class).setup()){
            ViewGroup content=controller.get().findViewById(android.R.id.content);
            View root=content.getChildAt(0);
            layout(root);
            SurfaceView preview=(SurfaceView)find(root,SurfaceView.class,null);
            assertNotNull(preview);
            ViewGroup frame=(ViewGroup)preview.getParent();
            View guide=frame.getChildAt(1);
            int expandedHeight=preview.getHeight();
            assertTrue("preview height: "+expandedHeight,expandedHeight>=350);
            assertEquals(.75,preview.getWidth()/(double)expandedHeight,.01);
            assertEquals(preview.getLeft(),guide.getLeft());
            assertEquals(preview.getTop(),guide.getTop());
            assertEquals(preview.getWidth(),guide.getWidth());
            assertEquals(preview.getHeight(),guide.getHeight());
            View settings=find(root,View.class,"Настройки камеры");
            assertNotNull(settings);
            settings.performClick();
            layout(root);
            assertTrue(preview.getHeight()<expandedHeight);
            settings.performClick();
            layout(root);
            assertEquals(expandedHeight,preview.getHeight());
        }
    }

    private static void layout(View root){
        root.measure(View.MeasureSpec.makeMeasureSpec(360,View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(560,View.MeasureSpec.EXACTLY));
        root.layout(0,0,360,560);
    }

    private static View find(View view,Class<?> type,String label){
        if(type.isInstance(view)&&(label==null||label.equals(view.getContentDescription())))return view;
        if(view instanceof ViewGroup){
            ViewGroup group=(ViewGroup)view;
            for(int i=0;i<group.getChildCount();i++){
                View match=find(group.getChildAt(i),type,label);
                if(match!=null)return match;
            }
        }
        return null;
    }
}
