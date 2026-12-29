package com.gl.scanner;

import android.Manifest;
import android.app.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.hardware.Camera;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.opencv.android.OpenCVLoader;
import org.opencv.core.Mat;
import org.opencv.core.Core;
import org.opencv.core.CvType;

/** An in-app still camera. It never delegates capture to another application. */
@SuppressWarnings("deprecation")
public final class CameraActivity extends Activity implements SurfaceHolder.Callback {
    private static final int GREEN=0xFF438CFF, BG=0xFF000000;
    private final Handler handler=new Handler(Looper.getMainLooper());
    private final ExecutorService writer=Executors.newSingleThreadExecutor();
    private SurfaceView surface;
    private PreviewFrame previewFrame;
    private TextView status;
    private Button shutter,torch,finishScan,calibrationButton;
    private Switch easySwitch;private boolean easyPoints=true,calibrating,pointFocusUnsupported;private int preferredPoint=-1;private FixationCalibration calibration;private Runnable calibrationTimeout;
    private Switch guidedSwitch;
    private Spinner qualitySelector;
    private int photoQuality;
    private Guide guide;
    private GuidedEngine engine; // Owned by the single writer executor.
    private boolean guidedReady,autoShot;
    private boolean[] completed=new boolean[4];
    private int selectedPoint=-1,previewWidth,previewHeight,previewRotation;
    private float[] liveDots;
    private float captureAnchorX,captureAnchorY;
    private long lastTrack,trackedAt;
    private final AtomicBoolean trackingBusy=new AtomicBoolean();
    private final AutoCaptureGate gate=new AutoCaptureGate();
    private Camera camera;
    private boolean resumed,capturing,taking,saving,previewReady,lightOn,errorShown;
    private int generation;
    private Runnable focusTimeout,shotTimeout;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setResult(RESULT_CANCELED);
        File[] stale=getFilesDir().listFiles((d,n)->n.startsWith("gl-guided-best-")&&(n.endsWith(".jpg")||n.endsWith(".jpg.part")));if(stale!=null)for(File f:stale)f.delete();
        easyPoints=getSharedPreferences(PhotoQuality.PREFS,MODE_PRIVATE).getBoolean("easy-points",true);
        gate.configure(getSharedPreferences(PhotoQuality.PREFS,MODE_PRIVATE).getFloat("guided-step",.025f),getSharedPreferences(PhotoQuality.PREFS,MODE_PRIVATE).getFloat("guided-drift",.045f));
        photoQuality=PhotoQuality.clamp(getSharedPreferences(PhotoQuality.PREFS,MODE_PRIVATE).getInt("quality",PhotoQuality.HIGH));
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        LinearLayout root=new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setOnApplyWindowInsetsListener((v,insets)->{
            if(Build.VERSION.SDK_INT>=30){
                Insets edges=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());
                v.setPadding(edges.left,edges.top,edges.right,edges.bottom);
            }else{
                v.setPadding(insets.getSystemWindowInsetLeft(),insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(),insets.getSystemWindowInsetBottom());
            }
            return insets;
        });
        LinearLayout header=new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        status=new TextView(this);
        status.setText("Камера запускается…");
        status.setTextColor(0xFFD7E8DF);
        status.setTextSize(12);
        status.setLines(2);
        status.setEllipsize(android.text.TextUtils.TruncateAt.END);
        status.setPadding(dp(8),0,dp(8),0);
        header.addView(status,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout settings=new LinearLayout(this);
        settings.setOrientation(LinearLayout.VERTICAL);
        settings.setVisibility(View.GONE);
        Button settingsButton=button("Настройки камеры",()->settings.setVisibility(
                settings.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        header.addView(settingsButton,new LinearLayout.LayoutParams(dp(96),-2));
        root.addView(header);
        root.addView(settings);
        guidedSwitch=new Switch(this);guidedSwitch.setText("Съёмка по четырём точкам");guidedSwitch.setTextColor(GREEN);guidedSwitch.setTextSize(12);guidedSwitch.setChecked(true);guidedSwitch.setPadding(dp(8),0,dp(8),dp(8));settings.addView(guidedSwitch);
        LinearLayout aiming=new LinearLayout(this);aiming.setGravity(Gravity.CENTER_VERTICAL);easySwitch=new Switch(this);easySwitch.setText("Точки без наведения");easySwitch.setTextSize(12);easySwitch.setTextColor(GREEN);easySwitch.setChecked(easyPoints);easySwitch.setOnCheckedChangeListener((b,checked)->{if(capturing||saving||calibrating){easySwitch.setChecked(easyPoints);return;}easyPoints=checked;preferredPoint=-1;gate.reset();getSharedPreferences(PhotoQuality.PREFS,MODE_PRIVATE).edit().putBoolean("easy-points",checked).apply();});aiming.addView(easySwitch,new LinearLayout.LayoutParams(0,-2,1));calibrationButton=button("Калибровка фиксации",this::startCalibration);aiming.addView(calibrationButton,new LinearLayout.LayoutParams(dp(98),-2));settings.addView(aiming);
        try{if(!OpenCVLoader.initLocal())throw new IllegalStateException();}catch(Throwable unavailable){guidedSwitch.setChecked(false);guidedSwitch.setEnabled(false);status.setText("Режим точек недоступен. Можно снять документ обычным способом.");}
        qualitySelector=new Spinner(this);qualitySelector.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,PhotoQuality.LABELS){
            @Override public View getView(int position,View convert,ViewGroup parent){TextView value=(TextView)super.getView(position,convert,parent);value.setTextSize(12);value.setMinHeight(dp(32));value.setMinimumHeight(dp(32));value.setPadding(dp(8),dp(4),dp(8),dp(4));return value;}
            @Override public View getDropDownView(int position,View convert,ViewGroup parent){TextView value=(TextView)super.getDropDownView(position,convert,parent);value.setTextSize(14);return value;}
        });qualitySelector.setSelection(photoQuality);settings.addView(qualitySelector);
        qualitySelector.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){public void onNothingSelected(android.widget.AdapterView<?> parent){}public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){if(position==photoQuality)return;if(capturing||saving||guidedReady){qualitySelector.setSelection(photoQuality);return;}photoQuality=PhotoQuality.clamp(position);getSharedPreferences(PhotoQuality.PREFS,MODE_PRIVATE).edit().putInt("quality",photoQuality).apply();generation++;closeCamera();openPreview();}});
        previewFrame=new PreviewFrame();surface=new SurfaceView(this);surface.getHolder().addCallback(this);surface.setContentDescription("Камера документа. Коснись для фокусировки.");surface.setOnClickListener(v->{if(!guidedReady||!easyPoints)focusOnly();});surface.setOnTouchListener((v,event)->{if(event.getAction()==MotionEvent.ACTION_UP){if(guidedReady&&easyPoints&&liveDots!=null&&!capturing&&!saving&&!calibrating){float x=event.getX()/v.getWidth(),y=event.getY()/v.getHeight();int closest=-1;double distance=.17;for(int i=0;i<4;i++)if(!completed[i]){double d=Math.hypot(liveDots[i*2]-x,liveDots[i*2+1]-y);if(d<distance){closest=i;distance=d;}}if(closest>=0){preferredPoint=closest;gate.reset();}}v.performClick();}return true;});previewFrame.addView(surface,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        guide=new Guide();guide.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);previewFrame.addView(guide,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
        root.addView(previewFrame,new LinearLayout.LayoutParams(-1,0,1));
        TextView help=new TextView(this);help.setText("В режиме «без наведения» держи весь лист в кадре: точки снимутся по очереди. Нужную точку можно выбрать касанием.");help.setTextColor(0xFFAFC4B8);help.setTextSize(11);help.setPadding(dp(8),dp(10),dp(8),dp(8));settings.addView(help);
        shutter=button("Сфотографировать",()->capture(false,-1));shutter.setEnabled(false);
        LinearLayout controls=new LinearLayout(this);controls.setOrientation(LinearLayout.HORIZONTAL);torch=button("Подсветка",this::toggleTorch);torch.setEnabled(false);Button back=button("Назад",()->{if(!saving)finish();});controls.addView(torch,new LinearLayout.LayoutParams(0,-2,1));controls.addView(shutter,new LinearLayout.LayoutParams(0,-2,1));finishScan=button("Готово",this::finishGuided);finishScan.setEnabled(false);controls.addView(finishScan,new LinearLayout.LayoutParams(0,-2,1));controls.addView(back,new LinearLayout.LayoutParams(0,-2,1));root.addView(controls);
        setContentView(root);root.requestApplyInsets();
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){status.setText("Нет разрешения на камеру");fail("Разреши GL Scanner доступ к камере в настройках приложения.",false);}
    }
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private Button button(String label,Runnable action){return ScannerUi.button(this,label,action);}
    @Override public void onWindowFocusChanged(boolean focused){
        super.onWindowFocusChanged(focused);
        if(!focused)return;
        if(Build.VERSION.SDK_INT>=30){
            WindowInsetsController bars=getWindow().getInsetsController();
            if(bars!=null){
                bars.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                bars.hide(WindowInsets.Type.systemBars());
            }
        }else{
            getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    |View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }
    @Override protected void onResume(){super.onResume();resumed=true;if(!saving){capturing=false;taking=false;openPreview();}}
    @Override protected void onPause(){resumed=false;stopCalibration(false);generation++;gate.reset();cancelTimeouts();closeCamera();super.onPause();}
    @Override protected void onDestroy(){writer.execute(()->{if(engine!=null){engine.close();engine=null;}});writer.shutdown();super.onDestroy();}
    @Override public void onBackPressed(){if(!saving)super.onBackPressed();}
    @Override public void surfaceCreated(SurfaceHolder holder){openPreview();}
    @Override public void surfaceChanged(SurfaceHolder holder,int format,int width,int height){openPreview();}
    @Override public void surfaceDestroyed(SurfaceHolder holder){generation++;gate.reset();if(!saving){capturing=false;taking=false;}cancelTimeouts();closeCamera();}

    private void openPreview() {
        if(!resumed||saving||errorShown||camera!=null||surface==null||surface.getHolder().getSurface()==null||!surface.getHolder().getSurface().isValid())return;
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
        try {
            int id=-1;Camera.CameraInfo info=new Camera.CameraInfo();
            for(int i=0;i<Camera.getNumberOfCameras();i++){Camera.getCameraInfo(i,info);if(info.facing==Camera.CameraInfo.CAMERA_FACING_BACK){id=i;break;}}
            if(id<0)throw new IOException("Задняя камера не найдена");Camera.getCameraInfo(id,info);
            Camera opened=Camera.open(id);camera=opened;
            opened.setErrorCallback((error,c)->{if(camera==c&&resumed){closeCamera();fail("Камера остановилась. Закрой другие приложения, использующие камеру, и повтори.",true);}});
            Camera.Parameters parameters=opened.getParameters();
            List<Camera.Size> pictures=parameters.getSupportedPictureSizes();
            List<Camera.Size> previews=parameters.getSupportedPreviewSizes();
            int[][] previewSizes=dimensions(previews);
            int pictureIndex=CameraPolicy.picture(dimensions(pictures),previewSizes,photoQuality);
            if(pictureIndex<0)throw new IOException("Нет подходящего размера снимка");
            Camera.Size picture=pictures.get(pictureIndex);
            int previewIndex=CameraPolicy.preview(previewSizes,picture.width,picture.height);
            if(previewIndex<0)throw new IOException("Нет подходящего размера предпросмотра");
            Camera.Size preview=previews.get(previewIndex);
            Camera.Size defaultPreview=parameters.getPreviewSize();
            parameters.setPictureSize(picture.width,picture.height);parameters.setPictureFormat(ImageFormat.JPEG);parameters.setJpegQuality(PhotoQuality.jpeg(photoQuality));
            parameters.setPreviewSize(preview.width,preview.height);parameters.setPreviewFormat(ImageFormat.NV21);
            List<String> focus=parameters.getSupportedFocusModes();
            if(focus!=null&&focus.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE))parameters.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE);
            else if(focus!=null&&focus.contains(Camera.Parameters.FOCUS_MODE_AUTO))parameters.setFocusMode(Camera.Parameters.FOCUS_MODE_AUTO);
            List<String> flash=parameters.getSupportedFlashModes();
            if(flash!=null&&flash.contains(Camera.Parameters.FLASH_MODE_OFF))parameters.setFlashMode(Camera.Parameters.FLASH_MODE_OFF);
            int display=displayDegrees();boolean front=info.facing==Camera.CameraInfo.CAMERA_FACING_FRONT;
            int rotation=CameraPolicy.previewRotation(info.orientation,display,front);
            parameters.setRotation(CameraPolicy.jpegRotation(info.orientation,display,front));
            try{
                opened.setParameters(parameters);
            }catch(RuntimeException unsupported){
                Camera.Parameters fallback=opened.getParameters();
                fallback.setPictureSize(picture.width,picture.height);
                fallback.setPictureFormat(ImageFormat.JPEG);
                fallback.setPreviewSize(defaultPreview.width,defaultPreview.height);
                fallback.setRotation(CameraPolicy.jpegRotation(info.orientation,display,front));
                fallback.setJpegQuality(PhotoQuality.jpeg(photoQuality));
                try{
                    opened.setParameters(fallback);
                }catch(RuntimeException combinationRejected){
                    fallback=opened.getParameters();
                    fallback.setRotation(CameraPolicy.jpegRotation(info.orientation,display,front));
                    opened.setParameters(fallback);
                }
            }
            Camera.Parameters active=opened.getParameters();
            picture=active.getPictureSize();
            preview=active.getPreviewSize();
            if(active.getPreviewFormat()!=ImageFormat.NV21)
                throw new IOException("Камера не поддерживает формат предпросмотра NV21");
            opened.setDisplayOrientation(rotation);
            previewWidth=preview.width;
            previewHeight=preview.height;
            previewRotation=rotation;
            previewFrame.ratio=(rotation==90||rotation==270)
                    ?(double)preview.height/preview.width:(double)preview.width/preview.height;
            previewFrame.requestLayout();opened.setPreviewDisplay(surface.getHolder());opened.addCallbackBuffer(new byte[preview.width*preview.height*3/2+1]);opened.addCallbackBuffer(new byte[preview.width*preview.height*3/2+1]);opened.setPreviewCallbackWithBuffer(this::onFrame);opened.startPreview();previewReady=true;lightOn=false;torch.setText("Подсветка");
            shutter.setEnabled(true);torch.setEnabled(flash!=null&&flash.contains(Camera.Parameters.FLASH_MODE_TORCH));status.setText(guidedReady?"Наведи центральную мишень на любой кружок · "+doneCount()+"/4":String.format(java.util.Locale.getDefault(),"%d × %d · %.1f МП · сохранение до %d px",picture.width,picture.height,picture.width*(double)picture.height/1000000,PhotoQuality.sourceLimit(photoQuality)));
        }catch(Exception e){closeCamera();fail("Не удалось включить камеру. "+(e.getMessage()==null?"Попробуй ещё раз.":e.getMessage()),true);}
    }
    private int displayDegrees(){switch(getWindowManager().getDefaultDisplay().getRotation()){case Surface.ROTATION_90:return 90;case Surface.ROTATION_180:return 180;case Surface.ROTATION_270:return 270;default:return 0;}}
    private static int[][] dimensions(List<Camera.Size> sizes){
        if(sizes==null)return new int[0][2];
        int[][] values=new int[sizes.size()][2];
        for(int i=0;i<sizes.size();i++){
            values[i][0]=sizes.get(i).width;
            values[i][1]=sizes.get(i).height;
        }
        return values;
    }
    private void closeCamera(){previewReady=false;if(shutter!=null)shutter.setEnabled(false);if(torch!=null)torch.setEnabled(false);Camera old=camera;camera=null;if(old!=null){try{old.setPreviewCallbackWithBuffer(null);old.setErrorCallback(null);old.cancelAutoFocus();old.stopPreview();}catch(RuntimeException ignored){}try{old.release();}catch(RuntimeException ignored){}}}
    private void cancelTimeouts(){if(focusTimeout!=null)handler.removeCallbacks(focusTimeout);if(shotTimeout!=null)handler.removeCallbacks(shotTimeout);focusTimeout=null;shotTimeout=null;}
    private void focusOnly(){Camera c=camera;if(c==null||!previewReady||capturing||saving)return;try{c.cancelAutoFocus();c.autoFocus((ok,current)->{if(camera==current&&resumed&&!capturing)status.setText(ok?"Фокус готов. Можно снимать.":"Держи телефон ровно и нажми кнопку снимка");});}catch(RuntimeException ignored){}}
    private void toggleTorch(){if(camera==null||capturing||saving)return;try{Camera.Parameters p=camera.getParameters();p.setFlashMode(lightOn?Camera.Parameters.FLASH_MODE_OFF:Camera.Parameters.FLASH_MODE_TORCH);camera.setParameters(p);lightOn=!lightOn;torch.setText(lightOn?"Подсветка: вкл.":"Подсветка");}catch(RuntimeException e){Toast.makeText(this,"Не удалось переключить подсветку",Toast.LENGTH_SHORT).show();}}
    private void capture(boolean automatic,int point){
        final Camera c=camera;if(c==null||!previewReady||capturing||saving||calibrating)return;
        if(guidedReady){if(point<0)point=easyPoints?nextPoint():nearestPoint(.14);if(point<0){Toast.makeText(this,"Наведи центральную мишень на кружок",Toast.LENGTH_SHORT).show();return;}}
        selectedPoint=point;if(guidedReady&&point>=0&&liveDots!=null){captureAnchorX=liveDots[point*2];captureAnchorY=liveDots[point*2+1];}autoShot=automatic;capturing=true;taking=false;guidedSwitch.setEnabled(false);easySwitch.setEnabled(false);qualitySelector.setEnabled(false);finishScan.setEnabled(false);shutter.setEnabled(false);torch.setEnabled(false);status.setText("Фокусировка…");final int token=++generation;
        focusTimeout=()->{if(autoShot&&guidedReady)focusNotReady(token);else askUnfocused(c,token);};handler.postDelayed(focusTimeout,1800);
        try{String mode=c.getParameters().getFocusMode();if(Camera.Parameters.FOCUS_MODE_AUTO.equals(mode)||Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE.equals(mode)){c.cancelAutoFocus();Camera.Parameters focusParameters=c.getParameters();List<String> supportedFocus=focusParameters.getSupportedFocusModes();if(supportedFocus!=null&&supportedFocus.contains(Camera.Parameters.FOCUS_MODE_AUTO))focusParameters.setFocusMode(Camera.Parameters.FOCUS_MODE_AUTO);if(focusParameters.getMaxNumFocusAreas()>0&&!pointFocusUnsupported){focusParameters.setFocusAreas(Collections.singletonList(new Camera.Area(focusRect(),1000)));try{c.setParameters(focusParameters);}catch(RuntimeException unsupported){pointFocusUnsupported=true;Camera.Parameters plain=c.getParameters();plain.setFocusAreas(null);if(supportedFocus!=null&&supportedFocus.contains(Camera.Parameters.FOCUS_MODE_AUTO))plain.setFocusMode(Camera.Parameters.FOCUS_MODE_AUTO);c.setParameters(plain);Toast.makeText(this,"Камера не приняла область фокуса. Используется обычный автофокус.",Toast.LENGTH_LONG).show();}}c.autoFocus((ok,current)->{if(current!=camera||token!=generation||!resumed||!capturing)return;if(!ok){if(autoShot&&guidedReady)focusNotReady(token);else askUnfocused(current,token);}else{cancelTimeouts();handler.postDelayed(()->shoot(current,token),180);}});}else shoot(c,token);}catch(RuntimeException e){if(autoShot&&guidedReady)focusNotReady(token);else askUnfocused(c,token);}
    }
    private void askUnfocused(Camera c,int token){if(token!=generation||camera!=c||!resumed||saving||taking)return;cancelTimeouts();final int manualToken=++generation;status.setText("Камера не подтвердила фокус. Держи телефон ровно.");new AlertDialog.Builder(this).setTitle("Фокус не подтверждён").setMessage("Чтобы мелкий текст был чётким, лучше повторить фокусировку.").setPositiveButton("Повторить",(d,w)->{capturing=false;capture(false,selectedPoint);}).setNeutralButton("Снять всё равно",(d,w)->shoot(c,manualToken)).setNegativeButton("Отмена",(d,w)->{generation++;capturing=false;taking=false;easySwitch.setEnabled(true);shutter.setEnabled(previewReady);finishScan.setEnabled(guidedReady);qualitySelector.setEnabled(!guidedReady);guidedSwitch.setEnabled(!guidedReady);torch.setEnabled(supportsTorch());}).setCancelable(false).show();}
    private void shoot(Camera c,int token){
        if(camera!=c||token!=generation||!resumed||taking||saving||!capturing)return;
        if(autoShot&&guidedReady&&(SystemClock.elapsedRealtime()-trackedAt>800||selectedPoint<0||liveDots==null||(!easyPoints&&Math.hypot(liveDots[selectedPoint*2]-.5,liveDots[selectedPoint*2+1]-.5)>.14)||Math.hypot(liveDots[selectedPoint*2]-captureAnchorX,liveDots[selectedPoint*2+1]-captureAnchorY)>gate.driftLimit())){focusNotReady(token);return;}
        taking=true;cancelTimeouts();status.setText("Съёмка…");
        shotTimeout=()->{if(token==generation&&!saving){generation++;capturing=false;taking=false;closeCamera();fail("Камера не вернула снимок. Попробуй ещё раз.",true);}};handler.postDelayed(shotTimeout,12000);
        try{c.takePicture(null,null,(data,current)->{
            if(camera!=current||token!=generation||!resumed||saving)return;
            if(data==null||data.length<4){captureFailed("Получен пустой снимок");return;}
            saving=true;cancelTimeouts();status.setText(guidedReady?"Проверка резкости снимка…":"Обработка первого снимка…");
            final boolean useGuided=guidedSwitch.isChecked();final boolean isPoint=guidedReady;final int pointIndex=selectedPoint;
            writer.execute(()->processPicture(data,useGuided,isPoint,pointIndex));
        });}catch(RuntimeException e){captureFailed("Не удалось сделать снимок: "+e.getMessage());}
    }
    private void captureFailed(String message){generation++;cancelTimeouts();capturing=false;taking=false;closeCamera();fail(message,true);}
    private void fail(String message,boolean retry){
        if(isFinishing()||isDestroyed()||errorShown)return;errorShown=true;status.setText(message);
        AlertDialog.Builder d=new AlertDialog.Builder(this).setTitle("Камера GL Scanner").setMessage(message).setNegativeButton("Назад",(dialog,which)->{errorShown=false;finish();});
        if(retry)d.setPositiveButton("Повторить",(dialog,which)->{errorShown=false;capturing=false;taking=false;easySwitch.setEnabled(true);guidedSwitch.setEnabled(!guidedReady);qualitySelector.setEnabled(!guidedReady);openPreview();});
        d.setCancelable(false).show();
    }
    private boolean supportsTorch(){try{if(camera==null)return false;List<String> flash=camera.getParameters().getSupportedFlashModes();return flash!=null&&flash.contains(Camera.Parameters.FLASH_MODE_TORCH);}catch(RuntimeException unavailable){return false;}}

    private int nextPoint(){if(preferredPoint>=0&&!completed[preferredPoint])return preferredPoint;for(int i=0;i<4;i++)if(!completed[i])return i;return -2;}
    private Rect focusRect(){float x=easyPoints&&guidedReady?captureAnchorX:.5f,y=easyPoints&&guidedReady?captureAnchorY:.5f;int[] area=CameraPolicy.focusArea(x,y,previewRotation);return new Rect(area[0],area[1],area[2],area[3]);}
    private void startCalibration(){if(calibrating){stopCalibration(false);return;}if(!guidedReady){new AlertDialog.Builder(this).setTitle("Настройка фиксации").setMessage("Сначала сними весь лист. Затем нажми калибровку и держи телефон на месте около трёх секунд. Настроится допуск небольшого дрожания рук.").setPositiveButton("Понятно",null).show();return;}if(capturing||saving)return;calibrating=true;calibration=new FixationCalibration();gate.reset();calibrationButton.setText("Калибровка: стоп");calibrationTimeout=()->{if(calibrating){stopCalibration(false);Toast.makeText(this,"Не удалось измерить удержание. Попробуй при хорошем свете, держа телефон спокойно.",Toast.LENGTH_LONG).show();}};handler.postDelayed(calibrationTimeout,15000);}
    private void stopCalibration(boolean apply){if(!calibrating)return;calibrating=false;if(calibrationTimeout!=null)handler.removeCallbacks(calibrationTimeout);if(apply){float step=calibration.step(),drift=calibration.drift();gate.configure(step,drift);getSharedPreferences(PhotoQuality.PREFS,MODE_PRIVATE).edit().putFloat("guided-step",step).putFloat("guided-drift",drift).apply();Toast.makeText(this,"Фиксация настроена и сохранена",Toast.LENGTH_LONG).show();}gate.cooldown(SystemClock.elapsedRealtime());if(calibrationButton!=null)calibrationButton.setText("Калибровка фиксации");}
    private int doneCount(){int n=0;for(boolean b:completed)if(b)n++;return n;}
    private int nearestPoint(double threshold){if(liveDots==null||SystemClock.elapsedRealtime()-trackedAt>800)return -1;int best=-1;for(int i=0;i<4;i++)if(!completed[i]){double d=Math.hypot(liveDots[i*2]-.5,liveDots[i*2+1]-.5);if(d<threshold){threshold=d;best=i;}}return best;}
    private void focusNotReady(int token){if(token!=generation||saving||taking)return;generation++;cancelTimeouts();capturing=false;autoShot=false;easySwitch.setEnabled(true);gate.cooldown(SystemClock.elapsedRealtime());shutter.setEnabled(previewReady);finishScan.setEnabled(guidedReady);torch.setEnabled(supportsTorch());status.setText("Держи мишень на кружке до подтверждения фокуса · "+doneCount()+"/4");}
    private void onFrame(byte[] data,Camera source){
        if(source!=camera||data==null)return;
        long now=SystemClock.elapsedRealtime();
        if(resumed&&guidedReady&&!saving&&!taking&&now-lastTrack>=230&&trackingBusy.compareAndSet(false,true)){
            lastTrack=now;final long capturedAt=now;final int w=previewWidth,h=previewHeight,rotation=previewRotation;byte[] gray=Arrays.copyOf(data,w*h);
            writer.execute(()->{float[] dots=null;Mat frame=new Mat(h,w,CvType.CV_8UC1);try{frame.put(0,0,gray);if(rotation==90)Core.rotate(frame,frame,Core.ROTATE_90_CLOCKWISE);else if(rotation==180)Core.rotate(frame,frame,Core.ROTATE_180);else if(rotation==270)Core.rotate(frame,frame,Core.ROTATE_90_COUNTERCLOCKWISE);if(engine!=null)dots=engine.track(frame);}catch(Exception ignored){}finally{frame.release();trackingBusy.set(false);}final float[] mapped=SystemClock.elapsedRealtime()-capturedAt<800?dots:null;handler.post(()->{
                if(!resumed||!guidedReady||saving||taking)return;liveDots=mapped;if(mapped!=null)trackedAt=SystemClock.elapsedRealtime();guide.invalidate();if(calibrating){if(calibration.add(mapped,SystemClock.elapsedRealtime()))stopCalibration(true);else status.setText("Держи телефон спокойно · настройка "+calibration.count()+"/12");return;}if(!capturing){int target=gate.update(mapped,completed,SystemClock.elapsedRealtime(),easyPoints?nextPoint():-1);if(target>=0)capture(true,target);else status.setText(mapped==null?"Лист потерян. Верни камеру к документу · "+doneCount()+"/4":(gate.activeTarget(SystemClock.elapsedRealtime())>=0?"Держи ровно — заполняется кольцо · ":(easyPoints?"Держи лист в кадре — точки снимутся сами · ":"Совмести мишень с кружком · "))+doneCount()+"/4");}
            });});
        }
        try{if(source==camera)source.addCallbackBuffer(data);}catch(RuntimeException ignored){}
    }
    private void processPicture(byte[] data,boolean guided,boolean isPoint,int pointIndex){
        File temp=new File(getFilesDir(),"point-raw.jpg"),normalized=new File(getFilesDir(),"point-normalized.jpg"),target=new File(getFilesDir(),"capture.jpg");
        try{
            try(FileOutputStream out=new FileOutputStream(temp)){out.write(data);out.getFD().sync();}
            ScanEngine.normalizeCapture(temp,normalized,PhotoQuality.sourceLimit(photoQuality),PhotoQuality.jpeg(photoQuality));float[] quad=null;
            if(!isPoint&&guided){Bitmap preview=ScanEngine.load(normalized,1200);try{quad=ScanEngine.detect(preview);}finally{preview.recycle();}}
            if(!isPoint){if(!normalized.renameTo(target))throw new IOException("Не удалось сохранить снимок");if(!guided){handler.post(this::returnPhoto);return;}
                if(engine!=null)engine.close();engine=new GuidedEngine();boolean trackable=engine.begin(target,quad,PhotoQuality.guidedLimit(photoQuality));handler.post(()->{if(isDestroyed())return;guidedReady=true;finishScan.setEnabled(true);shutter.setText("Снять точку");restartAfterPicture();if(!trackable)new AlertDialog.Builder(this).setTitle("Мало деталей на листе").setMessage("Не удалось уверенно привязать точки. Можно использовать первый снимок кнопкой «Готово» или вернуться и переснять лист ближе.").setPositiveButton("Понятно",null).show();});
            }else{
                boolean added=engine!=null&&engine.add(normalized);handler.post(()->{if(isDestroyed())return;if(added){completed[pointIndex]=true;preferredPoint=-1;guide.invalidate();}restartAfterPicture();if(added&&doneCount()==4)finishGuided();else if(!added)Toast.makeText(this,"Лист не удалось отследить. Держи его в кадре и наведи на точку ещё раз.",Toast.LENGTH_LONG).show();});
            }
        }catch(Exception|OutOfMemoryError e){handler.post(()->{saving=false;capturing=false;taking=false;if(!isDestroyed()){closeCamera();fail(e instanceof OutOfMemoryError?"Недостаточно памяти для снимков. Используй обычную съёмку.":"Ошибка обработки снимка: "+e.getMessage(),true);}});}finally{temp.delete();normalized.delete();}
    }
    private void restartAfterPicture(){saving=false;capturing=false;taking=false;easySwitch.setEnabled(true);gate.cooldown(SystemClock.elapsedRealtime());finishScan.setEnabled(guidedReady);guidedSwitch.setEnabled(!guidedReady);qualitySelector.setEnabled(!guidedReady);if(camera!=null&&resumed){try{camera.startPreview();previewReady=true;shutter.setEnabled(true);torch.setEnabled(supportsTorch());status.setText((easyPoints?"Держи телефон на месте · ":"Наведи мишень на кружок · ")+doneCount()+"/4");}catch(RuntimeException e){closeCamera();openPreview();}}else if(resumed)openPreview();}
    private void finishGuided(){if(!guidedReady||saving||capturing)return;saving=true;shutter.setEnabled(false);finishScan.setEnabled(false);status.setText("Сохранение самого чёткого снимка…");closeCamera();writer.execute(()->{
        File combined=new File(getFilesDir(),"combined.jpg");try{if(engine!=null&&engine.count()>1){engine.finish(combined);if(!combined.renameTo(new File(getFilesDir(),"capture.jpg")))throw new IOException("Не удалось сохранить выбранный снимок");}handler.post(this::returnPhoto);}catch(Exception|OutOfMemoryError e){combined.delete();handler.post(()->{saving=false;if(!isDestroyed())new AlertDialog.Builder(this).setTitle("Не удалось сохранить результат серии").setMessage("Первый снимок сохранён. Использовать его?").setPositiveButton("Использовать",(d,w)->returnPhoto()).setNegativeButton("Продолжить",(d,w)->restartAfterPicture()).show();});}
    });}
    private void returnPhoto(){if(isDestroyed())return;saving=false;setResult(RESULT_OK);finish();}
    private final class PreviewFrame extends FrameLayout {
        double ratio=3.0/4.0;
        PreviewFrame(){super(CameraActivity.this);setBackgroundColor(Color.BLACK);}
        @Override protected void onMeasure(int widthSpec,int heightSpec){
            int width=MeasureSpec.getSize(widthSpec),height=MeasureSpec.getSize(heightSpec);
            setMeasuredDimension(width,height);
            int[] fit=CameraPolicy.fit(width,height,ratio);
            int fittedWidth=MeasureSpec.makeMeasureSpec(fit[0],MeasureSpec.EXACTLY);
            int fittedHeight=MeasureSpec.makeMeasureSpec(fit[1],MeasureSpec.EXACTLY);
            for(int i=0;i<getChildCount();i++)getChildAt(i).measure(fittedWidth,fittedHeight);
        }
    }
    private final class Guide extends View {
        private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        Guide(){super(CameraActivity.this);setClickable(false);}
        @Override protected void onDraw(Canvas c){float pad=Math.min(getWidth(),getHeight())*.075f,len=dp(24);paint.setColor(0xCC55E6A5);paint.setStrokeWidth(dp(2));float x=pad,y=pad,r=getWidth()-pad,b=getHeight()-pad;c.drawLine(x,y,x+len,y,paint);c.drawLine(x,y,x,y+len,paint);c.drawLine(r,y,r-len,y,paint);c.drawLine(r,y,r,y+len,paint);c.drawLine(x,b,x+len,b,paint);c.drawLine(x,b,x,b-len,paint);c.drawLine(r,b,r-len,b,paint);c.drawLine(r,b,r,b-len,paint);
            if(guidedReady){float cx=getWidth()/2f,cy=getHeight()/2f;paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(dp(2));paint.setColor(Color.WHITE);if(!easyPoints){paint.setColor(0x88438CFF);paint.setStrokeWidth(dp(1));c.drawOval(cx-getWidth()*.14f,cy-getHeight()*.14f,cx+getWidth()*.14f,cy+getHeight()*.14f,paint);paint.setColor(Color.WHITE);paint.setStrokeWidth(dp(2));c.drawCircle(cx,cy,dp(16),paint);c.drawLine(cx-dp(7),cy,cx+dp(7),cy,paint);c.drawLine(cx,cy-dp(7),cx,cy+dp(7),paint);}
                if(liveDots!=null&&SystemClock.elapsedRealtime()-trackedAt<800){for(int i=0;i<4;i++){if(completed[i])continue;float xx=liveDots[i*2]*getWidth(),yy=liveDots[i*2+1]*getHeight();if(xx<0||xx>getWidth()||yy<0||yy>getHeight())continue;long now=SystemClock.elapsedRealtime();boolean focusing=capturing&&selectedPoint==i;boolean holding=gate.activeTarget(now)==i;float progress=focusing?1:(holding?gate.progress(now):0);
                    paint.setColor(holding||focusing?0xFF42E6A0:GREEN);paint.setStrokeWidth(dp(2));c.drawCircle(xx,yy,dp(25),paint);
                    if(holding||focusing){paint.setColor(0x553D6B58);paint.setStrokeWidth(dp(4));float radius=dp(31);c.drawCircle(xx,yy,radius,paint);paint.setStrokeCap(Paint.Cap.ROUND);paint.setColor(0xFF42E6A0);c.drawArc(xx-radius,yy-radius,xx+radius,yy+radius,-90,360*progress,false,paint);paint.setStrokeCap(Paint.Cap.BUTT);}
                    paint.setColor(holding||focusing?0xFF42E6A0:GREEN);paint.setStyle(Paint.Style.FILL);paint.setTextSize(dp(17));paint.setTextAlign(Paint.Align.CENTER);c.drawText(String.valueOf(i+1),xx,yy+dp(6),paint);paint.setStyle(Paint.Style.STROKE);}}
                paint.setStyle(Paint.Style.FILL);
                // Animate only the overlay. No camera frames or document pixels are modified.
                if(resumed&&liveDots!=null&&!saving&&!taking&&SystemClock.elapsedRealtime()-trackedAt<800)postInvalidateOnAnimation();
            }
        }
    }
}
