package com.adasa.core;

import java.util.concurrent.ConcurrentHashMap;

/** One 33³ sRGB LUT shared by the software exporter and GPU preview. */
public final class ColorLut {
    public static final int SIZE=33;
    private static final ConcurrentHashMap<ImageProfile,ColorLut> CACHE=new ConcurrentHashMap<>();
    private static final int[] BASE=new int[256],FRACTION=new int[256];
    static{for(int i=0;i<256;i++){int p=i*(SIZE-1);BASE[i]=Math.min(SIZE-2,p/255);FRACTION[i]=p-BASE[i]*255;}}
    private final int[] atlas=new int[SIZE*SIZE*SIZE];
    private ColorLut(ImageProfile profile){
        float[] matrix=profile.previewMatrix();
        for(int b=0;b<SIZE;b++)for(int g=0;g<SIZE;g++)for(int r=0;r<SIZE;r++){
            int p=0xff000000|((r*255+16)/32)<<16|((g*255+16)/32)<<8|(b*255+16)/32;
            atlas[index(r,g,b)]=ImageProfile.applyMatrix(p,matrix);
        }
    }
    public static ColorLut forProfile(ImageProfile p){return CACHE.computeIfAbsent(p,ColorLut::new);}
    private static int index(int r,int g,int b){return g*SIZE*SIZE+b*SIZE+r;}
    public int[] atlasPixels(){return atlas.clone();}
    public int apply(int p,int intensity){
        if(intensity<=0)return p;
        int r=p>>>16&255,g=p>>>8&255,b=p&255;
        int i=index(BASE[r],BASE[g],BASE[b]),fr=FRACTION[r],fg=FRACTION[g],fb=FRACTION[b];
        int u=1,v=SIZE*SIZE,w=SIZE,first,second,hi,mid,lo;
        if(fr>=fg){
            if(fg>=fb){first=u;second=u+v;hi=fr;mid=fg;lo=fb;}
            else if(fr>=fb){first=u;second=u+w;hi=fr;mid=fb;lo=fg;}
            else{first=w;second=w+u;hi=fb;mid=fr;lo=fg;}
        }else{
            if(fr>=fb){first=v;second=v+u;hi=fg;mid=fr;lo=fb;}
            else if(fg>=fb){first=v;second=v+w;hi=fg;mid=fb;lo=fr;}
            else{first=w;second=w+v;hi=fb;mid=fg;lo=fr;}
        }
        int a=atlas[i],c=atlas[i+first],d=atlas[i+second],e=atlas[i+u+v+w],out=p&0xff000000;
        int wa=255-hi,wc=hi-mid,wd=mid-lo,we=lo;
        for(int shift=0;shift<=16;shift+=8){
            int value=((a>>>shift&255)*wa+(c>>>shift&255)*wc+(d>>>shift&255)*wd+(e>>>shift&255)*we+127)/255;
            if(intensity<100)value=(value*intensity+(p>>>shift&255)*(100-intensity)+50)/100;
            out|=value<<shift;
        }
        return out;
    }
}
