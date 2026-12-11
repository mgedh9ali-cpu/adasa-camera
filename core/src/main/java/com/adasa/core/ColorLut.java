package com.adasa.core;

import java.util.concurrent.ConcurrentHashMap;

/** Original 17³ RGB look table, shared by preview and JPEG export. */
public final class ColorLut {
    public static final int SIZE=17, DEFAULT_STRENGTH=80;
    private static final ConcurrentHashMap<ImageProfile,ColorLut> CACHE=new ConcurrentHashMap<>();
    private static final int[] BASE=new int[256],FRACTION=new int[256];
    static{for(int i=0;i<256;i++){int p=i*(SIZE-1);BASE[i]=Math.min(SIZE-2,p/255);FRACTION[i]=p-BASE[i]*255;}}
    private final boolean identity;
    private final byte[] rgb=new byte[SIZE*SIZE*SIZE*3];
    private ColorLut(ImageProfile profile){
        identity=!profile.selectable()||profile==ImageProfile.NONE;
        for(int b=0;b<SIZE;b++)for(int g=0;g<SIZE;g++)for(int r=0;r<SIZE;r++){
            int p=0xff000000|((r*255+8)/16)<<16|((g*255+8)/16)<<8|(b*255+8)/16;
            int value=look(profile,p), i=index(r,g,b)*3;
            rgb[i]=(byte)(value>>>16);rgb[i+1]=(byte)(value>>>8);rgb[i+2]=(byte)value;
        }
    }
    public static boolean active(ImageProfile profile,int strength){return profile!=null&&profile.selectable()&&profile!=ImageProfile.NONE&&strength>0;}
    /** A different look starts at a useful intensity even if the previous look was turned off. */
    public static int selectionStrength(ImageProfile profile,int current){return active(profile,100)&&current<=0?DEFAULT_STRENGTH:Math.max(0,Math.min(100,current));}
    static int look(ImageProfile profile, int p) {
        if ((p & 0x00ffffff) == 0x00ffffff && profile != ImageProfile.FILM) return p;
        int r = p >>> 16 & 255, g = p >>> 8 & 255, b = p & 255;
        float y = (54 * r + 183 * g + 19 * b) / 256f;
        float rr = r, gg = g, bb = b;
        float skin = r >= g && g >= b && r - g < 90 && g - b < 80 ? 0.45f : 1f;
        switch (profile) {
            case WARM -> { rr += 48 * skin; bb -= 36 * skin; }
            case COOL -> { rr -= 36 * skin; bb += 48 * skin; }
            case VIVID -> {
                rr = y + (r - y) * 1.55f;
                gg = y + (g - y) * 1.55f;
                bb = y + (b - y) * 1.55f;
            }
            case NATURAL -> {
                rr = y + (r - y) * 1.18f;
                gg = y + (g - y) * 1.18f;
                bb = y + (b - y) * 1.18f;
            }
            case NATURAL_PORTRAIT -> {
                // Preserve the existing portrait look, including softer saturation on skin.
                float saturation = 1 + .18f * skin;
                rr = y + (r - y) * saturation;
                gg = y + (g - y) * saturation;
                bb = y + (b - y) * saturation;
            }
            case SOFT -> {
                rr = y + (r - y) * 0.82f + 14;
                gg = y + (g - y) * 0.82f + 10;
                bb = y + (b - y) * 0.82f + 6;
            }
            case CINEMATIC -> {
                float t = (y - 128) * 0.38f;
                rr += t + 18; gg += t + 4; bb += t - 22;
            }
            case FILM -> { rr = film(r); gg = film(g); bb = film(b); }
            case DOCUMENT -> { rr = gg = bb = 128 + (y - 128) * 1.45f; }
            case MONO -> { rr = gg = bb = y; }
            case NONE, DETAIL -> { return p; }
            default -> { return p; }
        }
        return (p & 0xff000000)
            | (ImageProfile.clamp(Math.round(rr)) << 16)
            | (ImageProfile.clamp(Math.round(gg)) << 8)
            | ImageProfile.clamp(Math.round(bb));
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
