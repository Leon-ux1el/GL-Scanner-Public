package com.gl.scanner;

/** Camera geometry kept independent of Android for regression checks. */
public final class CameraPolicy {
    private CameraPolicy() {}
    public static int previewRotation(int sensor, int display, boolean front) {
        return front ? (360 - (sensor + display) % 360) % 360 : (sensor - display + 360) % 360;
    }
    public static int jpegRotation(int sensor, int display, boolean front) {
        return front ? (sensor - display + 360) % 360 : (sensor + display) % 360;
    }
    public static int picture(int[][] sizes) { return picture(sizes,PhotoQuality.STANDARD); }
    public static int picture(int[][] sizes,int quality) {
        int best = -1; double score = Double.POSITIVE_INFINITY;
        for (int i=0; i<sizes.length; i++) {
            int w=sizes[i][0], h=sizes[i][1]; if(w<=0||h<=0)continue;
            double area=(double)w*h;
            double candidate=quality==PhotoQuality.MAXIMUM?-area:Math.abs(Math.log(area/(quality==PhotoQuality.HIGH?12000000.0:8000000.0))) + 4*Math.abs((double)Math.max(w,h)/Math.min(w,h)-4.0/3.0);
            if(quality!=PhotoQuality.MAXIMUM&&area>16000000)candidate+=3;
            if(candidate<score){score=candidate;best=i;}
        }
        return best;
    }
    public static int picture(int[][] sizes,int[][] previews,int quality) {
        int preferred=picture(sizes,quality);
        if(preferred<0||matchesPreview(sizes[preferred],previews))return preferred;
        int[] wanted=sizes[preferred];
        double minimumArea=(double)wanted[0]*wanted[1]*.74;
        int[][] matching=new int[sizes.length][2];
        for(int i=0;i<sizes.length;i++){
            int[] size=sizes[i];
            if((double)size[0]*size[1]>=minimumArea&&matchesPreview(size,previews))matching[i]=size;
        }
        int alternative=picture(matching,quality);
        return alternative<0?preferred:alternative;
    }

    private static boolean matchesPreview(int[] picture,int[][] previews) {
        return bestMatchingPreview(previews,ratio(picture[0],picture[1]))>=0;
    }

    private static double ratio(int width,int height) {
        return (double)Math.max(width,height)/Math.min(width,height);
    }

    private static int bestMatchingPreview(int[][] previews,double pictureRatio) {
        int best=-1;
        double bestScore=Double.POSITIVE_INFINITY;
        for(int i=0;i<previews.length;i++){
            int w=previews[i][0],h=previews[i][1];
            if(w<=0||h<=0||Math.abs(ratio(w,h)/pictureRatio-1)>.01)continue;
            int longSide=Math.max(w,h);
            double score=Math.abs(Math.log(longSide/1920.0))+(longSide>2560?4:0);
            if(score<bestScore){bestScore=score;best=i;}
        }
        return best;
    }

    public static int preview(int[][] sizes, int pictureWidth, int pictureHeight) {
        int best=-1; double score=Double.POSITIVE_INFINITY;
        double ratio=ratio(pictureWidth,pictureHeight);
        int matching=bestMatchingPreview(sizes,ratio);
        if(matching>=0)return matching;
        for(int i=0;i<sizes.length;i++) {
            int w=sizes[i][0],h=sizes[i][1];if(w<=0||h<=0)continue;
            int longSide=Math.max(w,h);
            double candidate=20*Math.abs((double)longSide/Math.min(w,h)-ratio)+Math.abs(Math.log(longSide/1920.0));
            if(longSide>2560)candidate+=4;
            if(candidate<score){score=candidate;best=i;}
        }
        return best;
    }
    public static int[] focusArea(float displayX,float displayY,int rotation){
        float x=displayX,y=displayY;if(rotation==90){x=displayY;y=1-displayX;}else if(rotation==180){x=1-displayX;y=1-displayY;}else if(rotation==270){x=1-displayY;y=displayX;}
        int cx=Math.max(-820,Math.min(820,Math.round(x*2000-1000))),cy=Math.max(-820,Math.min(820,Math.round(y*2000-1000)));return new int[]{cx-180,cy-180,cx+180,cy+180};
    }
    public static int[] fit(int width,int height,double ratio) {
        if(width<=0||height<=0||!Double.isFinite(ratio)||ratio<=0)return new int[]{0,0};
        int w=width,h=(int)Math.round(width/ratio);
        if(h>height){h=height;w=(int)Math.round(height*ratio);}
        return new int[]{Math.max(1,w),Math.max(1,h)};
    }
}
