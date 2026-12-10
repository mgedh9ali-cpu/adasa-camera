package com.adasa.camera;

import android.content.ContentResolver;
import android.content.ContentValues;
import android.content.Context;
import android.media.MediaRecorder;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.media.MediaFormat;
import android.media.AudioRecordingConfiguration;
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
    final int fps,bitrate;
    private final boolean withAudio;
    private int silencedSamples;
    record EncoderChoice(Size size,int bitrate){}
    static EncoderChoice chooseEncoder(Size[] sizes,int fps,int quality,boolean warm){
        if(sizes==null||fps<=0)return null;
        Size[] ordered=sizes.clone();java.util.Arrays.sort(ordered,java.util.Comparator.comparingLong((Size sz)->(long)sz.getWidth()*sz.getHeight()).reversed());
        MediaCodecInfo[] codecs=new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();
        // Prefer 720p on warm devices; 1080p on a cool device, with actual AVC capability checks.
        int maxW=warm||quality==0?1280:1920,maxH=warm||quality==0?720:1080;
        for(Size size:ordered){
            if(size.getWidth()<640||size.getHeight()<480||size.getWidth()>maxW||size.getHeight()>maxH)continue;
            for(MediaCodecInfo codec:codecs){
                if(!codec.isEncoder())continue;
                try{
                    MediaCodecInfo.CodecCapabilities caps=codec.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC);
                    boolean surface=false;for(int format:caps.colorFormats)if(format==MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)surface=true;
                    MediaCodecInfo.VideoCapabilities video=caps.getVideoCapabilities();
                    if(!surface||video==null||!video.areSizeAndRateSupported(size.getWidth(),size.getHeight(),fps))continue;
                    int target=VideoLimits.encodingBitrate(size.getWidth(),size.getHeight(),fps);
                    if(!video.getBitrateRange().contains(target))continue;
                    return new EncoderChoice(size,target);
                }catch(IllegalArgumentException ignored){}
            }
        }
        return null;
    }
    final long maxBytes;
    final int maxDurationMs;
    private long startedAt;
    volatile String stabilization="غير مدعوم";
    String savedSummary="—";
    static long availableBytes(){return new StatFs(Environment.getExternalStorageDirectory().getAbsolutePath()).getAvailableBytes();}
    long elapsedMs(){return started?android.os.SystemClock.elapsedRealtime()-startedAt:0;}
    long bytes(){try{return file==null?0:Math.max(0,file.getStatSize());}catch(RuntimeException e){return 0;}}
    VideoRecording(Context c,Size size,int fps,int rotation,boolean audio,int minutes,int bitrate)throws IOException{
        this.size=size;this.fps=fps;this.bitrate=bitrate;withAudio=audio;resolver=c.getContentResolver();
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
            recorder.setVideoEncodingBitRate(bitrate);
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
    boolean audioInterrupted(){
        if(!withAudio||!started||recorder==null)return false;
        try{
            AudioRecordingConfiguration config=recorder.getActiveRecordingConfiguration();
            if(config!=null&&config.isClientSilenced())silencedSamples++;else silencedSamples=0;
            return silencedSamples>=2;
        }catch(RuntimeException ignored){return false;}
    }
    private boolean playable(Uri u,boolean verifyFrame){
        try(MediaMetadataRetriever metadata=new MediaMetadataRetriever();
            ParcelFileDescriptor fd=resolver.openFileDescriptor(u,"r")){
            if(fd==null)return false;
            metadata.setDataSource(fd.getFileDescriptor());
            long duration=Long.parseLong(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION));
            if(!"yes".equals(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO))||duration<=0)return false;
            if(verifyFrame){
                android.graphics.Bitmap decoded=metadata.getScaledFrameAtTime(Math.min(duration*500L,1_000_000L),MediaMetadataRetriever.OPTION_CLOSEST_SYNC,160,90);
                if(decoded==null)return false;decoded.recycle();
            }
            String frames=metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT);
            String measured="غير متاح";
            if(frames!=null)try{measured=String.format(java.util.Locale.ROOT,"%.1f",1000.0*Long.parseLong(frames)/duration);}catch(NumberFormatException ignored){}
            savedSummary=metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)+"×"+
                metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)+" / "+duration+" ms / متوسط FPS "+measured+
                " / "+Math.max(0,fd.getStatSize())+" bytes / متوسط "+String.format(java.util.Locale.ROOT,"%.1f Mbps",Math.max(0,fd.getStatSize())*8.0/duration/1000)+" / "+("yes".equals(metadata.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO))?"صوت":"صامت");
            return true;
        }catch(Exception e){return false;}
    }
    Uri finish(boolean publish){
        boolean success=started&&publish,stopFailed=false;
        if(recorder!=null){
            try{if(started)recorder.stop();}catch(RuntimeException ignored){stopFailed=true;}
            try{recorder.release();}catch(RuntimeException ignored){}recorder=null;
        }started=false;
        if(file!=null){try{file.close();}catch(IOException ignored){success=false;}file=null;}
        Uri result=uri;uri=null;if(result==null)return null;
        if(success&&playable(result,stopFailed)){try{ContentValues done=new ContentValues();done.put(MediaStore.Video.Media.IS_PENDING,0);if(resolver.update(result,done,null,null)==1)return result;}catch(Exception ignored){}}
        try{resolver.delete(result,null,null);}catch(Exception ignored){}
        return null;
    }
}
