package com.adasa.core;

/** Exposure-bracket JPEG fusion. Approximate sRGB linearization; not RAW HDR or Ultra HDR. */
public final class HdrFusion {
    private final int[] normalized=new int[256], rolled=new int[256];
    private static final int[] LINEAR=new int[256], SRGB=new int[4097];
    static{for(int i=0;i<256;i++)LINEAR[i]=(int)Math.round(4096*linear(i/255.0));for(int i=0;i<SRGB.length;i++)SRGB[i]=encode(i/4096.0);}
    public HdrFusion(double ratio){
        if(!Double.isFinite(ratio)||ratio<1.4||ratio>8)throw new IllegalArgumentException("exposure ratio");
        for(int i=0;i<256;i++){
            double linear=linear(i/255.0)*ratio;
            normalized[i]=encode(Math.min(1,linear));
            // Compress highlight headroom into a gentler roll-off without shifting dark tones.
            double knee=.55;
            double mapped=linear<=knee?linear:knee+(1-knee)*(1-Math.exp(-(linear-knee)/Math.max(.5,ratio*.38)));
            rolled[i]=encode(Math.min(1,mapped));
        }
    }
    private static double linear(double x){return x<=.04045?x/12.92:Math.pow((x+.055)/1.055,2.4);}
    private static int encode(double x){return (int)Math.round(255*Math.max(0,Math.min(1,x<=.0031308?12.92*x:1.055*Math.pow(x,1/2.4)-.055)));}
    public int normalized(int p){return (p&0xff000000)|(normalized[p>>>16&255]<<16)|(normalized[p>>>8&255]<<8)|normalized[p&255];}
    public int merge(int base,int shortFrame){
        int y=FastTone.luma(base),candidate=normalized(shortFrame),cy=FastTone.luma(candidate);
        if(y<190||Math.abs(y-cy)>28||FastTone.luma(shortFrame)>248)return base;
        // A clipped base cannot reveal motion; reject grossly dissimilar color as well.
        int dif=Math.max(Math.abs((base>>>16&255)-(candidate>>>16&255)),Math.max(Math.abs((base>>>8&255)-(candidate>>>8&255)),Math.abs((base&255)-(candidate&255))));
        if(dif>50)return base;
        int weight=Math.min(256,Math.max(0,(y-190)*256/65));
        int r=blend(base>>>16&255,rolled[shortFrame>>>16&255],weight);
        int g=blend(base>>>8&255,rolled[shortFrame>>>8&255],weight);
        int b=blend(base&255,rolled[shortFrame&255],weight);
        return (base&0xff000000)|(r<<16)|(g<<8)|b;
    }
    private static int blend(int a,int b,int w){return SRGB[(LINEAR[a]*(256-w)+LINEAR[b]*w+128)>>8];}
}
