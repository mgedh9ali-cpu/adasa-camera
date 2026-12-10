package com.adasa.core;

import java.util.Arrays;

/** Bounded, synchronized rolling sample window; no fabricated measurements. */
public final class LatencyStats {
    private final long[] values;
    private int size,next;
    public record Summary(int count,long p50,long p95,long max){
        @Override public String toString(){return count==0?"—":count+" samples | p50 "+p50+" ms | p95 "+p95+" ms | max "+max+" ms";}
    }
    public LatencyStats(int limit){if(limit<1||limit>1000)throw new IllegalArgumentException("limit");values=new long[limit];}
    public synchronized void add(long ms){if(ms<0)return;values[next]=ms;next=(next+1)%values.length;size=Math.min(values.length,size+1);}
    public synchronized Summary summary(){
        if(size==0)return new Summary(0,0,0,0);
        long[] sorted=Arrays.copyOf(values,size);Arrays.sort(sorted);
        return new Summary(size,sorted[(int)Math.ceil(size*.50)-1],sorted[(int)Math.ceil(size*.95)-1],sorted[size-1]);
    }
}
