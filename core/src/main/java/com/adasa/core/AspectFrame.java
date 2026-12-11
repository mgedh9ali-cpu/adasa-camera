package com.adasa.core;
/** Landscape width:height ratios. Portrait exports use their reciprocal. */
public final class AspectFrame {
    private AspectFrame(){}
    public static float ratio(int mode){return switch(mode){case 1->1f;case 2->16f/9;case 3->13f/9;default->4f/3;};}
    public static int[] crop(int width,int height,int mode){
        if(width<1||height<1)throw new IllegalArgumentException("dimensions");
        float ratio=ratio(mode);if(height>width)ratio=1/ratio;
        int w=Math.max(1,Math.min(width,Math.round(height*ratio)));
        int h=Math.max(1,Math.min(height,Math.round(width/ratio)));
        return new int[]{(width-w)/2,(height-h)/2,w,h};
    }
}
