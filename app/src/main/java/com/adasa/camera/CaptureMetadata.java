package com.adasa.camera;

import android.hardware.camera2.CaptureResult;
import android.media.ExifInterface;
import com.adasa.core.PhotoPipeline;
import java.io.ByteArrayInputStream;
import java.util.Locale;

/** Actual capture result where available, EXIF fallback; never collects location. */
record CaptureMetadata(Long exposureNs,Integer iso,Integer awb,Integer awbMode,String gains,Integer af,Integer ae,Integer noise,Integer edge,Long timestamp){
    static CaptureMetadata from(CaptureResult r){
        return new CaptureMetadata(r.get(CaptureResult.SENSOR_EXPOSURE_TIME),r.get(CaptureResult.SENSOR_SENSITIVITY),
            r.get(CaptureResult.CONTROL_AWB_STATE),r.get(CaptureResult.CONTROL_AWB_MODE),String.valueOf(r.get(CaptureResult.COLOR_CORRECTION_GAINS)),r.get(CaptureResult.CONTROL_AF_STATE),r.get(CaptureResult.CONTROL_AE_STATE),
            r.get(CaptureResult.NOISE_REDUCTION_MODE),r.get(CaptureResult.EDGE_MODE),r.get(CaptureResult.SENSOR_TIMESTAMP));
    }
    private static ExifInterface exif(byte[] jpeg){if(jpeg==null)return null;try{return new ExifInterface(new ByteArrayInputStream(jpeg));}catch(Exception e){return null;}}
    private static long exposure(byte[] jpeg,CaptureMetadata m){
        if(m!=null&&m.exposureNs!=null)return m.exposureNs;
        ExifInterface e=exif(jpeg);return e==null?0:(long)(e.getAttributeDouble(ExifInterface.TAG_EXPOSURE_TIME,0)*1e9);
    }
    static boolean motionRisk(byte[] jpeg,CaptureMetadata m,float zoom){return PhotoPipeline.motionRisk(exposure(jpeg,m),zoom);}
    static int sensitivity(byte[] jpeg,CaptureMetadata m){
        if(m!=null&&m.iso!=null)return m.iso;
        ExifInterface e=exif(jpeg);return e==null?0:e.getAttributeInt(ExifInterface.TAG_ISO_SPEED_RATINGS,0);
    }
    static boolean sharpeningRisk(byte[] jpeg,CaptureMetadata m,float zoom){
        return (m!=null&&m.af!=null&&(m.af==CaptureResult.CONTROL_AF_STATE_PASSIVE_UNFOCUSED||m.af==CaptureResult.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED))||PhotoPipeline.sharpeningRisk(sensitivity(jpeg,m),exposure(jpeg,m),zoom);
    }
    static String edgeSummary(byte[] jpeg){
        android.graphics.BitmapFactory.Options options=new android.graphics.BitmapFactory.Options();options.inSampleSize=16;
        android.graphics.Bitmap bitmap=android.graphics.BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,options);
        if(bitmap==null)return "حدة مصغرة غير متاحة";
        try{
            int w=bitmap.getWidth(),h=bitmap.getHeight();if(w<3||h<3)return "حدة مصغرة غير متاحة";
            int[] p=new int[w*h];bitmap.getPixels(p,0,w,0,0,w,h);
            double edge=com.adasa.core.SceneAnalysis.analyze(p,w,h,false).sharpness();
            return String.format(Locale.ROOT,"مؤشر حواف %.1f%s (ليس إثبات ضبابية)",edge,edge<5?" — حواف قليلة أو لقطة ناعمة":"");
        }finally{bitmap.recycle();}
    }
    static String describe(byte[] jpeg,CaptureMetadata m,String mode,float ev,float zoom,int strength,int sharpen){
        long ns=exposure(jpeg,m);ExifInterface e=m==null||m.iso==null?exif(jpeg):null;
        int iso=m!=null&&m.iso!=null?m.iso:e==null?0:e.getAttributeInt(ExifInterface.TAG_ISO_SPEED_RATINGS,0);
        return mode+" / ISO "+(iso>0?iso:"—")+" / "+(ns>0?String.format(Locale.ROOT,"%.2f ms",ns/1e6):"—")+" / EV "+String.format(Locale.ROOT,"%+.2f",ev)+" / "+zoom+"× / filter "+strength+"% / sharpen "+sharpen+
            (m==null?" / EXIF (نتيجة الحساس غير متاحة)":" / AWB "+m.awbMode+" state "+m.awb+" gains "+m.gains+" / AF "+m.af+" / AE "+m.ae+" / NR "+m.noise+" / EDGE "+m.edge);
    }
}
