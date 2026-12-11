package com.adasa.core;

import java.util.concurrent.ConcurrentHashMap;

/** Original 17³ RGB look table, shared by preview and JPEG export. */
public final class ColorLut {
    public static final int SIZE=17;
    private static final ConcurrentHashMap<ImageProfile,ColorLut> CACHE=new ConcurrentHashMap<>();
    private static final int[] BASE=new int[256],FRACTION=new int[256];
    static{for(int i=0;i<256;i++){int p=i*(SIZE-1);BASE[i]=Math.min(SIZE-2,p/255);FRACTION[i]=p-BASE[i]*255;}}
    private final boolean identity;
    private final float[] liveMatrix;
    private final byte[] rgb=new byte[SIZE*SIZE*SIZE*3];
    private ColorLut(ImageProfile profile){
        identity=profile==ImageProfile.NONE||profile==ImageProfile.DETAIL;
        for(int b=0;b<SIZE;b++)for(int g=0;g<SIZE;g++)for(int r=0;r<SIZE;r++){
            int p=0xff000000|((r*255+8)/16)<<16|((g*255+8)/16)<<8|(b*255+8)/16;
            int value=look(profile,p), i=index(r,g,b)*3;
            rgb[i]=(byte)(value>>>16);rgb[i+1]=(byte)(value>>>8);rgb[i+2]=(byte)value;
        }
        liveMatrix=fitLiveMatrix();
    }
    /** Fast affine approximation for the camera surface. Exact nonlinear LUT is retained for export. */
    private float[] fitLiveMatrix(){
        float[] matrix=new float[20];matrix[0]=matrix[6]=matrix[12]=matrix[18]=1;
        if(identity)return matrix;
        // Symmetric 5x5x5 midtone grid. Independent centered RGB terms make the regression diagonal.
        int[] levels={32,80,128,176,224};double[] sums=new double[3];double[][] slopes=new double[3][3];
        double variance=0;
        for(int r:levels)for(int g:levels)for(int b:levels){
            int p=0xff000000|r<<16|g<<8|b, mapped=apply(p,100);
            int[] x={r-128,g-128,b-128};variance+=(double)x[0]*x[0];
            for(int c=0;c<3;c++){int v=mapped>>>(16-c*8)&255;sums[c]+=v;for(int k=0;k<3;k++)slopes[c][k]+=v*x[k];}
        }
        for(int c=0;c<3;c++){
            float offset=(float)(sums[c]/125);
            for(int k=0;k<3;k++){float coefficient=(float)(slopes[c][k]/variance);matrix[c*5+k]=coefficient;offset-=128*coefficient;}
            matrix[c*5+4]=offset;
        }
        return matrix;
    }
    public float[] liveMatrix(int strength){
        float w=Math.max(0,Math.min(100,strength))/100f;float[] result=liveMatrix.clone();
        for(int i=0;i<result.length;i++)result[i]=result[i]*w+((i==0||i==6||i==12||i==18)?1-w:0);
        return result;
    }
    public static boolean active(ImageProfile profile,int strength){return profile!=null&&profile!=ImageProfile.NONE&&profile!=ImageProfile.DETAIL&&strength>0;}
    /** A different look starts at a useful intensity even if the previous look was turned off. */
    public static int selectionStrength(ImageProfile profile,int current){return active(profile,100)&&current<=0?85:Math.max(0,Math.min(100,current));}
    static int look(ImageProfile profile,int p){
        int r=p>>>16&255,g=p>>>8&255,b=p&255;
        float y=(54*r+183*g+19*b)/256f;
        float middle=Math.max(0,Math.min(1,Math.min((y-16)/55,(240-y)/55)));
        float rr=r,gg=g,bb=b;
        switch(profile){
            case ULTRA_HD -> { // Mild local-look contrast; genuine detail is handled separately.
                float contrast=(y-128)*.15f*middle;rr+=contrast;gg+=contrast;bb+=contrast;
            }
            case SMART_HDR -> { // Preview only: actual bracket fusion happens in the JPEG pipeline.
                float lift=24*middle*Math.max(0,1-y/155),roll=13*middle*Math.max(0,(y-155)/100);
                rr+=lift-roll;gg+=lift-roll;bb+=lift-roll;
            }
            case NATURAL_PORTRAIT -> {
                float skin=r>=g&&g>=b&&r-g<85&&g-b<75?1f:.3f;
                float lift=15*middle*skin;
                rr+=lift;gg+=lift;bb+=lift;
            }
            case NIGHT_AI -> { // Protect near-black pixels rather than amplifying sensor noise.
                float lift=22*middle*Math.max(0,1-y/170);rr+=lift;gg+=lift;bb+=lift;
            }
            case CINEMATIC -> {
                float shadows=middle*Math.max(0,1-y/145),high=middle*Math.max(0,(y-110)/145);
                float contrast=(y-128)*.23f*middle;
                rr+=contrast-15*shadows+13*high;gg+=contrast+5*shadows+4*high;bb+=contrast+18*shadows-13*high;
            }
            case SOFT -> {float lift=15*middle*Math.max(0,1-y/160);rr+=lift+(r-y)*.15f*middle;gg+=lift+(g-y)*.15f*middle;bb+=lift+(b-y)*.15f*middle;}
            case WARM,COOL -> {
                float skin=r>g&&g>b&&r-g<85&&g-b<65?.5f:1;
                float k=middle*skin*(profile==ImageProfile.WARM?1:-1);
                rr+=26*k;bb-=22*k;
            }
            case VIVID -> {rr+=.33f*(r-y)*middle;gg+=.33f*(g-y)*middle;bb+=.33f*(b-y)*middle;}
            case NATURAL -> {rr+=.10f*(r-y)*middle;gg+=.10f*(g-y)*middle;bb+=.10f*(b-y)*middle;}
            case FILM -> {rr=film(r);gg=film(g);bb=film(b);}
            case DOCUMENT -> {rr=gg=bb=128+(y-128)*1.25f;}
            case NONE,DETAIL -> {return p;}
            default -> {return profile.transform(p);}
        }
        return (p&0xff000000)|(ImageProfile.clamp(Math.round(rr))<<16)|(ImageProfile.clamp(Math.round(gg))<<8)|ImageProfile.clamp(Math.round(bb));
    }
    private static float film(float c){float t=c/255f;return 12+230*t*t*(3-2*t);}
    public static ColorLut forProfile(ImageProfile p){return CACHE.computeIfAbsent(p,ColorLut::new);}
    private static int index(int r,int g,int b){return g*SIZE*SIZE+b*SIZE+r;}
    public int[] atlasPixels(){int[] atlas=new int[rgb.length/3];for(int i=0;i<atlas.length;i++)atlas[i]=0xff000000|((rgb[i*3]&255)<<16)|((rgb[i*3+1]&255)<<8)|(rgb[i*3+2]&255);return atlas;}
    public int apply(int p,int intensity){
        if(intensity<=0||identity)return p;
        int r=p>>>16&255,g=p>>>8&255,b=p&255;
        int i=index(BASE[r],BASE[g],BASE[b])*3;
        int fr=FRACTION[r],fg=FRACTION[g],fb=FRACTION[b];
        int u=3,v=SIZE*SIZE*3,w=SIZE*3,out=p&0xff000000;
        for(int ch=0;ch<3;ch++){
            int j=i+ch;
            int a=lerp(rgb[j]&255,rgb[j+u]&255,fr), c=lerp(rgb[j+v]&255,rgb[j+v+u]&255,fr);
            int d=lerp(rgb[j+w]&255,rgb[j+w+u]&255,fr), e=lerp(rgb[j+w+v]&255,rgb[j+w+v+u]&255,fr);
            int value=lerp(lerp(a,c,fg),lerp(d,e,fg),fb);
            out|=value<<(16-8*ch);
        }
        return PhotoPipeline.mix(p,out,intensity);
    }
    private static int lerp(int a,int b,int f){return (a*(255-f)+b*f+127)/255;}
}
