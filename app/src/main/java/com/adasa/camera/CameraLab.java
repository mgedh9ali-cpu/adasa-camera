package com.adasa.camera;

import android.content.Context;
import android.graphics.ImageFormat;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.util.Size;
import java.util.Arrays;

final class CameraLab {
    static String describe(Context context) throws CameraAccessException {
        CameraManager m=context.getSystemService(CameraManager.class);
        StringBuilder s=new StringBuilder("فحص الكاميرا — عدسة\nالدعم المعلن من الجهاز لا يعني استخدام كل ميزة في كل لقطة أو ضمان الجودة.\n");
        s.append(android.os.Build.MANUFACTURER).append(" ").append(android.os.Build.MODEL).append("\nAndroid ").append(android.os.Build.VERSION.RELEASE).append("\n\n");
        for(String id:m.getCameraIdList()){
            CameraCharacteristics c=m.getCameraCharacteristics(id);
            int[] capabilities=c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES);
            StreamConfigurationMap map=c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
            s.append("Camera ").append(id).append(" / ").append(c.get(CameraCharacteristics.LENS_FACING)).append("\n");
            s.append("Hardware level: ").append(level(c.get(CameraCharacteristics.INFO_SUPPORTED_HARDWARE_LEVEL))).append("\n");
            s.append("RAW: ").append(has(capabilities,CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)).append("\n");
            s.append("Burst: ").append(has(capabilities,CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BURST_CAPTURE)).append("\n");
            s.append("Manual sensor: ").append(has(capabilities,CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR)).append("\n");
            s.append("ISO: ").append(c.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE)).append("\nExposure ns: ").append(c.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE)).append("\n");
            s.append("OIS modes: ").append(Arrays.toString(c.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION))).append("\n");
            s.append("EIS modes: ").append(Arrays.toString(c.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES))).append("\n");
            s.append("RAW sizes: ").append(map==null||!has(capabilities,CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)?"unsupported":Arrays.toString(map.getOutputSizes(ImageFormat.RAW_SENSOR))).append("\n");
            s.append("PRIVATE reprocessing: ").append(has(capabilities,CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_PRIVATE_REPROCESSING)).append("\n");
            s.append("YUV reprocessing: ").append(has(capabilities,CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_YUV_REPROCESSING)).append("\n");
            s.append("FPS ranges: ").append(Arrays.toString(c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES))).append("\n");
            if(map!=null&&map.getOutputSizes(ImageFormat.JPEG)!=null)for(Size size:map.getOutputSizes(ImageFormat.JPEG)){
                s.append("JPEG ").append(size).append(" stall ").append(map.getOutputStallDuration(ImageFormat.JPEG,size)/1_000_000).append(" ms\n");
            }
            s.append("JPEG: ").append(map==null?"unknown":Arrays.toString(map.getOutputSizes(ImageFormat.JPEG))).append("\n");
            s.append("YUV: ").append(map==null?"unknown":Arrays.toString(map.getOutputSizes(ImageFormat.YUV_420_888))).append("\n");
            if(android.os.Build.VERSION.SDK_INT>=31){
                try {s.append("Extensions: ").append(m.getCameraExtensionCharacteristics(id).getSupportedExtensions()).append("\n");} catch(Exception e){s.append("Extensions: unavailable\n");}
            }
            s.append("\n");
        }
        return s.toString();
    }
    static boolean has(int[] a,int target){if(a!=null)for(int x:a)if(x==target)return true;return false;}
    static String level(Integer n){if(n==null)return "unknown";return switch(n){case 0->"LIMITED";case 1->"FULL";case 2->"LEGACY";case 3->"LEVEL_3";case 4->"EXTERNAL";default->"unknown "+n;};}
}
