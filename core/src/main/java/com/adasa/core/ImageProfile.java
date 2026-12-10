package com.adasa.core;

/** Local, bounded color transforms. No synthesized details or external service. */
public enum ImageProfile {
    NONE("بدون فلتر"), NATURAL("طبيعي"), DETAIL("وضوح"), VIVID("ألوان حيوية"),
    WARM("دافئ"), COOL("بارد"), MONO("أبيض وأسود"), DOCUMENT("مستند");
    public final String label;
    ImageProfile(String label){this.label=label;}
    public int transform(int p){
        if(this==NONE)return p;
        int r=p>>>16&255,g=p>>>8&255,b=p&255,y=FastTone.luma(p);
        if(this==MONO)return (p&0xff000000)|(y<<16)|(y<<8)|y;
        if(this==DOCUMENT){int t=clamp(128+(y-128)*5/4);return (p&0xff000000)|(t<<16)|(t<<8)|t;}
        int saturation=this==VIVID?116:this==NATURAL?103:100;
        // Limit color gain on likely skin hues, preserve neutral grays.
        if(r>g&&g>b&&r-g<85&&g-b<65)saturation=Math.min(saturation,105);
        r=y+(r-y)*saturation/100;g=y+(g-y)*saturation/100;b=y+(b-y)*saturation/100;
        int warmth=this==WARM?7:this==COOL?-7:0;
        int mid=y*(255-y)*4;
        r+=warmth*mid/65025;b-=warmth*mid/65025;
        return (p&0xff000000)|(clamp(r)<<16)|(clamp(g)<<8)|clamp(b);
    }
    public void apply(int[] pixels,int count){for(int i=0;i<count;i++)pixels[i]=transform(pixels[i]);}
    static int clamp(int x){return Math.max(0,Math.min(255,x));}
    /** Mild 3-tap luminance sharpening; reject noisy low-contrast differences. */
    public static int detail(int left,int center,int right){
        int y=FastTone.luma(center),d=2*y-FastTone.luma(left)-FastTone.luma(right);
        if(Math.abs(d)<12||Math.abs(d)>110)return center;
        int add=Math.max(-8,Math.min(8,d/8));
        return (center&0xff000000)|(clamp((center>>>16&255)+add)<<16)|(clamp((center>>>8&255)+add)<<8)|clamp((center&255)+add);
    }
}
