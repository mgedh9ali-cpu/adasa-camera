package com.adasa.camera;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaRecorder;
import android.media.MediaMetadataRetriever;
import android.os.StatFs;
import com.adasa.core.VideoLimits;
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
    final int fps;
    final long maxBytes;
    final int maxDurationMs;
    private long startedAt;
    String savedSummary="—";
    static long availableBytes(){return new StatFs(Environment.getExternalStorageDirectory().getAbsolutePath()).getAvailableBytes();}
    long elapsedMs(){return started?android.os.SystemClock.elapsedRealtime()-startedAt:0;}
    long bytes(){try{return file==null?0:Math.max(0,file.getStatSize());}catch(RuntimeException e){return 0;}}
    VideoRecording(Context c,Size size,int fps,int rotation,boolean audio,int minutes)throws IOException{
        this.size=size;this.fps=fps;resolver=c.getContentResolver();
        maxBytes=VideoLimits.fileLimit(availableBytes());maxDurationMs=VideoLimits.durationMs(minutes);
        if(maxBytes==0)throw new IOException("insufficient media storage");
        try{
            ContentValues values=new ContentValues();
            values.put(MediaStore.Video.Media.DISPLAY_NAME,"ADASA_"+System.currentTimeMillis()+"_"+java.util.UUID.randomUUID().toString().substring(0,6)+".mp4");
            values.put(MediaStore.Video.Media.MIME_TYPE,"video/mp4");
            values.put(MediaStore.Video.Media.RELATIVE_PATH,Environment.DIRECTORY_DCIM+"/Adasa");
            values.put(MediaStore.Video.Media.IS_PENDING,1);
            uri=resolver.insert(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),values);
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
            recorder.setMaxDuration(maxDurationMs);recorder.setMaxFileSize(maxBytes);
            recorder.setOrientationHint(rotation);recorder.setOutputFile(file.getFileDescriptor());recorder.prepare();
        }catch(Exception e){finish(false);throw new IOException("video prepare",e);}
    }
    Surface surface(){return recorder.getSurface();}
    void onError(Runnable error){recorder.setOnErrorListener((r,w,e)->error.run());}
    void onLimit(Runnable stop){recorder.setOnInfoListener((r,w,e)->{
        if(w==MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED||w==MediaRecorder.MEDIA_RECORDER_INFO_MAX_FILESIZE_REACHED)stop.run();
    });}
    void start(){recorder.start();startedAt=android.os.SystemClock.elapsedRealtime();started=true;}
    private boolean playable(Uri u){
        try(MediaMetadataRetriever metadata=new MediaMetadataRetriever();
            ParcelFileDescriptor fd=resolver.openFileDescriptor(u,"r")){
            if(fd==null)return false;
            metadata.setDataSource(fd.getFileDescriptor());
            long duration=Long.parseLong(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            if(!"yes".equals(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO))||duration<=0)return false;
            String frames=metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT);
            String measured="غير متاح";
            if(frames!=null)try{measured=String.format(java.util.Locale.ROOT,"%.1f",1000.0*Long.parseLong(frames)/duration);}catch(NumberFormatException ignored){}
            savedSummary=metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)+"×"+
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)+" / "+duration+" ms / متوسط FPS "+measured+
                " / "+Math.max(0,fd.getStatSize())+" bytes / "+("yes".equals(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))?"صوت":"صامت");
            return true;
        }catch(Exception e){return false;}
    }
    Uri finish(boolean publish){
        boolean success=false;
        if(recorder!=null){
            try{if(started){recorder.stop();success=publish;}}catch(RuntimeException ignored){}
            try{recorder.release();}catch(RuntimeException ignored){}recorder=null;
        }started=false;
        if(file!=null){try{file.close();}catch(IOException ignored){success=false;}file=null;}
        Uri result=uri;uri=null;if(result==null)return null;
        if(success&&playable(result)){try{ContentValues done=new ContentValues();done.put(MediaStore.Video.Media.IS_PENDING,0);if(resolver.update(result,done,null,null)==1)return result;}catch(Exception ignored){}}
        try{resolver.delete(result,null,null);}catch(Exception ignored){}
        return null;
    }
}
