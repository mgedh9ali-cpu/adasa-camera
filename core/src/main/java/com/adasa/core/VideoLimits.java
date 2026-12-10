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
    public static boolean lowSpace(long available){return available<=RESERVE;}
}
