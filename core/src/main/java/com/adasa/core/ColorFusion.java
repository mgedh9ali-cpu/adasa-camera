package com.adasa.core;

/** Conservative two-frame JPEG-domain fusion, inspired by burst photography.
 * Coarse global alignment with confidence gates, and per-pixel motion rejection.
 * Not RAW HDR: clipped sensor data cannot be recovered here. */
public final class ColorFusion {
    private ColorFusion(){}
    public record Alignment(int dx,int dy,double error,boolean accepted){}
    public static Alignment align(int[] a,int[] b,int w,int h,int radius){
        if(a==null||b==null||w<16||h<16||w>256||h>256||a.length!=w*h||b.length!=w*h||radius<0||radius>8||w<=2*radius||h<=2*radius)throw new IllegalArgumentException("alignment limits");
        long best=Long.MAX_VALUE,zero=0;int bx=0,by=0,n=0;
        for(int dy=-radius;dy<=radius;dy++)for(int dx=-radius;dx<=radius;dx++){
            long err=0;int count=0;
            for(int y=radius;y<h-radius;y+=2)for(int x=radius;x<w-radius;x+=2){
                err+=Math.abs(FastTone.luma(a[y*w+x])-FastTone.luma(b[(y+dy)*w+x+dx]));count++;
            }
            if(dx==0&&dy==0)zero=err;
            if(err<best||(err==best&&Math.abs(dx)+Math.abs(dy)<Math.abs(bx)+Math.abs(by))){best=err;bx=dx;by=dy;n=count;}
        }
        // Reject badly mismatched scenes, and unreliable nonzero shifts.
        double mean=best/(double)n;
        boolean accepted=mean<=12 && ((bx==0&&by==0)||best*100<=zero*90);
        return new Alignment(bx,by,mean,accepted);
    }
    /** Reject whole 8x8 thumbnail patches with substantial local motion, in addition to the pixel gate. */
    public static boolean[] motionMask(int[] a,int[] b,int w,int h,int dx,int dy){
        if(w<=0||h<=0||a.length!=w*h||b.length!=w*h)throw new IllegalArgumentException("dimensions");
        boolean[] accepted=new boolean[w*h];int patch=8;
        for(int y=0;y<h;y+=patch)for(int x=0;x<w;x+=patch){
            int endY=Math.min(h,y+patch),endX=Math.min(w,x+patch),count=0,bad=0;long error=0;
            for(int j=y;j<endY;j++)for(int i=x;i<endX;i++){
                int xx=i+dx,yy=j+dy;if(xx<0||xx>=w||yy<0||yy>=h)continue;
                int diff=Math.abs(FastTone.luma(a[j*w+i])-FastTone.luma(b[yy*w+xx]));error+=diff;count++;if(diff>24)bad++;
            }
            boolean good=count>=(endX-x)*(endY-y)/2&&count>0&&error<=12L*count&&bad*5<=count;
            if(good)for(int j=y;j<endY;j++)for(int i=x;i<endX;i++)accepted[j*w+i]=true;
        }
        return accepted;
    }
    public static int mergePixel(int reference,int other){
        int r=(reference>>>16)&255,g=(reference>>>8)&255,b=reference&255;
        int rr=(other>>>16)&255,gg=(other>>>8)&255,bb=other&255;
        int delta=Math.max(Math.abs(r-rr),Math.max(Math.abs(g-gg),Math.abs(b-bb)));
        // Avoid blending significantly different pixels, including moving edges.
        if(delta>18||Math.abs(FastTone.luma(reference)-FastTone.luma(other))>12)return reference;
        return (reference&0xff000000)|(((2*r+rr+1)/3)<<16)|(((2*g+gg+1)/3)<<8)|((2*b+bb+1)/3);
    }
}
