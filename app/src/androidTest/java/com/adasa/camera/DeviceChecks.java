package com.adasa.camera;
import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Bundle;
import java.io.*;
public final class DeviceChecks extends Instrumentation {
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    @Override public void onStart(){
        Bundle report=new Bundle(),test=new Bundle();
        test.putString("id","AdasaDeviceChecks");test.putString("class",getClass().getName());test.putString("test","verifyPhotoStore");test.putInt("numtests",1);test.putInt("current",1);
        sendStatus(1,test);
        try{
            verifyPhotoStore();report.putString("stream","\nPASS MediaStore publication, preserved original, JPEG orientation and GPS removal\n");
            sendStatus(0,test);finish(Activity.RESULT_OK,report);
        }catch(Throwable failure){
            String stack=android.util.Log.getStackTraceString(failure);report.putString("stream","\nFAIL "+stack);
            test.putString("stack",stack);sendStatus(-2,test);finish(Activity.RESULT_CANCELED,report);
        }
    }
    private void verifyPhotoStore() throws Exception{
        Context c=getTargetContext();File sample=File.createTempFile("adasa-test-",".jpg",c.getCacheDir());Uri saved=null,filteredOriginal=null,filteredImproved=null,fallbackEdited=null;
        try{
            Bitmap bitmap=Bitmap.createBitmap(64,48,Bitmap.Config.ARGB_8888);
            try{bitmap.eraseColor(Color.rgb(38,42,46));try(OutputStream out=new FileOutputStream(sample)){if(!bitmap.compress(Bitmap.CompressFormat.JPEG,95,out))throw new IOException("encode");}}
            finally{bitmap.recycle();}
            ExifInterface exif=new ExifInterface(sample.getAbsolutePath());exif.setAttribute(ExifInterface.TAG_ORIENTATION,"6");
            exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE,"12/1,20/1,42/1");exif.setAttribute(ExifInterface.TAG_GPS_LATITUDE_REF,"N");
            exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE,"67/1,53/1,24/1");exif.setAttribute(ExifInterface.TAG_GPS_LONGITUDE_REF,"E");exif.saveAttributes();
            // Exercise the same fail-closed GPS validator used before publishing DNG.
            try(FileInputStream in=new FileInputStream(sample)){
                try{RawCapture.verifyNoLocation(in.getFD());throw new AssertionError("GPS accepted by RAW privacy gate");}
                catch(RawCapture.LocationUnverified expected){}
            }
            byte[] jpeg;
            try(InputStream in=new FileInputStream(sample);ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buffer=new byte[8192];int n;while((n=in.read(buffer))!=-1)out.write(buffer,0,n);jpeg=out.toByteArray();
            }
            PhotoStore.Result result=PhotoStore.save(c,jpeg,null,false,com.adasa.core.ImageProfile.NONE,true,0,uri->{});saved=result.original();
            if(saved==null||result.improved()!=null)throw new AssertionError("original missing or unexpected improvement");
            try(InputStream in=c.getContentResolver().openInputStream(saved)){
                ExifInterface actual=new ExifInterface(in);
                if(actual.getLatLong(new float[2])||actual.getAttribute(ExifInterface.TAG_GPS_LATITUDE)!=null)throw new AssertionError("GPS remains");
                if(actual.getAttributeInt(ExifInterface.TAG_ORIENTATION,0)!=6)throw new AssertionError("orientation lost");
            }
            try(android.os.ParcelFileDescriptor fd=c.getContentResolver().openFileDescriptor(saved,"r")){
                if(fd==null)throw new AssertionError("missing clean file");
                RawCapture.verifyNoLocation(fd.getFileDescriptor());
            }
            try(android.database.Cursor row=c.getContentResolver().query(saved,new String[]{android.provider.MediaStore.Images.Media.IS_PENDING},null,null,null)){
                if(row==null||!row.moveToFirst()||row.getInt(0)!=0)throw new AssertionError("photo not published");
            }
            // Even the legacy keepOriginal=false argument must not remove the camera original.
            PhotoStore.Result filtered=PhotoStore.save(c,jpeg,null,false,com.adasa.core.ImageProfile.WARM,false,0,uri->{});
            filteredOriginal=filtered.original();filteredImproved=filtered.improved();
            if(filteredOriginal==null||filteredImproved==null||filteredOriginal.equals(filteredImproved))throw new AssertionError("separate filter original missing");
            try(InputStream input=c.getContentResolver().openInputStream(filteredOriginal)){
                if(input==null||input.read()<0)throw new AssertionError("original deleted");
                try(InputStream edited=c.getContentResolver().openInputStream(filteredImproved)){if(edited==null)throw new AssertionError("filtered image missing");ExifInterface filteredExif=new ExifInterface(edited);if(filteredExif.getLatLong(new float[2]))throw new AssertionError("filtered GPS remains");}
            }
            PhotoStore.Result fallback=PhotoStore.ensureFilter(c,new PhotoStore.Result(filteredOriginal,null,"test skipped processing"),com.adasa.core.ImageProfile.MONO,100);
            fallbackEdited=fallback.improved();
            if(fallbackEdited==null||fallbackEdited.equals(filteredOriginal))throw new AssertionError("independent filter fallback missing");
            Bitmap actual;
            try(InputStream in=c.getContentResolver().openInputStream(fallbackEdited)){actual=android.graphics.BitmapFactory.decodeStream(in);}
            if(actual==null)throw new AssertionError("fallback decode");
            try{int pixel=actual.getPixel(actual.getWidth()/2,actual.getHeight()/2);if(Math.abs(Color.red(pixel)-Color.blue(pixel))>4)throw new AssertionError("fallback LUT not applied");}finally{actual.recycle();}
        }finally{if(saved!=null)c.getContentResolver().delete(saved,null,null);if(filteredOriginal!=null)c.getContentResolver().delete(filteredOriginal,null,null);if(filteredImproved!=null)c.getContentResolver().delete(filteredImproved,null,null);if(fallbackEdited!=null)c.getContentResolver().delete(fallbackEdited,null,null);sample.delete();}
    }
}
