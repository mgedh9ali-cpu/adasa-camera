package com.adasa.core;

/** Local, bounded color transforms. No synthesized details or external service. */
public enum ImageProfile {
    NONE("بدون فلتر"), NATURAL("طبيعي"), DETAIL("شحذ خفيف"), VIVID("ألوان حيوية"),
    WARM("دافئ"), COOL("بارد"), MONO("أبيض وأسود"), DOCUMENT("مستند");
    public final String label;
    ImageProfile(String label){this.label=label;}
    public int transform(int p){
        if(this==NONE)return p;
        int r=p>>>16&255,g=p>>>8&255,b=p&255,y=FastTone.luma(p);
        if(this==MONO)return (p&0xff000000)|(y<<16)|(y<<8)|y;
        if(this==DOCUMENT){int t=clamp(128+(y-128)*5/4);return (p&0xff000000)|(t<<16)|(t<<8)|t;}
        int saturation=saturationPercent();
        // Limit color gain on likely skin hues, preserve neutral grays.
        if(r>g&&g>b&&r-g<85&&g-b<65)saturation=Math.min(saturation,105);
        r=y+(r-y)*saturation/100;g=y+(g-y)*saturation/100;b=y+(b-y)*saturation/100;
        int warmth=warmth();
        int mid=y*(255-y)*4;
        r+=warmth*mid/65025;b-=warmth*mid/65025;
        return (p&0xff000000)|(clamp(r)<<16)|(clamp(g)<<8)|clamp(b);
    }
    private int saturationPercent(){return this==VIVID?116:this==NATURAL?103:100;}
    private int warmth(){return this==WARM?7:this==COOL?-7:0;}
    /** GPU-friendly approximation of the same color parameters used at save time.
     * Adaptive warming/skin protection and spatial DETAIL cannot be represented exactly by a matrix.
     * The preview intentionally excludes scene enhancement and JPEG encoding. */
    public float[] previewMatrix(){
        float saturation=saturationPercent()/100f;
        float contrast=this==DOCUMENT?1.25f:1f;
        if(this==MONO||this==DOCUMENT)saturation=0;
        float warm=warmth()*4f/7f;
        float[] matrix=new float[20];
        float[] luma={54/256f,183/256f,19/256f};
        for(int channel=0;channel<3;channel++){
            for(int source=0;source<3;source++)
                matrix[channel*5+source]=contrast*((1-saturation)*luma[source]+(source==channel?saturation:0));
            matrix[channel*5+4]=128*(1-contrast)+(channel==0?warm:channel==2?-warm:0);
        }
        matrix[18]=1;
        return matrix;
    }
    public float[] previewMatrix(int strength){
        float[] matrix=previewMatrix();float w=Math.max(0,Math.min(100,strength))/100f;
        for(int i=0;i<matrix.length;i++)matrix[i]=matrix[i]*w+((i==0||i==6||i==12||i==18)?1-w:0);
        return matrix;
    }
    public void apply(int[] pixels,int count){apply(pixels,count,100);}
    public void apply(int[] pixels,int count,int strength){if(strength<=0)return;for(int i=0;i<count;i++)pixels[i]=strength>=100?transform(pixels[i]):PhotoPipeline.mix(pixels[i],transform(pixels[i]),strength);}
    static int clamp(int x){return Math.max(0,Math.min(255,x));}
    /** Mild 3-tap luminance sharpening; reject noisy low-contrast differences. */
    public static int detail(int left,int center,int right){
        int y=FastTone.luma(center),d=2*y-FastTone.luma(left)-FastTone.luma(right);
        if(Math.abs(d)<12||Math.abs(d)>110)return center;
        int add=Math.max(-8,Math.min(8,d/8));
        return (center&0xff000000)|(clamp((center>>>16&255)+add)<<16)|(clamp((center>>>8&255)+add)<<8)|clamp((center&255)+add);
    }
}
