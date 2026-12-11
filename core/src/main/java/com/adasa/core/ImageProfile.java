package com.adasa.core;

/** Local, bounded color transforms. No synthesized details or external service. */
public enum ImageProfile {
    NONE("بدون فلتر"), NATURAL("طبيعي"), DETAIL("شحذ خفيف"), VIVID("ألوان حيوية"),
    WARM("دافئ قوي"), COOL("بارد قوي"), MONO("أبيض وأسود"), DOCUMENT("مستند"),
    SOFT("ناعم"), FILM("فيلم"),
    ULTRA_HD("Ultra HD 4K"), SMART_HDR("Smart HDR"), NATURAL_PORTRAIT("Natural Portrait"),
    NIGHT_AI("Night AI"), CINEMATIC("Cinematic");
    public final String label;
    ImageProfile(String label){this.label=label;}
    public boolean primary(){return this==ULTRA_HD||this==SMART_HDR||this==NATURAL_PORTRAIT||this==NIGHT_AI||this==CINEMATIC;}
    public boolean requestsHdr(){return this==SMART_HDR;}
    public boolean requestsNight(){return this==NIGHT_AI;}
    public boolean requestsDetail(){return this==ULTRA_HD;}
    public CaptureTiming.Mode captureMode(CaptureTiming.Mode configured){
        return requestsHdr()||requestsNight()||requestsDetail()?CaptureTiming.Mode.QUALITY:configured;
    }
    public String explanation(){
        return switch(this){
            case ULTRA_HD -> "أعلى دقة JPEG متاحة ضمن ميزانية الجهاز، خفض الضجيج وشحذ محافظ؛ دون تكبير اصطناعي.";
            case SMART_HDR -> "تعريضان لحماية الضوء عند الدعم؛ وإلا تحسين إضاءة محافظ بإطار واحد.";
            case NATURAL_PORTRAIT -> "درجات بشرة وإضاءة طبيعية دون تنعيم الملامح أو تغيير الوجه.";
            case NIGHT_AI -> "دمج إطارات وتقليل الضجيج عند الدعم؛ معالجة محلية خوارزمية وليست نموذج ذكاء اصطناعي.";
            case CINEMATIC -> "تدرج ألوان سينمائي وظلال باردة وإضاءة دافئة دون دمج إجباري.";
            default -> "مظهر لوني مستقل؛ شدة اللون لا تغير دقة الحساس.";
        };
    }
    public int transform(int p){return applyMatrix(p,previewMatrix());}
    /** Same affine color transform as the preview, including strength before gamut clipping. */
    public static int applyMatrix(int p,float[] m){
        int r=p>>>16&255,g=p>>>8&255,b=p&255;
        int rr=clamp(Math.round(m[0]*r+m[1]*g+m[2]*b+m[4]));
        int gg=clamp(Math.round(m[5]*r+m[6]*g+m[7]*b+m[9]));
        int bb=clamp(Math.round(m[10]*r+m[11]*g+m[12]*b+m[14]));
        return (p&0xff000000)|(rr<<16)|(gg<<8)|bb;
    }
    private int saturationPercent(){return this==VIVID?116:this==NATURAL?103:100;}
    private int warmth(){return this==WARM?7:this==COOL?-7:0;}
    /** Shared affine color parameters for preview and save.
     * Spatial DETAIL is intentionally excluded from the matrix.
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
    public void apply(int[] pixels,int count,int strength){if(strength<=0)return;float[] matrix=previewMatrix(strength);for(int i=0;i<count;i++)pixels[i]=applyMatrix(pixels[i],matrix);}
    static int clamp(int x){return Math.max(0,Math.min(255,x));}
    /** Mild 3-tap luminance sharpening; reject noisy low-contrast differences. */
    public static int detail(int left,int center,int right){
        int y=FastTone.luma(center),d=2*y-FastTone.luma(left)-FastTone.luma(right);
        if(Math.abs(d)<12||Math.abs(d)>110)return center;
        int add=Math.max(-8,Math.min(8,d/8));
        return (center&0xff000000)|(clamp((center>>>16&255)+add)<<16)|(clamp((center>>>8&255)+add)<<8)|clamp((center&255)+add);
    }
}
