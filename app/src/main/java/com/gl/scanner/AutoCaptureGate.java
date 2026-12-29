package com.gl.scanner;

/** Requires a recent, centred and steady target before requesting autofocus. */
public final class AutoCaptureGate {
    public static final long HOLD_MS=1200;
    private static final long FRESH_MS=800;
    private float radius=.14f,step=.025f,drift=.045f;
    private int target=-1;private long since,lastObservation;private float lastX,lastY,anchorX,anchorY;private long blockedUntil;
    public void reset(){target=-1;since=0;lastObservation=0;}
    public void cooldown(long now){reset();blockedUntil=now+1400;}
    public void configure(float movement,float anchor){step=Math.max(.015f,Math.min(.045f,movement));drift=Math.max(.03f,Math.min(.075f,anchor));reset();}
    public float driftLimit(){return drift;}
    public int activeTarget(long now){return target>=0&&now>=lastObservation&&now-lastObservation<=FRESH_MS?target:-1;}
    /** Smooth visual progress; only update() may request an actual capture. */
    public float progress(long now){return activeTarget(now)<0?0:Math.max(0,Math.min(1,(now-since)/(float)HOLD_MS));}
    public int update(float[] dots,boolean[] done,long now){
        return update(dots,done,now,-1);
    }
    public int update(float[] dots,boolean[] done,long now,int chosen){
        if(dots==null||now<blockedUntil){reset();return -1;}int nearest=-1;double distance=radius;
        if(chosen>=0&&chosen<4&&!done[chosen]){float x=dots[chosen*2],y=dots[chosen*2+1];if(x>.04&&x<.96&&y>.04&&y<.96)nearest=chosen;}
        else if(chosen<0)for(int i=0;i<4;i++)if(!done[i]){double d=Math.hypot(dots[i*2]-.5,dots[i*2+1]-.5);if(d<distance){distance=d;nearest=i;}}
        if(nearest<0){reset();return -1;}float x=dots[nearest*2],y=dots[nearest*2+1];
        if(nearest!=target||now-lastObservation>FRESH_MS||Math.hypot(x-lastX,y-lastY)>step||Math.hypot(x-anchorX,y-anchorY)>drift){target=nearest;since=now;anchorX=x;anchorY=y;}
        lastX=x;lastY=y;lastObservation=now;
        if(now-since>=HOLD_MS){cooldown(now);return nearest;}return -1;
    }
}
