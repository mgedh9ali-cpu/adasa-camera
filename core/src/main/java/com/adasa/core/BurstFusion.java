package com.adasa.core;

/** Research prototype for small equal-exposure grayscale frames.
 * Only globally translated frames; rejects inconsistent pixels. Not a RAW HDR pipeline.
 */
public final class BurstFusion {
    private BurstFusion() {}
    public record Shift(int x,int y,double error) {}
    public static Shift align(float[] ref,float[] frame,int w,int h,int radius) {
        validate(ref,w,h); validate(frame,w,h);
        if(radius<0 || radius>16 || w<=2*radius || h<=2*radius) throw new IllegalArgumentException("radius");
        Shift best=new Shift(0,0,Double.POSITIVE_INFINITY);
        for(int dy=-radius;dy<=radius;dy++) for(int dx=-radius;dx<=radius;dx++){
            double err=0; int n=0;
            for(int y=radius;y<h-radius;y++) for(int x=radius;x<w-radius;x++){
                err+=Math.abs(ref[y*w+x]-frame[(y+dy)*w+x+dx]); n++;
            }
            err/=n;
            if(err<best.error() || (err==best.error() && Math.abs(dx)+Math.abs(dy)<Math.abs(best.x())+Math.abs(best.y()))) best=new Shift(dx,dy,err);
        }
        return best;
    }
    public static float[] merge(float[] ref,float[][] frames,int w,int h,int radius,float threshold) {
        validate(ref,w,h);
        if(frames==null || frames.length>7 || !Float.isFinite(threshold) || threshold<=0 || threshold>1) throw new IllegalArgumentException("limits");
        float[] out=ref.clone(); int[] count=new int[out.length];
        java.util.Arrays.fill(count,1);
        for(float[] frame:frames){
            Shift s=align(ref,frame,w,h,radius);
            if(s.error()>threshold) continue;
            for(int y=0;y<h;y++) for(int x=0;x<w;x++){
                int xx=x+s.x(), yy=y+s.y(), i=y*w+x;
                if(xx<0||xx>=w||yy<0||yy>=h) continue;
                float v=frame[yy*w+xx];
                if(Math.abs(v-ref[i])<=threshold){out[i]+=v;count[i]++;}
            }
        }
        for(int i=0;i<out.length;i++)out[i]/=count[i];
        return out;
    }
    private static void validate(float[] f,int w,int h){
        if(w<=0||h<=0||w>512||h>512||f==null||f.length!=w*h)throw new IllegalArgumentException("prototype: max 512x512");
        for(float x:f)if(!Float.isFinite(x)||x<0||x>1)throw new IllegalArgumentException("normalized luminance required");
    }
}
