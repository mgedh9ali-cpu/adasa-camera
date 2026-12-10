package com.adasa.core;
public final class ProcessingBudget {
    private ProcessingBudget(){}
    public static final long MAX_PIXELS=15_000_000L;
    public static boolean allows(long pixels,long headroom,long maxHeap,int bitmaps){
        if(pixels<=0||pixels>MAX_PIXELS||bitmaps<1||bitmaps>2)return false;
        long reserve=Math.max(32L*1024*1024,maxHeap/4);
        return headroom>=reserve&&headroom-reserve>=pixels*(4L*bitmaps+2L);
    }
}
