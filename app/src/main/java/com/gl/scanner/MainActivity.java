package com.gl.scanner;

import android.app.*;
import android.os.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.Manifest;
import android.content.pm.PackageManager;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import android.text.InputType;
import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    static final int BG=0xFF000000,PANEL=0xFF0B0E14,GREEN=0xFF438CFF,TEXT=0xFFEAF0FA,MUTED=0xFF93A0B5;
    final ExecutorService worker=Executors.newSingleThreadExecutor();final Handler ui=new Handler(Looper.getMainLooper());
    Session session;LinearLayout root,body;TextView subtitle;boolean busy=false,editing=false,preview=false;int editorIndex=-1;Session.Page working;Bitmap editorBitmap,previewBitmap;CropView crop;FrameLayout canvas;TextView editorHelp;Button previewButton;ProgressDialog progress;File lastPdf;String pendingName="";int quality=1;boolean pageSized=false;int previewGeneration=0;
    final ArrayList<Bitmap> thumbnails=new ArrayList<>();
    @Override public void onCreate(Bundle state){super.onCreate(state);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        session=new Session(this);try{session.load();}catch(Exception e){new AlertDialog.Builder(this).setTitle("Черновик не удалось открыть").setMessage("Исходные фотографии сохранены. "+e.getMessage()).setPositiveButton("Понятно",null).show();}
        String path=getPreferences(0).getString("lastPdf","");if(!path.isEmpty()){File f=new File(new File(getFilesDir(),"exports"),path);if(f.isFile())lastPdf=f;}
        quality=getPreferences(0).getInt("quality",2);pageSized=getPreferences(0).getBoolean("pageSized",false);
        home();

    }
    int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    GradientDrawable box(int color,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(16));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
    TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(dp(2),dp(2),dp(2),dp(2));return t;}
    Button button(String s,Runnable click){return ScannerUi.button(this,s,()->{if(!busy)click.run();});}
    View tile(String label,Runnable action){return ScannerUi.tile(this,label,action);}
    LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.TOP);return l;}
    void gap(LinearLayout l,int h){View v=new View(this);l.addView(v,new LinearLayout.LayoutParams(1,dp(h)));}
    void equally(LinearLayout row,View v){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,-2,1);p.setMargins(dp(2),dp(1),dp(2),dp(1));row.addView(v,p);}
    void base(String title,String hint){
        root=column();root.setBackgroundColor(BG);root.setPadding(dp(12),dp(6),dp(12),0);
        root.setOnApplyWindowInsetsListener((v,insets)->{int top,bottom;if(Build.VERSION.SDK_INT>=30){android.graphics.Insets sys=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());top=sys.top;bottom=sys.bottom;}else{top=insets.getSystemWindowInsetTop();bottom=insets.getSystemWindowInsetBottom();}v.setPadding(dp(12),top+dp(6),dp(12),bottom+dp(6));return insets;});
        TextView heading=text(title,20,TEXT);heading.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));root.addView(heading);subtitle=text(hint,11,MUTED);root.addView(subtitle);gap(root,6);setContentView(root);root.requestApplyInsets();
    }
    void freeThumbs(){for(Bitmap b:thumbnails)if(!b.isRecycled())b.recycle();thumbnails.clear();}
    void freeEditor(){previewGeneration++;if(editorBitmap!=null){editorBitmap.recycle();editorBitmap=null;}if(previewBitmap!=null){previewBitmap.recycle();previewBitmap=null;}working=null;crop=null;canvas=null;}
    void home(){
        editing=false;freeEditor();freeThumbs();base("GL Scanner","Документы в PDF  ·  GANS + LEO");
        LinearLayout actions=row();equally(actions,tile("Камера",this::camera));equally(actions,tile("Из галереи",this::gallery));root.addView(actions);gap(root,6);
        LinearLayout library=row();equally(library,tile("Качество",this::photoQualityDialog));equally(library,tile("Сохранённые PDF",this::history));equally(library,tile("Текстовые документы",this::textHistory));root.addView(library);
        TextView selected=text("Качество: "+PhotoQuality.LABELS[PhotoQuality.clamp(getSharedPreferences(PhotoQuality.PREFS,MODE_PRIVATE).getInt("quality",PhotoQuality.HIGH))],11,MUTED);root.addView(selected);gap(root,6);
        ScrollView scroll=new ScrollView(this);body=column();scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        if(getPreferences(0).getBoolean("cameraPending",false)&&new File(getFilesDir(),"capture.jpg").length()>0){body.addView(button("Добавить найденный снимок камеры",this::importCamera));gap(body,10);}
        if(session.pages.isEmpty()){
            LinearLayout empty=column();empty.setPadding(dp(14),dp(14),dp(14),dp(14));empty.setBackground(box(PANEL,0));
            android.view.View mark=new android.view.View(this){
                final android.graphics.drawable.Drawable icon=ScannerUi.iconDrawable(MainActivity.this,"texts");
                @Override protected void onDraw(Canvas canvas){
                    super.onDraw(canvas);
                    int left=(getWidth()-dp(32))/2;
                    icon.setBounds(left,dp(4),left+dp(32),dp(36));
                    icon.draw(canvas);
                }
            };empty.addView(mark,new LinearLayout.LayoutParams(-1,dp(40)));TextView title=text("Сканируй. Редактируй. Сохраняй.",16,TEXT);title.setGravity(Gravity.CENTER);empty.addView(title);gap(empty,8);empty.addView(text("1. Сними лист или выбери фотографию.\n2. Проверь углы и обработку.\n3. Добавь страницы и сохрани PDF.",12,MUTED));gap(empty,8);empty.addView(text("Всё обрабатывается на телефоне.\nЧерновик сохраняется автоматически.",11,GREEN));body.addView(empty);
        } else {
            body.addView(text("Страниц в черновике: "+session.pages.size(),16,TEXT));body.addView(button("Распознать документ в печатный текст",()->recognizePages(-1)));
            for(int i=0;i<session.pages.size();i++)pageRow(i);
            body.addView(button("Очистить черновик",()->new AlertDialog.Builder(this).setTitle("Начать новый документ?").setMessage("Страницы текущего черновика будут удалены. Сохранённые PDF останутся.").setPositiveButton("Очистить",(d,w)->{try{session.clear();home();}catch(Exception e){error(e);}}).setNegativeButton("Отмена",null).show()));gap(body,10);
        }
        if(lastPdf!=null){gap(body,14);body.addView(text("Последний PDF: "+lastPdf.getName(),13,MUTED));LinearLayout r=row();equally(r,button("Открыть",()->openPdf(lastPdf)));equally(r,button("Поделиться",()->sharePdf(lastPdf)));body.addView(r);equally(r,button("Сохранить копию в папку",()->saveCopy(lastPdf)));gap(body,12);}
        gap(root,4);Button export=button("Сохранить PDF"+(session.pages.isEmpty()?"":" · "+session.pages.size()+" стр."),this::exportDialog);export.setEnabled(!session.pages.isEmpty());LinearLayout.LayoutParams exportLayout=new LinearLayout.LayoutParams(dp(180),-2);
        exportLayout.gravity=Gravity.CENTER_HORIZONTAL;
        root.addView(export,exportLayout);
        TextView footer=text("S011  ·  GANS + LEO  ·  Без интернета",10,MUTED);footer.setGravity(Gravity.CENTER);root.addView(footer);
    }
    void pageRow(int index){
        Session.Page p=session.pages.get(index);LinearLayout card=column();card.setPadding(dp(8),dp(8),dp(8),dp(8));card.setBackground(box(PANEL,0));LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2);cp.setMargins(0,dp(5),0,dp(5));body.addView(card,cp);
        LinearLayout top=row();ImageView thumb=new ImageView(this);thumb.setScaleType(ImageView.ScaleType.FIT_CENTER);thumb.setBackgroundColor(0xFF080A0D);top.addView(thumb,new LinearLayout.LayoutParams(dp(56),dp(72)));thumb.setContentDescription("Страница "+(index+1));
        LinearLayout info=column();info.setPadding(dp(12),0,0,0);info.addView(text("Страница "+(index+1),15,TEXT));info.addView(text(ScanEngine.MODE_LABELS[p.mode],13,MUTED));LinearLayout pageActions=row();equally(pageActions,button("Править",()->edit(index)));equally(pageActions,button("Текст",()->recognizePages(index)));info.addView(pageActions);top.addView(info,new LinearLayout.LayoutParams(0,-2,1));card.addView(top);
        LinearLayout controls=row();Button up=button("↑",()->move(index,-1));up.setContentDescription("Переместить страницу выше");up.setEnabled(index>0);equally(controls,up);Button down=button("↓",()->move(index,1));down.setContentDescription("Переместить страницу ниже");down.setEnabled(index<session.pages.size()-1);equally(controls,down);equally(controls,button("Удалить",()->new AlertDialog.Builder(this).setMessage("Удалить страницу "+(index+1)+"?").setPositiveButton("Удалить",(d,w)->{try{session.remove(index);home();}catch(Exception e){error(e);}}).setNegativeButton("Отмена",null).show()));card.addView(controls);
        // Thumbnails are decoded in sequence, then attached only to the current screen.
        LinearLayout generation=body;Session.Page snapshot=p.copy();worker.execute(()->{try{Bitmap s=ScanEngine.load(session.source(snapshot),320);Bitmap b;try{b=ScanEngine.render(s,snapshot.corners,snapshot.rotation,snapshot.mode,240);}finally{s.recycle();}ui.post(()->{if(body==generation&&!editing&&!isDestroyed()){thumbnails.add(b);thumb.setImageBitmap(b);}else b.recycle();});}catch(Exception ignored){}});
    }
    void move(int at,int delta){Collections.swap(session.pages,at,at+delta);try{session.save();home();}catch(Exception e){Collections.swap(session.pages,at,at+delta);error(e);}}
    void photoQualityDialog(){int current=PhotoQuality.clamp(getSharedPreferences(PhotoQuality.PREFS,MODE_PRIVATE).getInt("quality",PhotoQuality.HIGH));new AlertDialog.Builder(this).setTitle("Качество снимков").setSingleChoiceItems(PhotoQuality.LABELS,current,(dialog,which)->{getSharedPreferences(PhotoQuality.PREFS,MODE_PRIVATE).edit().putInt("quality",which).apply();dialog.dismiss();home();}).setNegativeButton("Закрыть",null).show();}
    void camera(){
        if(session.pages.size()>=50){toast("В одном черновике — до 50 страниц");return;}
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.CAMERA},201);return;}
        try{new File(getFilesDir(),"capture.jpg").delete();getPreferences(0).edit().putBoolean("cameraPending",true).commit();startActivityForResult(new Intent(this,CameraActivity.class),101);}catch(Exception e){clearCapture();error(new IOException("Не удалось открыть встроенную камеру.",e));}
    }
    @Override public void onRequestPermissionsResult(int request,String[] permissions,int[] grants){super.onRequestPermissionsResult(request,permissions,grants);if(request==201){if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED){camera();}else{new AlertDialog.Builder(this).setTitle("Доступ к камере").setMessage("Для съёмки документов разреши GL Scanner доступ к камере. Импорт из галереи работает без этого разрешения.").setPositiveButton("Настройки",(d,w)->{try{startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())));}catch(Exception e){error(e);}}).setNegativeButton("Позже",null).show();}}}

    void clearCapture(){getPreferences(0).edit().putBoolean("cameraPending",false).commit();new File(getFilesDir(),"capture.jpg").delete();}
    void gallery(){if(session.pages.size()>=50){toast("В одном черновике — до 50 страниц");return;}try{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE);i.putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);startActivityForResult(i,102);}catch(Exception e){error(e);}}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);
        if(request==104){String saved=getPreferences(0).getString("lastPdf","");File f=new File(new File(getFilesDir(),"exports"),saved);if(f.isFile())lastPdf=f;home();}
        if(request==101){if(result==RESULT_OK||new File(getFilesDir(),"capture.jpg").length()>0)importCamera();else clearCapture();}
        if(request==102&&result==RESULT_OK&&data!=null){ArrayList<Uri> uris=new ArrayList<>();if(data.getClipData()!=null){for(int i=0;i<data.getClipData().getItemCount();i++)uris.add(data.getClipData().getItemAt(i).getUri());}else if(data.getData()!=null)uris.add(data.getData());importUris(uris);}
        if(request==103&&result==RESULT_OK&&data!=null&&data.getData()!=null){String name=getPreferences(0).getString("copyPdf","");File f=new File(new File(getFilesDir(),"exports"),name);if(!f.isFile()){error(new IOException("Исходный PDF не найден"));return;}Uri dest=data.getData();runTask("Сохранение PDF…",()->{try(InputStream in=new FileInputStream(f);OutputStream out=getContentResolver().openOutputStream(dest,"wt")){if(out==null)throw new IOException("Папка недоступна");copy(in,out);}return null;},v->{toast("PDF сохранён в выбранную папку");});}
    }
    void importCamera(){File f=new File(getFilesDir(),"capture.jpg");if(!f.isFile()||f.length()==0){clearCapture();toast("Камера не сохранила снимок");return;}
        runTask("Обработка снимка…",()->session.addNormalizedFile(f),p->{clearCapture();home();edit(session.pages.size()-1);});
    }
    static class Imported {int first;int count;int failed;}
    void importUris(ArrayList<Uri> uris){runTask("Добавление фотографий…",()->{Imported r=new Imported();r.first=session.pages.size();for(Uri uri:uris){if(session.pages.size()>=50)break;File tmp=new File(getCacheDir(),"incoming.jpg");Bitmap b=null;try{try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(tmp)){if(in==null)throw new IOException("Файл недоступен");copy(in,out);}b=ScanEngine.load(tmp,PhotoQuality.sourceLimit(getSharedPreferences(PhotoQuality.PREFS,MODE_PRIVATE).getInt("quality",PhotoQuality.HIGH)));b=ScanEngine.orient(b,tmp);session.add(b,PhotoQuality.jpeg(getSharedPreferences(PhotoQuality.PREFS,MODE_PRIVATE).getInt("quality",PhotoQuality.HIGH)));r.count++;}catch(Exception e){r.failed++;}finally{if(b!=null)b.recycle();tmp.delete();}}return r;},r->{home();if(r.failed>0)toast("Не удалось прочитать файлов: "+r.failed);if(r.count==1)edit(r.first);else if(r.count>1)toast("Добавлено страниц: "+r.count+". Проверь границы каждой страницы.");else toast("Изображения не добавлены. Максимум — 50 страниц.");});}
    void edit(int index){Session.Page p=session.pages.get(index).copy();runTask("Открытие страницы…",()->ScanEngine.load(session.source(p),2200),b->{freeThumbs();freeEditor();editorBitmap=b;working=p;editorIndex=index;editing=true;preview=false;editorScreen();});}
    void editorScreen(){
        base("Страница "+(editorIndex+1),"Проверь все четыре угла перед сохранением");
        editorHelp=text(working.detected?"Границы найдены автоматически. Уточни их пальцем.":"Передвинь зелёные углы к краям листа. На светлом фоне границы могут не определиться.",13,MUTED);root.addView(editorHelp);
        canvas=new FrameLayout(this);crop=new CropView(this,editorBitmap,working.corners);canvas.addView(crop,new FrameLayout.LayoutParams(-1,-1));root.addView(canvas,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout tools=row();equally(tools,button("Авто",this::autoCrop));equally(tools,button("Весь кадр",()->{System.arraycopy(Detector.full(),0,working.corners,0,8);showCrop();}));equally(tools,button("↻ 90°",()->{working.rotation=(working.rotation+1)%4;renderPreview();}));root.addView(tools);
        LinearLayout modes=row();String[] labels=ScanEngine.MODE_LABELS;for(int i=0;i<labels.length;i++){final int mode=i;Button b=button(labels[i],()->{working.mode=mode;renderPreview();});b.setContentDescription("Обработка: "+labels[i]);b.setSelected(working.mode==i);equally(modes,b);}root.addView(modes);
        LinearLayout bottom=row();equally(bottom,button("Назад к страницам",this::leaveEditor));previewButton=button("Просмотр",()->{if(preview)showCrop();else renderPreview();});equally(bottom,previewButton);equally(bottom,button("Готово",this::commitEdit));equally(bottom,button("PDF",()->{commitEdit();if(!editing)exportDialog();}));equally(bottom,button("Распознать текст",()->{int at=editorIndex;commitEdit();if(!editing)recognizePages(at);}));root.addView(bottom);
    }
    void showCrop(){previewGeneration++;preview=false;canvas.removeAllViews();canvas.addView(crop,new FrameLayout.LayoutParams(-1,-1));if(previewBitmap!=null){previewBitmap.recycle();previewBitmap=null;}previewButton.setText("Просмотр");editorHelp.setText("Передвигай углы. Поворот применяется к готовой странице.");}
    void autoCrop(){runTask("Поиск границ…",()->ScanEngine.detect(editorBitmap),q->{if(q!=null){System.arraycopy(q,0,working.corners,0,8);working.detected=true;showCrop();toast("Границы найдены — проверь углы");}else toast("Не удалось уверенно найти края. Выстави углы вручную.");});}
    void renderPreview(){if(!Detector.valid(working.corners)){toast("Углы пересекаются. Расположи их по краям листа.");return;}Session.Page p=working.copy();runTask("Подготовка просмотра…",()->ScanEngine.render(editorBitmap,p.corners,p.rotation,p.mode,1500),b->{if(previewBitmap!=null)previewBitmap.recycle();previewBitmap=b;ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);image.setImageBitmap(b);canvas.removeAllViews();canvas.addView(image,new FrameLayout.LayoutParams(-1,-1));preview=true;previewButton.setText("Границы");editorHelp.setText("Результат: "+ScanEngine.MODE_LABELS[working.mode]+" · поворот "+(working.rotation*90)+"°");});}
    void commitEdit(){if(!Detector.valid(working.corners)){toast("Проверь углы: они не должны пересекаться");return;}Session.Page old=session.pages.set(editorIndex,working.copy());try{session.save();home();}catch(Exception e){session.pages.set(editorIndex,old);error(e);}}
    void leaveEditor(){new AlertDialog.Builder(this).setTitle("Выйти из редактора?").setMessage("Новые правки этой страницы не будут сохранены. Фотография останется в черновике.").setPositiveButton("Выйти",(d,w)->home()).setNegativeButton("Продолжить",null).show();}
    @Override public void onBackPressed(){if(busy)return;if(editing)leaveEditor();else super.onBackPressed();}
    void exportDialog(){if(session.pages.isEmpty())return;
        LinearLayout layout=column();layout.setPadding(dp(20),dp(8),dp(20),dp(8));EditText name=new EditText(this);name.setText("Документ_"+new SimpleDateFormat("yyyy-MM-dd_HH-mm",Locale.US).format(new Date()));name.setSingleLine(true);name.setInputType(InputType.TYPE_CLASS_TEXT);layout.addView(name);
        layout.addView(text("Качество изображения",14,MUTED));Spinner spinner=new Spinner(this);spinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"Компактный · до 1200 px","Стандарт · до 2400 px","Высокое · до 4000 px","Максимальное · как исходник"}));spinner.setSelection(quality);layout.addView(spinner);
        Switch size=new Switch(this);size.setText("Размер страницы по документу");size.setChecked(pageSized);size.setTextColor(TEXT);size.setPadding(0,dp(16),0,dp(16));layout.addView(size);layout.addView(text("Выключено: лист A4 с небольшими полями.\nВключено: пропорции обрезанного документа.",12,MUTED));
        new AlertDialog.Builder(this).setTitle("Сохранить PDF").setView(layout).setPositiveButton("Создать PDF",(d,w)->{quality=spinner.getSelectedItemPosition();pageSized=size.isChecked();getPreferences(0).edit().putInt("quality",quality).putBoolean("pageSized",pageSized).apply();String n=name.getText().toString().trim().replaceAll("[\\p{Cntrl}/\\\\:*?\"<>|]","_");if(n.toLowerCase(Locale.ROOT).endsWith(".pdf"))n=n.substring(0,n.length()-4);if(n.isEmpty())n="Документ";if(n.length()>80)n=n.substring(0,80);export(n);}).setNegativeButton("Отмена",null).show();
    }
    void export(String base){
        File dir=new File(getFilesDir(),"exports");dir.mkdirs();String n=base;int count=2;while(new File(dir,n+".pdf").exists())n=base+"_"+(count++);File target=new File(dir,n+".pdf");ArrayList<Session.Page> pages=new ArrayList<>();for(Session.Page p:session.pages)pages.add(p.copy());final int limit=new int[]{1200,2400,4000,PhotoQuality.workingLimit(Runtime.getRuntime().maxMemory())}[Math.max(0,Math.min(3,quality))];final boolean documentSize=pageSized;
        runTask("Создание PDF: 0 / "+pages.size(),()->{
            File tmp=new File(dir,"building.tmp");
            try{try(JpegPdf pdf=new JpegPdf(tmp,pages.size())){for(int i=0;i<pages.size();i++){Session.Page p=pages.get(i);Bitmap source=ScanEngine.load(session.source(p),limit);Bitmap b;try{b=ScanEngine.render(source,p.corners,p.rotation,p.mode,limit);}finally{source.recycle();}
                try{int w,h,margin;if(documentSize){float s=842f/Math.max(b.getWidth(),b.getHeight());w=Math.max(72,Math.round(b.getWidth()*s));h=Math.max(72,Math.round(b.getHeight()*s));margin=0;}else{w=b.getWidth()>b.getHeight()?842:595;h=b.getWidth()>b.getHeight()?595:842;margin=14;}
                    ByteArrayOutputStream jpeg=new ByteArrayOutputStream();if(!b.compress(Bitmap.CompressFormat.JPEG,quality==0?85:quality==1?94:quality==2?98:100,jpeg))throw new IOException("Не удалось обработать страницу");pdf.add(jpeg.toByteArray(),b.getWidth(),b.getHeight(),w,h,margin);
                }finally{b.recycle();}final int done=i+1;ui.post(()->{if(progress!=null)progress.setMessage("Создание PDF: "+done+" / "+pages.size());});}pdf.finish();}
                if(!tmp.renameTo(target))throw new IOException("Не удалось завершить сохранение PDF");return target;
            }finally{tmp.delete();}
        },f->{lastPdf=f;getPreferences(0).edit().putString("lastPdf",f.getName()).commit();home();new AlertDialog.Builder(this).setTitle("PDF готов").setMessage(f.getName()+"\n"+session.pages.size()+" стр. · "+formatBytes(f.length())+"\n\nСохранён в приложении. Выбери папку для отдельной копии.").setPositiveButton("Выбрать папку",(d,w)->saveCopy(f)).setNeutralButton("Поделиться",(d,w)->sharePdf(f)).setNegativeButton("Готово",null).show();});
    }
    String formatBytes(long n){return n<1024*1024?String.format(Locale.US,"%.0f КБ",n/1024.0):String.format(Locale.US,"%.1f МБ",n/1048576.0);}
    void saveCopy(File f){try{getPreferences(0).edit().putString("copyPdf",f.getName()).commit();Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf").putExtra(Intent.EXTRA_TITLE,f.getName());startActivityForResult(i,103);}catch(Exception e){error(e);}}
    void sharePdf(File f){try{Uri u=FilesProvider.pdf(f.getName());Intent i=new Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM,u).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri("PDF",u));startActivity(Intent.createChooser(i,"Отправить PDF"));}catch(Exception e){error(e);}}
    void openPdf(File f){try{Uri u=FilesProvider.pdf(f.getName());Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(u,"application/pdf").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri("PDF",u));startActivity(i);}catch(ActivityNotFoundException e){toast("Для просмотра PDF установи приложение для чтения PDF");}catch(Exception e){error(e);}}
    void history(){File dir=new File(getFilesDir(),"exports");File[] files=dir.listFiles((d,n)->n.endsWith(".pdf"));if(files==null||files.length==0){toast("Сохранённых PDF пока нет");return;}Arrays.sort(files,(a,b)->Long.compare(b.lastModified(),a.lastModified()));String[] names=new String[files.length];for(int i=0;i<files.length;i++)names[i]=files[i].getName()+" · "+formatBytes(files[i].length());new AlertDialog.Builder(this).setTitle("Сохранённые PDF").setItems(names,(d,w)->{File f=files[w];new AlertDialog.Builder(this).setTitle(f.getName()).setItems(new String[]{"Открыть","Поделиться","Сохранить копию в папку","Удалить PDF"},(dd,at)->{if(at==0)openPdf(f);else if(at==1)sharePdf(f);else if(at==2)saveCopy(f);else new AlertDialog.Builder(this).setMessage("Удалить PDF из приложения? Внешние копии останутся.").setPositiveButton("Удалить",(ddd,ww)->{if(f.delete()){if(lastPdf!=null&&lastPdf.equals(f)){lastPdf=null;getPreferences(0).edit().remove("lastPdf").apply();}home();}else toast("Не удалось удалить файл");}).setNegativeButton("Отмена",null).show();}).show();}).setNegativeButton("Закрыть",null).show();}
    static final class RecognizedDocument {String id;int uncertain,lines;RecognizedDocument(String name,int u,int l){id=name;uncertain=u;lines=l;}}
    void recognizePages(int index){
        if(session.pages.isEmpty())return;ArrayList<Session.Page> pages=new ArrayList<>();if(index>=0)pages.add(session.pages.get(index).copy());else for(Session.Page page:session.pages)pages.add(page.copy());
        java.util.concurrent.atomic.AtomicBoolean cancelled=new java.util.concurrent.atomic.AtomicBoolean();
        runTask("Подготовка офлайн-распознавания…",()->{
            if(!org.opencv.android.OpenCVLoader.initLocal())throw new IOException("Не удалось запустить обработку изображения");File[] models=OcrModels.prepare(this);StringBuilder text=new StringBuilder();int unsure=0,lineCount=0;
            try(OcrEngine engine=new OcrEngine(models[0],models[1],models[2])){
                for(int i=0;i<pages.size();i++){if(cancelled.get())throw new InterruptedIOException();Session.Page page=pages.get(i);File prepared=new File(getCacheDir(),"ocr-page.png");final int pageNumber=i+1;
                    try{Bitmap source=ScanEngine.load(session.source(page),Math.min(4000,PhotoQuality.workingLimit(Runtime.getRuntime().maxMemory())));Bitmap rendered;try{rendered=ScanEngine.render(source,page.corners,page.rotation,page.mode==ScanEngine.EVEN_LIGHT?ScanEngine.EVEN_LIGHT:0,3600);}finally{source.recycle();}try{try(FileOutputStream out=new FileOutputStream(prepared)){if(!rendered.compress(Bitmap.CompressFormat.PNG,100,out))throw new IOException("Не удалось подготовить страницу");}}finally{rendered.recycle();}
                        OcrEngine.Result recognized=engine.recognize(prepared,(current,total)->ui.post(()->{if(progress!=null&&!cancelled.get())progress.setMessage("Страница "+pageNumber+" / "+pages.size()+" · область "+current+" / "+total);}),cancelled::get);if(!recognized.text.isEmpty()){if(text.length()>0)text.append("\n\n");text.append(recognized.text);lineCount+=recognized.lines;unsure+=recognized.uncertain;}if(text.length()>200000)throw new IOException("Слишком много текста. Распознавай документ по частям.");
                    }finally{prepared.delete();}
                }
            }
            if(cancelled.get())throw new InterruptedIOException();if(text.toString().trim().isEmpty())throw new IOException("Текст не найден или не удалось прочитать его уверенно. Попробуй снять ближе, при хорошем свете, и проверь углы.");File directory=new File(getFilesDir(),"textdocs");if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Не удалось сохранить текст");String id=java.util.UUID.randomUUID()+".txt";try(FileOutputStream out=new FileOutputStream(new File(directory,id))){out.write(text.toString().getBytes(java.nio.charset.StandardCharsets.UTF_8));out.getFD().sync();}return new RecognizedDocument(id,unsure,lineCount);
        },result->openText(result.id,result.uncertain),()->cancelled.set(true));
    }
    void openText(String id,int unsure){try{startActivityForResult(new Intent(this,TextDocumentActivity.class).putExtra("textId",id).putExtra("uncertain",unsure),104);}catch(Exception e){error(e);}}
    void textHistory(){File directory=new File(getFilesDir(),"textdocs");File[] files=directory.listFiles((d,n)->n.matches("[a-f0-9-]+\\.txt"));if(files==null||files.length==0){toast("Распознанных текстов пока нет");return;}Arrays.sort(files,(a,b)->Long.compare(b.lastModified(),a.lastModified()));String[] labels=new String[files.length];for(int i=0;i<files.length;i++){String first="Текст";try(BufferedReader in=new BufferedReader(new InputStreamReader(new FileInputStream(files[i]),java.nio.charset.StandardCharsets.UTF_8))){String line;while((line=in.readLine())!=null){if(!line.trim().isEmpty()){first=line.trim();break;}}}catch(IOException ignored){}labels[i]=first.substring(0,Math.min(50,first.length()))+" · "+new SimpleDateFormat("dd.MM HH:mm",Locale.getDefault()).format(new Date(files[i].lastModified()));}new AlertDialog.Builder(this).setTitle("Текстовые документы").setItems(labels,(d,w)->textOptions(files[w],labels[w])).setNegativeButton("Закрыть",null).show();}
    void textOptions(File file,String label){new AlertDialog.Builder(this).setTitle(label).setItems(new String[]{"Открыть","Удалить текст"},(d,which)->{if(which==0)openText(file.getName(),0);else new AlertDialog.Builder(this).setTitle("Удалить текст?").setMessage("Внутренний TXT будет удалён. Сканы, PDF и копии в папках останутся.").setPositiveButton("Удалить",(dialog,w)->{try{TextDocuments.delete(this,file.getName());home();toast("Текст удалён");}catch(Exception e){error(e);}}).setNegativeButton("Отмена",null).show();}).show();}
    interface Task<T>{T run()throws Exception;}interface Done<T>{void accept(T value);}
    <T>void runTask(String message,Task<T> task,Done<T> done){runTask(message,task,done,null);}
    <T>void runTask(String message,Task<T> task,Done<T> done,Runnable cancel){if(busy)return;busy=true;progress=new ProgressDialog(this);progress.setMessage(message);progress.setIndeterminate(true);progress.setCancelable(false);if(cancel!=null)progress.setButton(DialogInterface.BUTTON_NEGATIVE,"Отмена",(DialogInterface.OnClickListener)null);progress.show();if(cancel!=null)progress.getButton(DialogInterface.BUTTON_NEGATIVE).setOnClickListener(v->{cancel.run();if(progress!=null)progress.setMessage("Остановка распознавания…");});worker.execute(()->{T result=null;Throwable failure=null;try{result=task.run();}catch(Exception|OutOfMemoryError e){failure=e;}T value=result;Throwable error=failure;ui.post(()->{busy=false;if(progress!=null){progress.dismiss();progress=null;}if(isDestroyed()){if(value instanceof Bitmap)((Bitmap)value).recycle();return;}if(error!=null){if(error instanceof OutOfMemoryError)error(new IOException("Не хватает памяти. Закрой другие приложения и выбери меньшее качество PDF."));else if(error instanceof InterruptedIOException)toast("Распознавание отменено");else error(error);}else done.accept(value);});});}
    static void copy(InputStream in,OutputStream out)throws IOException{byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);}
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void error(Throwable e){new AlertDialog.Builder(this).setTitle("Не удалось выполнить действие").setMessage(e.getMessage()==null?e.getClass().getSimpleName():e.getMessage()).setPositiveButton("Понятно",null).show();}
    @Override protected void onDestroy(){if(progress!=null){progress.dismiss();progress=null;}worker.shutdown();super.onDestroy();}
}
