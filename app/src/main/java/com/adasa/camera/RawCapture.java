package com.adasa.camera;

import android.content.Context;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.DngCreator;
import android.hardware.camera2.TotalCaptureResult;
import android.media.Image;
import android.media.ExifInterface;
import android.net.Uri;
import android.util.Size;
import java.nio.ByteBuffer;

/** A RAW image is copied while its reader is alive, then written off the camera thread. */
final class RawCapture {
    record Frame(long timestamp, Size size, ByteBuffer bytes){}
    static Frame copy(Image image){
        int w=image.getWidth(),h=image.getHeight();
        long length=(long)w*h*2;
        if(length>100_000_000L||w<=0||h<=0)throw new IllegalArgumentException("RAW size");
        Image.Plane plane=image.getPlanes()[0];
        if(image.getFormat()!=android.graphics.ImageFormat.RAW_SENSOR||plane.getPixelStride()!=2)throw new IllegalArgumentException("RAW pixel stride");
        ByteBuffer src=plane.getBuffer(),dst=ByteBuffer.allocateDirect((int)length);
        int start=src.position(),stride=plane.getRowStride();
        if(stride<w*2||(long)start+(long)(h-1)*stride+w*2>src.limit())throw new IllegalArgumentException("RAW layout");
        for(int y=0;y<h;y++){
            int pos=start+y*stride,end=pos+w*2;
            if(end>src.limit())throw new IllegalArgumentException("RAW row");
            ByteBuffer row=src.duplicate();row.position(pos);row.limit(end);dst.put(row);
        }
        dst.flip();return new Frame(image.getTimestamp(),new Size(w,h),dst);
    }
    static Uri save(Context context,CameraCharacteristics c,TotalCaptureResult result,Frame frame,int rotation)throws Exception{
        int orientation=switch(rotation){case 90->ExifInterface.ORIENTATION_ROTATE_90;case 180->ExifInterface.ORIENTATION_ROTATE_180;case 270->ExifInterface.ORIENTATION_ROTATE_270;default->ExifInterface.ORIENTATION_NORMAL;};
        String name="ADASA_"+System.currentTimeMillis()+"_"+java.util.UUID.randomUUID().toString().substring(0,6)+".dng";
        try(DngCreator creator=new DngCreator(c,result)){
            creator.setOrientation(orientation);creator.setDescription("Adasa Camera");
            return PhotoStore.writeMedia(context,name,"image/x-adobe-dng",out->creator.writeByteBuffer(out,frame.size(),frame.bytes(),0));
        }
    }
}
