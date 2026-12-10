package com.adasa.core;

/** Equal-exposure JPEG averaging in approximate linear sRGB; never extrapolates pixels. */
public final class MultiFrameAverage {
    private static final int[] LINEAR=new int[256], SRGB=new int[65536];
    static {
        for(int i=0;i<256;i++){double x=i/255.0;LINEAR[i]=(int)Math.round(65535*(x<=.04045?x/12.92:Math.pow((x+.055)/1.055,2.4)));}
        for(int i=0;i<SRGB.length;i++){double x=i/65535.0;SRGB[i]=(int)Math.round(255*(x<=.0031308?12.92*x:1.055*Math.pow(x,1/2.4)-.055));}
    }
    private MultiFrameAverage(){}
    public static boolean agrees(int a,int b){
        return Math.abs(FastTone.luma(a)-FastTone.luma(b))<=12 &&
            Math.abs((a>>>16&255)-(b>>>16&255))<=18 &&
            Math.abs((a>>>8&255)-(b>>>8&255))<=18 && Math.abs((a&255)-(b&255))<=18;
    }
    /** Each candidate must be aligned; mask and agreement are checked by caller. */
    public static int average(int ref,int[] candidates,int n){
        if(n<0||n>3||n>candidates.length)throw new IllegalArgumentException("frames");
        if(n==0)return ref;
        int out=ref&0xff000000;
        for(int shift=0;shift<=16;shift+=8){
            int sum=LINEAR[ref>>>shift&255];
            for(int j=0;j<n;j++)sum+=LINEAR[candidates[j]>>>shift&255];
            out|=SRGB[(sum+(n+1)/2)/(n+1)]<<shift;
        }
        return out;
    }
    public static double sharpness(int[] p,int w,int h){
        long sum=0;for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++){int i=y*w+x;sum+=Math.abs(4*FastTone.luma(p[i])-FastTone.luma(p[i-1])-FastTone.luma(p[i+1])-FastTone.luma(p[i-w])-FastTone.luma(p[i+w]));}
        return sum/(double)Math.max(1,(w-2)*(h-2));
    }
}
