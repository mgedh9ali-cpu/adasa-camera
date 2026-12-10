package com.adasa.core;

/** Conservative, deterministic JPEG-domain tone curve; no invented texture or faces. */
public final class ToneEngine {
    private ToneEngine() {}
    public static double luma(int p) {
        return (0.2126*((p>>>16)&255)+0.7152*((p>>>8)&255)+0.0722*(p&255))/255.0;
    }
    public static double strength(double mean, double clippedFraction) {
        if (!Double.isFinite(mean) || !Double.isFinite(clippedFraction)) return 0;
        return Math.max(0, Math.min(0.20, (0.52-mean)*0.45)) * (1-Math.max(0,Math.min(1,clippedFraction)));
    }
    public static int improve(int p, double strength) {
        if (!Double.isFinite(strength)) return p;
        double y=luma(p);
        if (y<0.015 || y>0.985 || strength<=0) return p;
        double boost=Math.min(0.20,strength)*4*y*(1-y)*(1-y);
        double scale=(y+boost)/y;
        // Limit boost to keep the brightest channel within gamut, preserving color ratios.
        int max=Math.max((p>>>16)&255,Math.max((p>>>8)&255,p&255));
        scale=Math.min(scale,255.0/Math.max(1,max));
        return (p&0xff000000)|(channel((p>>>16)&255,scale)<<16)|(channel((p>>>8)&255,scale)<<8)|channel(p&255,scale);
    }
    private static int channel(int x,double s) { return Math.min(255,Math.max(0,(int)Math.round(x*s))); }
}
