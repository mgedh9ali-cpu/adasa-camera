package com.adasa.core;

/** Deterministic bounded operations for JPEG development. No invented detail. */
public final class PhotoPipeline {
    private PhotoPipeline(){}
    /** Exposure heuristic only; not a measured blur score or an imposed shutter setting. */
    public static boolean motionRisk(long ns,float zoom){
        return ns>0&&ns>33_333_333L/Math.max(1f,zoom);
    }
    public static boolean sharpeningRisk(int iso,long exposureNs,float zoom){return iso>800||motionRisk(exposureNs,zoom);}
    /** Choice: 0 off, 1 smart, 2 explicit light, 3 explicit normal.
     * DETAIL is itself an explicit request; choose a single bounded pass. */
    public static int sharpeningStrength(int choice,boolean detail,int strength,boolean risky,boolean smartChanged,boolean document){
        if(choice<=0)return 0;
        if(detail&&strength>0)return Math.min(choice==3?2:1,strength<50?1:2);
        if(choice>=2)return choice==3?2:1;
        return !risky&&smartChanged&&!document?1:0;
    }
    /** 3x3 Gaussian unsharp mask, bounded inside local luminance extrema and RGB gamut.
     * Skip shadows, highlights, likely skin and weak/noisy or very high-contrast edges. */
    public static int sharpen(int[] top,int[] center,int[] bottom,int x,int strength){
        int p=center[x],y=FastTone.luma(p);
        if(strength<=0||y<48||y>235)return p;
        int r=p>>>16&255,g=p>>>8&255,b=p&255;
        if(r>g&&g>b&&r-g<85&&g-b<65)return p;
        int a=FastTone.luma(top[x-1]),c=FastTone.luma(top[x]),d=FastTone.luma(top[x+1]);
        int l=FastTone.luma(center[x-1]),rr=FastTone.luma(center[x+1]);
        int e=FastTone.luma(bottom[x-1]),f=FastTone.luma(bottom[x]),h=FastTone.luma(bottom[x+1]);
        int blur=(a+2*c+d+2*l+4*y+2*rr+e+2*f+h+8)/16;
        int delta=y-blur;
        if(Math.abs(delta)<4||Math.abs(delta)>30)return p;
        int min=Math.min(y,Math.min(Math.min(Math.min(a,c),Math.min(d,l)),Math.min(Math.min(rr,e),Math.min(f,h))));
        int max=Math.max(y,Math.max(Math.max(Math.max(a,c),Math.max(d,l)),Math.max(Math.max(rr,e),Math.max(f,h))));
        int cap=strength==1?3:6;
        int add=Math.max(-cap,Math.min(cap,delta*Math.min(2,strength)/3));
        add=Math.max(min-y,Math.min(max-y,add));
        add=Math.max(-Math.min(r,Math.min(g,b)),Math.min(255-Math.max(r,Math.max(g,b)),add));
        return (p&0xff000000)|((r+add)<<16)|((g+add)<<8)|(b+add);
    }
    public static int mix(int original,int filtered,int percent){
        int w=Math.max(0,Math.min(100,percent)),r=0;
        for(int shift=0;shift<=16;shift+=8)r|=((((original>>>shift&255)*(100-w)+(filtered>>>shift&255)*w+50)/100)<<shift);
        return (original&0xff000000)|r;
    }
}
