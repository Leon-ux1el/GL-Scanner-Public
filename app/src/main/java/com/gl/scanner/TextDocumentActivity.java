package com.gl.scanner;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.text.*;
import android.view.*;
import android.widget.*;
import android.util.AtomicFile;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public final class TextDocumentActivity extends Activity {
    private EditText editor,name;private File file;private final Handler handler=new Handler(Looper.getMainLooper());private final ExecutorService worker=Executors.newSingleThreadExecutor();private boolean busy,deleted;
    private final Runnable autosave=()->persist(false);
    @Override public void onCreate(Bundle state){super.onCreate(state);String id=getIntent().getStringExtra("textId");if(id==null||!id.matches("[a-f0-9-]+\\.txt")){finish();return;}file=new File(new File(getFilesDir(),"textdocs"),id);
        String content;try{content=new String(new AtomicFile(file).readFully(),StandardCharsets.UTF_8);}catch(IOException e){Toast.makeText(this,"Не удалось открыть текст",Toast.LENGTH_LONG).show();finish();return;}
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(MainActivity.BG);root.setPadding(dp(16),dp(10),dp(16),dp(8));root.setOnApplyWindowInsetsListener((v,insets)->{int top,bottom;if(Build.VERSION.SDK_INT>=30){android.graphics.Insets b=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());top=b.top;bottom=b.bottom;}else{top=insets.getSystemWindowInsetTop();bottom=insets.getSystemWindowInsetBottom();}v.setPadding(dp(12),top+dp(6),dp(12),bottom+dp(6));return insets;});
        TextView title=new TextView(this);title.setText("Печатный текст");title.setTextSize(20);title.setTextColor(MainActivity.GREEN);root.addView(title);
        TextView help=new TextView(this);int uncertain=getIntent().getIntExtra("uncertain",0);help.setText("Проверь результат: в рукописи возможны ошибки."+(uncertain>0?" Строк с низкой уверенностью: "+uncertain:""));help.setTextColor(MainActivity.MUTED);help.setTextSize(12);help.setPadding(0,dp(6),0,dp(6));root.addView(help);
        name=new EditText(this);name.setText("Текст_"+new SimpleDateFormat("yyyy-MM-dd_HH-mm",Locale.US).format(new Date()));name.setSingleLine(true);name.setTextSize(14);name.setTextColor(Color.WHITE);root.addView(name);
        editor=new EditText(this);editor.setTextColor(Color.WHITE);editor.setTextSize(15);editor.setGravity(Gravity.TOP|Gravity.START);editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE|android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);editor.setFilters(new InputFilter[]{new InputFilter.LengthFilter(200000)});editor.setText(content);editor.setPadding(dp(12),dp(12),dp(12),dp(12));GradientDrawable panel=new GradientDrawable();panel.setColor(MainActivity.PANEL);panel.setCornerRadius(dp(14));editor.setBackground(panel);root.addView(editor,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=new LinearLayout(this);actions.setOrientation(LinearLayout.HORIZONTAL);add(actions,button("Копировать",this::copy));add(actions,button("TXT",this::saveTxt));add(actions,button("Печатный PDF",this::makePdf));root.addView(actions);LinearLayout bottom=new LinearLayout(this);add(bottom,button("Назад к сканам",this::finish));add(bottom,button("Удалить текст",this::deleteText));root.addView(bottom);setContentView(root);root.requestApplyInsets();
        editor.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int start,int count,int after){}public void onTextChanged(CharSequence s,int start,int before,int count){handler.removeCallbacks(autosave);handler.postDelayed(autosave,800);}public void afterTextChanged(Editable e){}});
    }
    private int dp(float value){return Math.round(value*getResources().getDisplayMetrics().density);}
    private Button button(String label,Runnable action){return ScannerUi.button(this,label,()->{if(!busy)action.run();});}
    private void add(LinearLayout row,View view){row.addView(view,new LinearLayout.LayoutParams(0,-2,1));}
    private boolean persist(boolean report){if(deleted||editor==null||file==null)return false;if(!file.isFile()){deleted=true;handler.removeCallbacks(autosave);if(report)Toast.makeText(this,"Текст уже удалён",Toast.LENGTH_LONG).show();return false;}AtomicFile atomic=new AtomicFile(file);FileOutputStream out=null;try{out=atomic.startWrite();out.write(editor.getText().toString().getBytes(StandardCharsets.UTF_8));atomic.finishWrite(out);return true;}catch(IOException e){if(out!=null)atomic.failWrite(out);if(report)error(e);else Toast.makeText(this,"Не удалось сохранить правки текста",Toast.LENGTH_LONG).show();return false;}}
    private void deleteText(){if(busy||file==null)return;new AlertDialog.Builder(this).setTitle("Удалить текст?").setMessage("Текст из приложения будет удалён. Сканы, PDF и внешние копии останутся.").setPositiveButton("Удалить",(d,w)->{try{handler.removeCallbacks(autosave);TextDocuments.delete(this,file.getName());deleted=true;setResult(RESULT_OK);finish();}catch(IOException e){error(e);}}).setNegativeButton("Отмена",null).show();}
    private String filename(){String title=name.getText().toString().trim().replaceAll("[\\p{Cntrl}/\\\\:*?\"<>|.]","_");if(title.isEmpty())title="Распознанный_текст";return title.substring(0,Math.min(80,title.length()));}
    private void copy(){android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);clipboard.setPrimaryClip(ClipData.newPlainText("Распознанный текст",editor.getText().toString()));Toast.makeText(this,"Текст скопирован",Toast.LENGTH_SHORT).show();}
    private void saveTxt(){if(!persist(true))return;try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE,filename()+".txt"),301);}catch(Exception e){error(e);}}
    private void makePdf(){if(!persist(true))return;String text=editor.getText().toString();if(text.trim().isEmpty()){Toast.makeText(this,"Нет текста для PDF",Toast.LENGTH_SHORT).show();return;}File directory=new File(getFilesDir(),"exports");directory.mkdirs();String base=filename();File target=new File(directory,base+".pdf");int n=2;while(target.exists())target=new File(directory,base+"_"+(n++)+".pdf");final File pdf=target;
        busy=true;ProgressDialog progress=new ProgressDialog(this);progress.setMessage("Создание печатного PDF…");progress.setCancelable(false);progress.show();worker.execute(()->{Exception failure=null;int pages=0;try(InputStream font=getAssets().open("fonts/GLSans.ttf")){pages=PrintedPdf.write(text,pdf,font);}catch(Exception e){failure=e;pdf.delete();}final Exception problem=failure;final int count=pages;handler.post(()->{busy=false;progress.dismiss();if(isDestroyed())return;if(problem!=null){error(problem);return;}getSharedPreferences("MainActivity",MODE_PRIVATE).edit().putString("lastPdf",pdf.getName()).apply();setResult(RESULT_OK);new AlertDialog.Builder(this).setTitle("Печатный PDF готов").setMessage(pdf.getName()+" · "+count+" стр.").setPositiveButton("Выбрать папку",(d,w)->savePdfCopy(pdf)).setNeutralButton("Поделиться",(d,w)->share(pdf)).setNegativeButton("Готово",null).show();});});
    }
    private void savePdfCopy(File pdf){getPreferences(0).edit().putString("pendingPdf",pdf.getName()).apply();try{startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("application/pdf").putExtra(Intent.EXTRA_TITLE,pdf.getName()),302);}catch(Exception e){error(e);}}
    private void share(File pdf){try{Uri uri=FilesProvider.pdf(pdf.getName());Intent intent=new Intent(Intent.ACTION_SEND).setType("application/pdf").putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);intent.setClipData(ClipData.newRawUri("PDF",uri));startActivity(Intent.createChooser(intent,"Отправить печатный PDF"));}catch(Exception e){error(e);}}
    @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;Uri uri=data.getData();try{if(request==301){try(OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Файл недоступен");out.write(editor.getText().toString().getBytes(StandardCharsets.UTF_8));}}else if(request==302){String pending=getPreferences(0).getString("pendingPdf","");if(pending.contains("/")||pending.contains(".."))throw new IOException("Недопустимое имя файла");File pdf=new File(new File(getFilesDir(),"exports"),pending);try(InputStream in=new FileInputStream(pdf);OutputStream out=getContentResolver().openOutputStream(uri,"wt")){if(out==null)throw new IOException("Файл недоступен");MainActivity.copy(in,out);}}else return;Toast.makeText(this,"Файл сохранён",Toast.LENGTH_LONG).show();}catch(Exception e){error(e);}}
    private void error(Exception e){new AlertDialog.Builder(this).setTitle("Не удалось выполнить действие").setMessage(e.getMessage()).setPositiveButton("Понятно",null).show();}
    @Override protected void onPause(){handler.removeCallbacks(autosave);persist(false);super.onPause();}
    @Override protected void onDestroy(){handler.removeCallbacks(autosave);worker.shutdown();super.onDestroy();}
    @Override public void onBackPressed(){if(!busy)super.onBackPressed();}
}
