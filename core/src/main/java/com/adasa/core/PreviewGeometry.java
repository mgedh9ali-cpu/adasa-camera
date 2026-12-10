package com.adasa.core;
public final class PreviewGeometry {
    private PreviewGeometry() {}
    public static float[] scale(int sensor,int display,int bw,int bh,int vw,int vh){
        return scale(sensor,display,bw,bh,vw,vh,false);
    }
    public static float[] scale(int sensor,int display,int bw,int bh,int vw,int vh,boolean fit){
        boolean ss=sensor%180!=0,ds=display%180!=0;
        float nw=ss?bh:bw,nh=ss?bw:bh,tw=ds?vh:vw,th=ds?vw:vh;
        float fill=fit?Math.min(tw/nw,th/nh):Math.max(tw/nw,th/nh);
        return new float[]{nw*fill/vw,nh*fill/vh};
    }
    public static float[] sensorPoint(int sensor,boolean front,float u,float v){
        float a=front?1-u:u;
        switch(Math.floorMod(sensor,360)){
            case 90:return new float[]{v,1-a};
            case 180:return new float[]{1-a,1-v};
            case 270:return new float[]{1-v,a};
            default:return new float[]{a,v};
        }
    }
    public static float[] cropPoint(float x,float y,int cw,int ch,int sw,int sh){
        float c=(float)cw/ch,s=(float)sw/sh;
        if(c>s)x=.5f+(x-.5f)*s/c;else y=.5f+(y-.5f)*c/s;
        return new float[]{x,y};
    }
}
