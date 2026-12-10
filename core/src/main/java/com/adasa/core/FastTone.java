package com.adasa.core;

/** Histogram-driven shadow lift. Fixed-point LUTs give a bounded cost per pixel. */
public final class FastTone {
    private static final int Q=4096;
    private static final int[] GAMUT=new int[256];
    static {GAMUT[0]=Integer.MAX_VALUE;for(int i=1;i<256;i++)GAMUT[i]=255*Q/i;}
    private final int[] gain=new int[256];
    private final boolean active;
    public FastTone(int[] hist){
        if(hist==null||hist.length!=256)throw new IllegalArgumentException("histogram");
        long count=0,sum=0,clipped=0,shadows=0;
        for(int i=0;i<256;i++){if(hist[i]<0)throw new IllegalArgumentException("negative count");count+=hist[i];sum+=(long)i*hist[i];if(i>=250)clipped+=hist[i];if(i<64)shadows+=hist[i];}
        int p10=percentile(hist,count,.10),p50=percentile(hist,count,.50),p90=percentile(hist,count,.90);
        // A near-black, clipped or normally exposed image is not a request for amplification.
        double strength=count==0||p90<16||p50>=120?0:Math.min(.13,ToneEngine.strength(sum/(255.0*count),clipped/(double)count));
        if(count>0)strength*=Math.min(1,shadows/(.30*count))*Math.min(1,Math.max(0,(120-p50)/65.0));
        if(p10<8)strength*=.65;
        active=strength>=.005;
        for(int i=0;i<256;i++){
            double y=i/255.0,noiseGate=Math.min(1,Math.max(0,(i-8)/28.0));
            double highlightGate=Math.min(1,Math.max(0,(224-i)/64.0));
            gain[i]=!active?Q:(int)Math.round(Q*(1+3*strength*(1-y)*(1-y)*noiseGate*highlightGate));
        }
    }
    private static int percentile(int[] histogram,long count,double fraction){
        if(count==0)return 0;long threshold=Math.max(1,(long)Math.ceil(count*fraction)),sum=0;
        for(int i=0;i<256;i++){sum+=histogram[i];if(sum>=threshold)return i;}return 255;
    }
    public boolean active(){return active;}
    public static int luma(int p){return (54*((p>>>16)&255)+183*((p>>>8)&255)+19*(p&255)+128)>>>8;}
    public int apply(int p){
        int r=(p>>>16)&255,g=(p>>>8)&255,b=p&255;
        int scale=Math.min(gain[(54*r+183*g+19*b+128)>>>8],GAMUT[Math.max(r,Math.max(g,b))]);
        return (p&0xff000000)|(((r*scale+2048)>>>12)<<16)|(((g*scale+2048)>>>12)<<8)|((b*scale+2048)>>>12);
    }
    public void apply(int[] pixels,int count){for(int i=0;i<count;i++)pixels[i]=apply(pixels[i]);}
}
