package com.gl.scanner;

import java.util.*;

/** Offline bright-page detector. Returns null when no reliable quadrilateral exists. */
public final class Detector {
    private Detector() {}
    public static float[] detect(int[] gray, int w, int h) {
        double best=0; float[] result=null;
        int[] queue=new int[w*h];
        for(int threshold : new int[]{105,135,165,190,215,235}) {
            boolean[] seen=new boolean[w*h];
            for(int seed=0;seed<gray.length;seed++) {
                if(seen[seed] || gray[seed]<threshold) continue;
                int head=0,tail=0;queue[tail++]=seed;seen[seed]=true;
                ArrayList<P> boundary=new ArrayList<>();
                while(head<tail) {
                    int i=queue[head++],x=i%w,y=i/w;boolean edge=false;
                    for(int k=0;k<4;k++) {
                        int nx=x+(k==0?-1:k==1?1:0),ny=y+(k==2?-1:k==3?1:0);
                        if(nx<0||ny<0||nx>=w||ny>=h){edge=true;continue;}
                        int n=ny*w+nx;
                        if(gray[n]<threshold){edge=true;continue;}
                        if(!seen[n]){seen[n]=true;queue[tail++]=n;}
                    }
                    if(edge)boundary.add(new P(x,y));
                }
                if(tail<w*h*.12 || boundary.size()<4)continue;
                ArrayList<P> hull=hull(boundary);
                while(hull.size()>4) {
                    double least=Double.MAX_VALUE;int at=-1;
                    for(int j=0;j<hull.size();j++) {
                        double v=Math.abs(cross(hull.get((j+hull.size()-1)%hull.size()),hull.get(j),hull.get((j+1)%hull.size())));
                        if(v<least){least=v;at=j;}
                    }
                    hull.remove(at);
                }
                if(hull.size()!=4)continue;
                int first=0;
                for(int j=1;j<4;j++)if(hull.get(j).x+hull.get(j).y<hull.get(first).x+hull.get(first).y)first=j;
                float[] q=new float[8];
                for(int j=0;j<4;j++){P p=hull.get((first+j)%4);q[j*2]=p.x/(float)(w-1);q[j*2+1]=p.y/(float)(h-1);}
                double area=area(q);int nearBorder=0;
                for(int j=0;j<4;j++)if(q[j*2]<.015||q[j*2]>.985||q[j*2+1]<.015||q[j*2+1]>.985)nearBorder++;
                double coverage=tail/(area*w*h);
                if(!valid(q)||area<.14||area>.94||coverage<.65||coverage>1.3||nearBorder>1)continue;
                double score=area*Math.min(1,coverage);
                if(score>best){best=score;result=q;}
            }
        }
        return result;
    }
    public static float[] full(){return new float[]{0,0,1,0,1,1,0,1};}
    public static double area(float[] q){double a=0;for(int i=0;i<4;i++){int j=(i+1)%4;a+=q[2*i]*q[2*j+1]-q[2*j]*q[2*i+1];}return Math.abs(a)*.5;}
    public static boolean valid(float[] q){
        if(q==null||q.length!=8||area(q)<.015)return false;
        double sign=0;
        for(int i=0;i<4;i++){
            int j=(i+1)%4,k=(i+2)%4;
            if(!Float.isFinite(q[2*i])||!Float.isFinite(q[2*i+1])||q[2*i]<0||q[2*i]>1||q[2*i+1]<0||q[2*i+1]>1)return false;
            double c=(q[2*j]-q[2*i])*(q[2*k+1]-q[2*j+1])-(q[2*j+1]-q[2*i+1])*(q[2*k]-q[2*j]);
            if(Math.abs(c)<.001)return false;
            if(i==0)sign=c;else if(c*sign<=0)return false;
        }
        return sign>0;
    }
    private static class P {int x,y;P(int x,int y){this.x=x;this.y=y;}}
    private static long cross(P a,P b,P c){return (long)(b.x-a.x)*(c.y-a.y)-(long)(b.y-a.y)*(c.x-a.x);}
    private static ArrayList<P> hull(ArrayList<P> pts){
        pts.sort((a,b)->a.x==b.x?Integer.compare(a.y,b.y):Integer.compare(a.x,b.x));
        ArrayList<P> out=new ArrayList<>();
        for(P p:pts){while(out.size()>1&&cross(out.get(out.size()-2),out.get(out.size()-1),p)<=0)out.remove(out.size()-1);out.add(p);}
        int lower=out.size();
        for(int j=pts.size()-2;j>=0;j--){P p=pts.get(j);while(out.size()>lower&&cross(out.get(out.size()-2),out.get(out.size()-1),p)<=0)out.remove(out.size()-1);out.add(p);}
        out.remove(out.size()-1);return out;
    }
}
