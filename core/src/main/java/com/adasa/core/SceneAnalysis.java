package com.adasa.core;

/** Small-preview analysis; only quantitative luminance and local edge contrast. */
public final class SceneAnalysis {
    private SceneAnalysis(){}
    public record Result(int[] histogram, int[] peaking, double sharpness){}
    /** Pick a clearer frame only where brightness is comparable and edge contrast is substantially higher. */
    public static boolean preferSecond(int[] first,int[] second,int w,int h){
        Result a=analyze(first,w,h,false),b=analyze(second,w,h,false);
        long sa=0,sb=0;for(int i=0;i<32;i++){sa+=(long)i*a.histogram()[i];sb+=(long)i*b.histogram()[i];}
        double difference=Math.abs(sa-sb)*8.0/first.length;
        return difference<12&&b.sharpness()>Math.max(a.sharpness()*1.35,a.sharpness()+4);
    }
    public static Result analyze(int[] pixels,int w,int h,boolean edges){
        if(w<3||h<3||w*h!=pixels.length)throw new IllegalArgumentException("dimensions");
        int[] hist=new int[32],peak=edges?new int[pixels.length]:null;
        long contrast=0;int samples=0;
        int[] luma=new int[pixels.length];
        for(int i=0;i<pixels.length;i++){luma[i]=FastTone.luma(pixels[i]);hist[luma[i]>>>3]++;}
        for(int y=1;y<h-1;y++)for(int x=1;x<w-1;x++){
            int i=y*w+x;
            int edge=Math.abs(luma[i-1]-luma[i+1])+Math.abs(luma[i-w]-luma[i+w]);
            contrast+=Math.min(100,edge);samples++;
            if(edges&&edge>65)peak[i]=0x9aa4efcf;
        }
        return new Result(hist,peak,contrast/(double)Math.max(1,samples));
    }
}
