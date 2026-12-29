package com.gl.scanner;
import java.util.*;

/** Measures observed target jitter, not lens geometry. Never permits large camera movement. */
public final class FixationCalibration {
    private float[] previous,first;private final ArrayList<Float> movements=new ArrayList<>();private long last;
    public void reset(){previous=null;first=null;movements.clear();last=0;}
    public boolean add(float[] dots,long now){
        if(dots==null){reset();return false;}for(float v:dots)if(!Float.isFinite(v)){reset();return false;}
        if(previous!=null&&now-last>800)reset();
        if(first==null){first=dots.clone();previous=dots.clone();last=now;return false;}
        float motion=0,displacement=0;for(int i=0;i<4;i++){motion=Math.max(motion,(float)Math.hypot(dots[i*2]-previous[i*2],dots[i*2+1]-previous[i*2+1]));displacement=Math.max(displacement,(float)Math.hypot(dots[i*2]-first[i*2],dots[i*2+1]-first[i*2+1]));}
        if(displacement>.07f||motion>.06f){reset();return false;}
        movements.add(motion);previous=dots.clone();last=now;return movements.size()>=12;
    }
    public int count(){return movements.size();}
    public float step(){if(movements.size()<12)throw new IllegalStateException("Недостаточно наблюдений");ArrayList<Float> sorted=new ArrayList<>(movements);Collections.sort(sorted);return Math.max(.02f,Math.min(.045f,.015f+2*sorted.get((int)((sorted.size()-1)*.9))));}
    public float drift(){return Math.max(.035f,Math.min(.075f,step()*1.8f));}
}
