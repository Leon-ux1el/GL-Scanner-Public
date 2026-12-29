package com.gl.scanner;
import android.content.Context;
import java.io.*;
import java.security.*;
public final class OcrModels {
    private OcrModels(){}
    public static File[] prepare(Context context)throws IOException {
        File directory=new File(context.getFilesDir(),"ocr-models-s003");if(!directory.isDirectory()&&!directory.mkdirs())throw new IOException("Не удалось создать папку моделей");
        String[] names={"text_detector.onnx","ru_handwriting.onnx","ru_keys.txt"};String[] hashes={"d2a7720d45a54257208b1e13e36a8479894cb74155a5efe29462512d42f49da9","7e3412339fdb50e26149cce226cca2b0788377fa58a297cdb9df9d2353344b1b","54d92ec6d2873654d1def513c7a95951402eac2f3b90f5c9c382640bb3f6bbb5"};File[] files=new File[3];
        for(int i=0;i<names.length;i++){files[i]=new File(directory,names[i]);if(valid(files[i],hashes[i]))continue;File part=new File(directory,names[i]+".part");
            try{try(InputStream in=context.getAssets().open("models/"+names[i]);FileOutputStream out=new FileOutputStream(part)){byte[] buffer=new byte[65536];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);out.getFD().sync();}if(!valid(part,hashes[i]))throw new IOException("Повреждена модель OCR. Установи полный APK повторно.");if(!part.renameTo(files[i]))throw new IOException("Не удалось подготовить модель распознавания");}finally{part.delete();}}
        return files;
    }
    private static boolean valid(File file,String expected)throws IOException{if(!file.isFile())return false;try{MessageDigest digest=MessageDigest.getInstance("SHA-256");try(InputStream in=new FileInputStream(file)){byte[] bytes=new byte[65536];int n;while((n=in.read(bytes))!=-1)digest.update(bytes,0,n);}StringBuilder hex=new StringBuilder();for(byte value:digest.digest())hex.append(String.format(java.util.Locale.ROOT,"%02x",value&255));return expected.equals(hex.toString());}catch(NoSuchAlgorithmException e){throw new IOException(e);}}
}
