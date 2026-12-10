package com.adasa.core;

/** Conservative limits for one recording on the primary media volume. */
public final class VideoLimits {
    public static final long RESERVE=256L*1024*1024, MIN_FILE=32L*1024*1024, MAX_FILE=1024L*1024*1024;
    private VideoLimits(){}
    public static long fileLimit(long available){
        if(available<RESERVE+MIN_FILE)return 0;
        return Math.min(MAX_FILE,available-RESERVE);
    }
    public static int durationMs(int minutes){
        return Math.max(1,Math.min(20,minutes))*60_000;
    }
    /** AVC target, bounded by encoder capabilities by the caller. */
    public static int avcBitrate(int w,int h,int fps,int quality){
        if(w<=0||h<=0||fps<=0)throw new IllegalArgumentException("dimensions");
        double bpp=quality<=0?.13:quality>=2?.32:.22;
        return (int)Math.max(1_000_000,Math.min(24_000_000,(long)(w*(double)h*fps*bpp)));
    }
    public static boolean lowSpace(long available){return available<=RESERVE;}
}
