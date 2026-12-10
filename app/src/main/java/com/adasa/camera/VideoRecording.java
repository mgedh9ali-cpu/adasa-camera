package com.adasa.camera;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaRecorder;
import android.net.Uri;
import android.os.Environment;
import android.os.ParcelFileDescriptor;
import android.provider.MediaStore;
import android.util.Size;
import android.view.Surface;
import java.io.IOException;

/** Camera-thread owned recorder. An incomplete recording is never published. */
final class VideoRecording {
    private final ContentResolver resolver;
    private Uri uri;
    private ParcelFileDescriptor file;
    private MediaRecorder recorder;
    private boolean started;
    final Size size;
    VideoRecording(Context c,Size size,int fps,int rotation,boolean audio)throws IOException{
        this.size=size;resolver=c.getContentResolver();
        try{
            ContentValues values=new ContentValues();
            values.put(MediaStore.Video.Media.DISPLAY_NAME,"ADASA_"+System.currentTimeMillis()+"_"+java.util.UUID.randomUUID().toString().substring(0,6)+".mp4");
            values.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");
            values.put(MediaStore.Video.Media.RELATIVE_PATH,Environment.DIRECTORY_DCIM+"/Adasa");
            values.put(MediaStore.Video.Media.IS_PENDING,1);
            uri=resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,values);
            if(uri==null)throw new IOException("video insert");
            file=resolver.openFileDescriptor(uri,"rw");if(file==null)throw new IOException("video file");
            recorder=android.os.Build.VERSION.SDK_INT>=31?new MediaRecorder(c):new MediaRecorder();
            if(audio)recorder.setAudioSource(MediaRecorder.AudioSource.MIC);
            recorder.setVideoSource(MediaRecorder.VideoSource.SURFACE);
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4);
            recorder.setVideoEncoder(MediaRecorder.VideoEncoder.H264);
            recorder.setVideoSize(size.getWidth(),size.getHeight());
            recorder.setVideoFrameRate(fps);
            recorder.setVideoEncodingBitRate(size.getWidth()*size.getHeight()*5);
            if(audio){recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC);recorder.setAudioSamplingRate(44100);recorder.setAudioEncodingBitRate(128000);}
            recorder.setOrientationHint(rotation);recorder.setOutputFile(file.getFileDescriptor());recorder.prepare();
        }catch(Exception e){finish(false);throw new IOException("video prepare",e);}
    }
    Surface surface(){return recorder.getSurface();}
    void onError(Runnable error){recorder.setOnErrorListener((r,w,e)->error.run());}
    void start(){recorder.start();started=true;}
    Uri finish(boolean publish){
        boolean success=false;
        if(recorder!=null){
            try{if(started){recorder.stop();success=publish;}}catch(RuntimeException ignored){}
            try{recorder.release();}catch(RuntimeException ignored){}recorder=null;
        }started=false;
        if(file!=null){try{file.close();}catch(IOException ignored){success=false;}file=null;}
        Uri result=uri;uri=null;if(result==null)return null;
        if(success){try{ContentValues done=new ContentValues();done.put(MediaStore.Video.Media.IS_PENDING,0);if(resolver.update(result,done,null,null)==1)return result;}catch(Exception ignored){}}
        try{resolver.delete(result,null,null);}catch(Exception ignored){}
        return null;
    }
}
