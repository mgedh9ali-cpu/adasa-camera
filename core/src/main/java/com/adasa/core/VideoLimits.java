package com.adasa.core;

/** Conservative limits for one recording on the primary media volume. */
public final class VideoLimits {
    public static final long RESERVE=256L*1024*1024, MIN_FILE=32L*1024*1024, MAX_FILE=1024L*1024*1024;
    private VideoLimits(){}
    public static int encodingBitrate(int width,int height,int fps){
        if(width<=0||height<=0||fps<=0)throw new IllegalArgumentException("dimensions");
        long pixels=(long)width*height;
        if(pixels<=1280L*720)return 8_000_000;
        if(pixels<=1920L*1080)return fps>30?24_000_000:16_000_000;
        return 40_000_000;
    }
    public static long fileLimit(long available){
        if(available<RESERVE+MIN_FILE)return 0;
        return Math.min(MAX_FILE,available-RESERVE);
    }
    public static int durationMs(int minutes){
        return Math.max(1,Math.min(20,minutes))*60_000;
    }
    /** AVC target, bounded by encoder capabilities by the caller. */
    public static int avcBitrate(int w,int h,int fps,int quality){
        return encodingBitrate(w,h,fps);
    }
    public static boolean lowSpace(long available){return available<=RESERVE;}
}
