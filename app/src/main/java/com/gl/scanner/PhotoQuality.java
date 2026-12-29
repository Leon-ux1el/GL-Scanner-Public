package com.gl.scanner;

public final class PhotoQuality {
    public static final int STANDARD=0,HIGH=1,MAXIMUM=2;
    public static final String PREFS="capture-settings";
    public static final String[] LABELS={"Стандартное","Высокое — мелкий текст","Максимальное — крупный файл"};
    private PhotoQuality(){}
    public static int clamp(int q){return Math.max(0,Math.min(2,q));}
    public static int workingLimit(long heapBytes){return heapBytes<192L*1024*1024?4000:heapBytes<384L*1024*1024?4800:6000;}
    public static int sourceLimit(int q){return Math.min(new int[]{2800,4000,6000}[clamp(q)],workingLimit(Runtime.getRuntime().maxMemory()));}
    public static int guidedLimit(int q){return sourceLimit(q);}
    public static int jpeg(int q){return new int[]{95,98,100}[clamp(q)];}
}
