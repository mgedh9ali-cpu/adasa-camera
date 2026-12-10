package com.adasa.camera;

import android.Manifest;
import com.adasa.core.CaptureTiming;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.camera2.*;
import android.hardware.camera2.params.StreamConfigurationMap;
import android.hardware.camera2.params.MeteringRectangle;
import android.media.*;
import android.net.Uri;
import android.os.*;
import android.util.Size;
import android.util.Range;
import android.util.Rational;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

public final class MainActivity extends Activity {
    private static final int BG=0xff111719, GOLD=0xffa4efcf, FG=0xfff2f6f4;
    private TextureView preview;
    private TextView status, shutter, smart, flip, zoom, library, flash, exposureLabel, night, meter, gridButton;
    private LinearLayout light;
    private GridOverlay grid;
    private FocusOverlay focusOverlay;
    private ScaleGestureDetector pinch;
    private int focusToken=0;
    private boolean tapActive=false;
    private volatile float zoomMax=1;
    private Rect cropRegion;
    private ImageView thumbnail;
    private SeekBar exposure;
    private TextView normalMode;
    private View galleryControl;
    private final Runnable refreshTask=()->refreshPreview();
    private HandlerThread cameraThread;
    private Handler cam;
    private final ExecutorService processor=Executors.newSingleThreadExecutor();
    private final AtomicBoolean busy=new AtomicBoolean();
    private final AtomicInteger pendingSaves=new AtomicInteger();
    private final ExecutorService thumbnails=Executors.newSingleThreadExecutor();
    private volatile boolean captureSlot=false;
    private static final int QUEUE_LIMIT=2;
    private volatile boolean nightEnabled=false, burstSupported=false, fastResolution=false;
    private boolean shotNight=false,needsMeterReset=false,shotFast=false;
    private Size jpegSize;
    private long shotSubmitted,shotStartedCallback;
    private volatile long deviceOpenMs,sessionMs,lastMeterMs,lastShutterMs=-1,lastJpegMs;
    private byte[] firstFrame;
    private Integer latestAf, latestAe;
    private long latestMeter, normalAeStart;
    private volatile long openStart;
    private volatile long openMs=0,lastCaptureMs=0,lastSaveMs=0;
    private boolean firstPreview=false;
    private final Map<Boolean,String> cameraIds=new HashMap<>();
    private final Map<String,CameraCharacteristics> cameraInfo=new HashMap<>();
    private CameraDevice device;
    private CameraCaptureSession session;
    private ImageReader reader;
    private Surface surface;
    private CaptureRequest.Builder request;
    private CameraCharacteristics characteristics;
    private Size previewSize;
    private volatile boolean active=false, ready=false, enhance=true, front=false;
    private boolean openingRequested=false;
    private volatile int generation=0;
    private volatile float zoomRatio=1;
    private volatile Uri lastPhoto, lastOriginal;
    private volatile int exposureIndex=0, exposureMin=0, exposureMax=0;
    private volatile float exposureStep=0;
    private volatile int flashMode=CaptureRequest.CONTROL_AE_MODE_ON;
    private volatile boolean autoFlash=false, forcedFlash=false;
    private boolean capturePending=false;
    private long shotStart;
    private int shotPhase=0;
    private boolean sawPrecapture=false;
    private int shotOrientation;
    private volatile boolean shotEnhance;
    private final CameraCaptureSession.CaptureCallback meterCallback=new CameraCaptureSession.CaptureCallback(){
        @Override public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest req,TotalCaptureResult result){
            if(s!=session)return;
            latestAf=result.get(CaptureResult.CONTROL_AF_STATE);latestAe=result.get(CaptureResult.CONTROL_AE_STATE);latestMeter=SystemClock.elapsedRealtime();
            if(capturePending&&!awaitingImage)advanceCapture(result);
        }
    };
    private long shotToken=0;
    private OrientationEventListener orientationListener;
    private volatile int deviceDegrees=0;
    private boolean awaitingImage=false;

    @Override public void onCreate(Bundle b){
        super.onCreate(b);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        if(Build.VERSION.SDK_INT>=30) root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets a=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(a.left,a.top,a.right,a.bottom);return insets;});
        FrameLayout stage=new FrameLayout(this);stage.setBackgroundColor(0xff20282b);
        preview=new TextureView(this);stage.addView(preview,new FrameLayout.LayoutParams(-1,-1));
        grid=new GridOverlay();stage.addView(grid,new FrameLayout.LayoutParams(-1,-1));grid.setVisibility(View.GONE);
        focusOverlay=new FocusOverlay();stage.addView(focusOverlay,new FrameLayout.LayoutParams(-1,-1));
        pinch=new ScaleGestureDetector(this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){
                if(ready&&!busy.get()){
                    float next=Math.max(1,Math.min(zoomMax,zoomRatio*d.getScaleFactor()));
                    zoomRatio=next;zoom.setText(String.format(Locale.ROOT,"%.1f×",next));
                    Handler h=cam;if(h!=null){h.removeCallbacks(refreshTask);h.postDelayed(refreshTask,35);}
                }return true;
            }
        });
        preview.setOnTouchListener(new View.OnTouchListener(){
            private boolean multi;private float x,y;
            public boolean onTouch(View v,android.view.MotionEvent e){
                pinch.onTouchEvent(e);
                if(e.getActionMasked()==MotionEvent.ACTION_DOWN){multi=false;x=e.getX();y=e.getY();}
                if(e.getPointerCount()>1)multi=true;
                if(e.getActionMasked()==MotionEvent.ACTION_UP&&!multi&&Math.abs(e.getX()-x)<dp(15)&&Math.abs(e.getY()-y)<dp(15))tapFocus(e.getX(),e.getY());
                return true;
            }
        });
        LinearLayout top=row();top.setPadding(dp(12),dp(10),dp(12),dp(4));
        TextView title=label("عدسة",23,FG);title.setTypeface(null,1);title.setShadowLayer(dp(3),0,1,0xff000000);top.addView(title,new LinearLayout.LayoutParams(0,dp(45),1));
        flash=button("فلاش: إيقاف",()->changeFlash());top.addView(flash,new LinearLayout.LayoutParams(dp(110),dp(45)));
        TextView options=button("ضبط",()->showOptions());LinearLayout.LayoutParams optionsP=new LinearLayout.LayoutParams(dp(54),dp(45));optionsP.setMarginStart(dp(8));top.addView(options,optionsP);
        stage.addView(top,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        status=label("جارٍ تهيئة الكاميرا",12,FG);status.setBackground(pill(0xb5101719,16,0));status.setGravity(Gravity.CENTER);
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-2,dp(30),Gravity.TOP|Gravity.CENTER_HORIZONTAL);sp.topMargin=dp(65);status.setPadding(dp(12),0,dp(12),0);stage.addView(status,sp);
        LinearLayout overlay=new LinearLayout(this);overlay.setOrientation(LinearLayout.VERTICAL);overlay.setPadding(dp(12),dp(4),dp(12),dp(12));
        overlay.setGravity(Gravity.CENTER);
        light=row();light.setPadding(dp(12),0,dp(12),0);light.setBackground(pill(0xbf101619,18,0));
        exposureLabel=label("EV 0.0",13,FG);light.addView(exposureLabel,new LinearLayout.LayoutParams(dp(85),dp(44)));
        exposure=new SeekBar(this);exposure.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);exposure.setMax(0);light.addView(exposure,new LinearLayout.LayoutParams(0,dp(44),1));
        exposure.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar bar){}
            public void onStopTrackingTouch(SeekBar bar){}
            public void onProgressChanged(SeekBar bar,int progress,boolean fromUser){
                if(fromUser&&ready&&!busy.get()&&cam!=null){
                    exposureIndex=progress+exposureMin;updateExposureLabel();
                    Handler h=cam;if(h!=null){h.removeCallbacks(refreshTask);h.postDelayed(refreshTask,35);}
                }
            }
        });
        overlay.addView(light,new LinearLayout.LayoutParams(-1,dp(44)));light.setVisibility(View.GONE);
        LinearLayout quick=row();quick.setGravity(Gravity.CENTER);
        zoom=button("1×",()->changeZoom());zoom.setTextColor(GOLD);
        meter=button("± EV",()->light.setVisibility(light.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE));
        gridButton=button("شبكة",()->{boolean show=grid.getVisibility()!=View.VISIBLE;grid.setVisibility(show?View.VISIBLE:View.GONE);gridButton.setTextColor(show?GOLD:FG);});
        for(TextView v:new TextView[]{gridButton,zoom,meter}){LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(dp(84),dp(44));q.setMargins(dp(4),dp(8),dp(4),0);quick.addView(v,q);}
        overlay.addView(quick);stage.addView(overlay,new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM));
        root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout modes=row();modes.setPadding(dp(16),dp(8),dp(16),dp(4));
        smart=button("ذكي",()->{enhance=true;nightEnabled=false;updateModes();});
        night=button("ليل",()->{if(burstSupported){nightEnabled=true;enhance=true;flashMode=CaptureRequest.CONTROL_AE_MODE_ON;updateFlashLabel();updateModes();if(cam!=null)cam.post(refreshTask);}});
        TextView normal=button("أصلي",()->{enhance=false;nightEnabled=false;updateModes();});
        normalMode=normal;
        for(TextView v:new TextView[]{normal,smart,night}){LinearLayout.LayoutParams q=new LinearLayout.LayoutParams(0,dp(44),1);q.setMargins(dp(3),0,dp(3),0);modes.addView(v,q);}
        root.addView(modes);
        LinearLayout controls=row();controls.setGravity(Gravity.CENTER);controls.setPadding(dp(22),dp(4),dp(22),dp(12));
        flip=button("تبديل",()->{if(!busy.get()){front=!front;zoomRatio=1;exposureIndex=0;nightEnabled=false;flashMode=CaptureRequest.CONTROL_AE_MODE_ON;zoom.setText("1×");restart();}});
        FrameLayout gallery=new FrameLayout(this);gallery.setBackground(pill(0xff263335,14,0));gallery.setContentDescription("آخر صورة");
        thumbnail=new ImageView(this);thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);thumbnail.setClipToOutline(true);thumbnail.setBackground(pill(0xff263335,14,0));gallery.addView(thumbnail,new FrameLayout.LayoutParams(-1,-1));
        library=label("المعرض",12,FG);library.setGravity(Gravity.CENTER);gallery.addView(library,new FrameLayout.LayoutParams(-1,-1));gallery.setOnClickListener(v->openLast());
        galleryControl=gallery;
        controls.addView(gallery,new LinearLayout.LayoutParams(dp(62),dp(62)));
        Space space1=new Space(this);controls.addView(space1,new LinearLayout.LayoutParams(0,1,1));
        shutter=new ShutterView();shutter.setContentDescription("التقاط صورة");shutter.setOnClickListener(v->takePhoto());
        controls.addView(shutter,new LinearLayout.LayoutParams(dp(80),dp(80)));
        Space space2=new Space(this);controls.addView(space2,new LinearLayout.LayoutParams(0,1,1));
        controls.addView(flip,new LinearLayout.LayoutParams(dp(62),dp(62)));root.addView(controls);
        updateModes();
        setContentView(root);
        android.content.SharedPreferences prefs=getSharedPreferences("photos",MODE_PRIVATE);
        String saved=prefs.getString("last",null), original=prefs.getString("original",null);
        if(saved!=null)lastPhoto=Uri.parse(saved);
        if(original!=null)lastOriginal=Uri.parse(original);
        fastResolution=getSharedPreferences("camera",MODE_PRIVATE).getBoolean("fastResolution",false);
        if(lastPhoto!=null)updateThumbnail(lastPhoto);
        orientationListener=new OrientationEventListener(this){public void onOrientationChanged(int o){if(o!=ORIENTATION_UNKNOWN)deviceDegrees=((o+45)/90*90)%360;}};
        preview.setSurfaceTextureListener(new TextureView.SurfaceTextureListener(){
            public void onSurfaceTextureAvailable(SurfaceTexture t,int w,int h){
                if(!active||cam==null||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
                if(!openingRequested){restart();return;}
                int token=generation;
                cam.post(()->{if(valid(token)&&jpegSize!=null&&surface==null)attachPreview(token,t);});
            }
            public void onSurfaceTextureSizeChanged(SurfaceTexture t,int w,int h){applyTransform();}
            public boolean onSurfaceTextureDestroyed(SurfaceTexture t){stopCamera();return true;}
            public void onSurfaceTextureUpdated(SurfaceTexture t){
                if(!firstPreview&&ready){firstPreview=true;openMs=SystemClock.elapsedRealtime()-openStart;}
            }
        });
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.CAMERA},7);
        updateControls();
    }
    @Override protected void onResume(){super.onResume();if(orientationListener!=null&&orientationListener.canDetectOrientation())orientationListener.enable();active=true;if(cameraThread==null){cameraThread=new HandlerThread("adasa-camera");cameraThread.start();cam=new Handler(cameraThread.getLooper());}restart();}
    @Override protected void onPause(){
        active=false;if(orientationListener!=null)orientationListener.disable();stopCamera();
        super.onPause();
    }
    @Override protected void onDestroy(){thumbnails.shutdown();HandlerThread thread=cameraThread;Handler h=cam;if(thread!=null&&h!=null){h.post(()->{closeResources();processor.shutdown();thread.quitSafely();});}else processor.shutdown();super.onDestroy();}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==7&&g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)restart();else message("يلزم إذن الكاميرا للتصوير");}
    private void restart(){
        if(!active||cam==null||checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)return;
        int token=++generation;openingRequested=true;ready=false;firstPreview=false;openStart=SystemClock.elapsedRealtime();deviceOpenMs=0;sessionMs=0;openMs=0;updateControls();message("جارٍ فتح الكاميرا");
        SurfaceTexture texture=preview.isAvailable()?preview.getSurfaceTexture():null;
        cam.post(()->{closeResources();if(valid(token))open(token,texture);});
    }
    private boolean valid(int t){return active&&generation==t;}
    private void stopCamera(){openingRequested=false;generation++;ready=false;Handler h=cam;if(h!=null)h.post(this::closeResources);}
    private void closeResources(){
        if(session!=null){session.close();session=null;}if(device!=null){device.close();device=null;}if(reader!=null){reader.close();reader=null;}if(surface!=null){surface.release();surface=null;}
        request=null;jpegSize=null;focusToken++;tapActive=false;latestAf=null;latestAe=null;latestMeter=0;if(capturePending&&firstFrame!=null)completeFrames(firstFrame,null);else if(capturePending){capturePending=false;awaitingImage=false;releaseCapture();}firstFrame=null;
    }
    private void open(int token,SurfaceTexture texture){
        try{
            CameraManager manager=getSystemService(CameraManager.class);
            String chosen=cameraIds.get(front);CameraCharacteristics c=chosen==null?null:cameraInfo.get(chosen);
            if(c==null){
                // First compatible logical/main camera; cache metadata for fast resume and switching.
                for(String id:manager.getCameraIdList()){
                    CameraCharacteristics item=cameraInfo.get(id);
                    if(item==null){item=manager.getCameraCharacteristics(id);cameraInfo.put(id,item);}
                    Integer facing=item.get(CameraCharacteristics.LENS_FACING);
                    StreamConfigurationMap sm=item.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                    if(facing!=null&&facing==(front?CameraCharacteristics.LENS_FACING_FRONT:CameraCharacteristics.LENS_FACING_BACK)&&sm!=null&&sm.getOutputSizes(ImageFormat.JPEG)!=null){
                        chosen=id;c=item;break;
                    }
                }
                if(chosen!=null)cameraIds.put(front,chosen);
            }
            if(chosen==null||c==null)throw new IllegalStateException("camera unavailable");
            characteristics=c;
            Float supportedZoom=c.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);zoomMax=supportedZoom==null?1:Math.max(1,Math.min(8,supportedZoom));zoomRatio=Math.min(zoomRatio,zoomMax);
            burstSupported=CameraLab.has(c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES),CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BURST_CAPTURE);
            if(!burstSupported)nightEnabled=false;
            Range<Integer> range=c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
            Rational step=c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
            exposureMin=range==null?0:range.getLower();exposureMax=range==null?0:range.getUpper();
            exposureStep=step==null?0:step.floatValue();exposureIndex=Math.max(exposureMin,Math.min(exposureMax,exposureIndex));
            int[] aeModes=c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES);
            boolean hasFlash=Boolean.TRUE.equals(c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE));
            autoFlash=hasFlash&&CameraLab.has(aeModes,CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH);
            forcedFlash=hasFlash&&CameraLab.has(aeModes,CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH);
            if((flashMode==CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH&&!autoFlash)||(flashMode==CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH&&!forcedFlash))flashMode=CaptureRequest.CONTROL_AE_MODE_ON;
            runOnUiThread(()->{if(valid(token)){exposure.setMax(Math.max(0,exposureMax-exposureMin));exposure.setProgress(exposureIndex-exposureMin);updateExposureLabel();updateFlashLabel();updateModes();updateControls();}});
            StreamConfigurationMap map=c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);if(map==null)throw new IllegalStateException("formats");
            jpegSize=chooseJpeg(map.getOutputSizes(ImageFormat.JPEG),fastResolution?8_000_000:13_000_000);previewSize=choosePreview(map.getOutputSizes(SurfaceTexture.class),jpegSize);
            manager.openCamera(chosen,new CameraDevice.StateCallback(){
                @Override public void onOpened(CameraDevice d){if(!valid(token)||jpegSize==null){d.close();return;}device=d;deviceOpenMs=SystemClock.elapsedRealtime()-openStart;if(surface!=null)configure(token);}
                @Override public void onDisconnected(CameraDevice d){d.close();if(valid(token))fail("انقطع اتصال الكاميرا");}
                @Override public void onError(CameraDevice d,int e){d.close();if(valid(token))fail("تعذر فتح الكاميرا ("+e+")");}
            },cam);
            // Driver opening overlaps allocation and UI layout; no camera is kept open off-screen.
            reader=ImageReader.newInstance(jpegSize.getWidth(),jpegSize.getHeight(),ImageFormat.JPEG,3);
            reader.setOnImageAvailableListener(r->receive(r,token),cam);
            if(texture!=null)attachPreview(token,texture);
        }catch(Exception e){if(valid(token))fail("تعذر تشغيل الكاميرا");}
    }
    private void attachPreview(int token,SurfaceTexture texture){
        if(!valid(token)||surface!=null||jpegSize==null)return;
        try{
            texture.setDefaultBufferSize(previewSize.getWidth(),previewSize.getHeight());
            surface=new Surface(texture);
            runOnUiThread(()->{if(valid(token))applyTransform();});
            if(device!=null)configure(token);
        }catch(Exception e){if(valid(token))fail("تعذر تجهيز سطح المعاينة");}
    }
    @SuppressWarnings("deprecation") private void configure(int token){
        try{
            request=device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);request.addTarget(surface);applyAuto(request);applyQuality(request,false);
            device.createCaptureSession(Arrays.asList(surface,reader.getSurface()),new CameraCaptureSession.StateCallback(){
                public void onConfigured(CameraCaptureSession s){if(!valid(token)||device==null||request==null){s.close();return;}session=s;sessionMs=SystemClock.elapsedRealtime()-openStart;try{s.setRepeatingRequest(request.build(),meterCallback,cam);ready=true;message("جاهز للتصوير");}catch(Exception e){fail("تعذر عرض المعاينة");}}
                public void onConfigureFailed(CameraCaptureSession s){s.close();if(valid(token))fail("تعذر إعداد الكاميرا");}
            },cam);
        }catch(Exception e){fail("تعذر إعداد الكاميرا");}
    }
    private void applyQuality(CaptureRequest.Builder b,boolean still){
        int[] noise=characteristics.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES);
        int[] edge=characteristics.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES);
        boolean highQuality=still&&!shotFast;
        int n=highQuality?CaptureRequest.NOISE_REDUCTION_MODE_HIGH_QUALITY:CaptureRequest.NOISE_REDUCTION_MODE_FAST;
        int e=highQuality?CaptureRequest.EDGE_MODE_HIGH_QUALITY:CaptureRequest.EDGE_MODE_FAST;
        if(CameraLab.has(noise,n))b.set(CaptureRequest.NOISE_REDUCTION_MODE,n);
        else if(CameraLab.has(noise,CaptureRequest.NOISE_REDUCTION_MODE_FAST))b.set(CaptureRequest.NOISE_REDUCTION_MODE,CaptureRequest.NOISE_REDUCTION_MODE_FAST);
        if(CameraLab.has(edge,e))b.set(CaptureRequest.EDGE_MODE,e);
        else if(CameraLab.has(edge,CaptureRequest.EDGE_MODE_FAST))b.set(CaptureRequest.EDGE_MODE,CaptureRequest.EDGE_MODE_FAST);
        if(!still){
            Range<Integer>[] fps=characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
            Range<Integer> best=null;
            if(fps!=null)for(Range<Integer> r:fps)if(r.getUpper()==30&&(best==null||Math.abs(r.getLower()-15)<Math.abs(best.getLower()-15)))best=r;
            if(best!=null)b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,best);
        }
    }
    private void applyAuto(CaptureRequest.Builder b){
        b.set(CaptureRequest.CONTROL_MODE,CaptureRequest.CONTROL_MODE_AUTO);
        int[] af=characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
        if(CameraLab.has(af,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE))b.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
        else if(CameraLab.has(af,CaptureRequest.CONTROL_AF_MODE_AUTO))b.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_AUTO);
        int[] ae=characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES);
        if(CameraLab.has(ae,flashMode))b.set(CaptureRequest.CONTROL_AE_MODE,flashMode);
        if(exposureMax>exposureMin)b.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,exposureIndex);
        int[] ois=characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION);
        if(CameraLab.has(ois,CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON))b.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON);
        android.graphics.Rect a=characteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        if(a!=null&&zoomRatio>1){int w=(int)(a.width()/zoomRatio),h=(int)(a.height()/zoomRatio);cropRegion=new Rect(a.centerX()-w/2,a.centerY()-h/2,a.centerX()+w/2,a.centerY()+h/2);b.set(CaptureRequest.SCALER_CROP_REGION,cropRegion);}
        else if(a!=null){cropRegion=new Rect(a);b.set(CaptureRequest.SCALER_CROP_REGION,a);}
    }
    private void tapFocus(float x,float y){
        if(!ready||busy.get()||cam==null)return;
        Matrix inverse=new Matrix();float[] p={x,y};if(preview.getTransform(null).invert(inverse))inverse.mapPoints(p);
        final float u=Math.max(0,Math.min(1,p[0]/Math.max(1,preview.getWidth()))),v=Math.max(0,Math.min(1,p[1]/Math.max(1,preview.getHeight())));
        focusOverlay.show(x,y);
        cam.post(()->{
            if(!ready||capturePending||session==null||request==null||cropRegion==null)return;
            try{
                Integer afMax=characteristics.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF),aeMax=characteristics.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE);
                Integer sensor=characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION);
                float a=front?1-u:u,b=v,sx=a,sy=b;
                switch(sensor==null?90:sensor){
                    case 90:sx=b;sy=1-a;break;
                    case 180:sx=1-a;sy=1-b;break;
                    case 270:sx=1-b;sy=a;break;
                }
                Rect crop=cropRegion;int box=Math.max(1,Math.min(crop.width(),crop.height())/8);
                int left=Math.max(crop.left,Math.min(crop.right-box,crop.left+(int)(sx*crop.width())-box/2));
                int top=Math.max(crop.top,Math.min(crop.bottom-box,crop.top+(int)(sy*crop.height())-box/2));
                MeteringRectangle[] area={new MeteringRectangle(left,top,box,box,800)};
                boolean hasAf=afMax!=null&&afMax>0&&CameraLab.has(characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES),CaptureRequest.CONTROL_AF_MODE_AUTO);
                if(hasAf){request.set(CaptureRequest.CONTROL_AF_REGIONS,area);request.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_AUTO);request.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_START);}
                if(aeMax!=null&&aeMax>0)request.set(CaptureRequest.CONTROL_AE_REGIONS,area);
                if(!hasAf&&(aeMax==null||aeMax==0)){message("التركيز اليدوي غير مدعوم");return;}
                latestMeter=0;session.capture(request.build(),meterCallback,cam);request.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_IDLE);
                session.setRepeatingRequest(request.build(),meterCallback,cam);
                tapActive=true;int token=++focusToken;cam.postDelayed(()->{
                    if(token!=focusToken||capturePending||session==null||request==null)return;
                    resetTapRegions();resetMetering();
                },1600);
            }catch(Exception e){message("تعذر ضبط التركيز");}
        });
    }
    private void resetTapRegions(){
        tapActive=false;if(request==null)return;
        try{
            Integer a=characteristics.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF),e=characteristics.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE);
            if(a!=null&&a>0)request.set(CaptureRequest.CONTROL_AF_REGIONS,null);
            if(e!=null&&e>0)request.set(CaptureRequest.CONTROL_AE_REGIONS,null);
        }catch(Exception ignored){}
    }
    private void changeZoom(){if(!ready||busy.get()||cam==null)return;cam.post(()->{try{
        if(!ready||session==null)return;float next=zoomRatio<1.5f?Math.min(2f,zoomMax):1f;zoomRatio=next;latestMeter=0;applyAuto(request);session.setRepeatingRequest(request.build(),meterCallback,cam);
        runOnUiThread(()->zoom.setText(String.format(Locale.ROOT,"%.1f×",zoomRatio)));
    }catch(Exception e){message("التقريب غير متاح");}});}
    private void updateExposureLabel(){exposureLabel.setText(String.format(Locale.ROOT,"EV %+.1f",exposureIndex*exposureStep));}
    private void updateFlashLabel(){flash.setText(flashMode==CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH?"فلاش: تلقائي":flashMode==CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH?"فلاش: تشغيل":"فلاش: إيقاف");}
    private void changeFlash(){
        if(!ready||busy.get()||cam==null||nightEnabled)return;
        if(flashMode==CaptureRequest.CONTROL_AE_MODE_ON&&autoFlash)flashMode=CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH;
        else if(flashMode!=CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH&&forcedFlash)flashMode=CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH;
        else flashMode=CaptureRequest.CONTROL_AE_MODE_ON;
        updateFlashLabel();cam.post(this::refreshPreview);
    }
    private void refreshPreview(){
        if(!ready||capturePending||session==null||request==null)return;
        try{latestMeter=0;applyAuto(request);session.setRepeatingRequest(request.build(),meterCallback,cam);}
        catch(Exception e){message("تعذر ضبط الكاميرا");}
    }
    private void takePhoto(){
        if(!ready||cam==null||pendingSaves.get()>=QUEUE_LIMIT||!busy.compareAndSet(false,true))return;
        long pressed=SystemClock.elapsedRealtime();
        pendingSaves.incrementAndGet();captureSlot=true;
        updateControls();message("التقاط…");int token=generation;
        shotEnhance=enhance;boolean requestNight=nightEnabled,requestFast=fastResolution;int degrees=deviceDegrees;
        shutter.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if(!cam.post(()->{
            try{
                if(!valid(token)||session==null||device==null)throw new IllegalStateException();
                long shot=++shotToken;capturePending=true;awaitingImage=false;shotPhase=0;sawPrecapture=false;
                shotStart=pressed;shotSubmitted=0;shotStartedCallback=0;firstFrame=null;needsMeterReset=false;
                shotNight=requestNight&&burstSupported&&flashMode==CaptureRequest.CONTROL_AE_MODE_ON&&getSystemService(PowerManager.class).getCurrentThermalStatus()<PowerManager.THERMAL_STATUS_SEVERE;
                shotFast=requestFast&&!shotNight;
                shotOrientation=jpegOrientation(degrees);
                Integer afMode=request.get(CaptureRequest.CONTROL_AF_MODE);
                boolean fixed=afMode==null||afMode==CaptureRequest.CONTROL_AF_MODE_OFF;
                boolean afReady=fixed||(latestAf!=null&&(latestAf==CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED||latestAf==CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED));
                if(afMode!=null&&afMode==CaptureRequest.CONTROL_AF_MODE_AUTO&&latestAf!=null&&latestAf==CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED)afReady=true;
                boolean aeReady=latestAe!=null&&(latestAe==CaptureResult.CONTROL_AE_STATE_CONVERGED||latestAe==CaptureResult.CONTROL_AE_STATE_LOCKED);
                boolean fresh=SystemClock.elapsedRealtime()-latestMeter<250;
                if(CaptureTiming.fastPath(fresh,afReady,aeReady,flashMode==CaptureRequest.CONTROL_AE_MODE_ON,shotFast&&!tapActive)){submitStill();}
                else {
                Integer af=request.get(CaptureRequest.CONTROL_AF_MODE);
                if(af!=null&&(af==CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE||af==CaptureRequest.CONTROL_AF_MODE_AUTO)){
                    needsMeterReset=true;request.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_START);
                    session.capture(request.build(),meterCallback,cam);
                    request.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_IDLE);
                }else{beginMetering(latestAe);}}
                cam.postDelayed(()->{if(valid(token)&&shot==shotToken&&capturePending&&!awaitingImage)submitStill();},CaptureTiming.meterTimeout(shotFast&&!tapActive,flashMode==CaptureRequest.CONTROL_AE_MODE_ON));
                cam.postDelayed(()->{if(valid(token)&&shot==shotToken&&capturePending){ready=false;if(firstFrame!=null)completeFrames(firstFrame,null);else abortShot("انتهت مهلة التصوير");runOnUiThread(()->restart());}},CaptureTiming.SHOT_TIMEOUT_MS);
            }catch(Exception e){abortShot("تعذر التقاط الصورة");}
        })){releaseCapture();message("الكاميرا غير متاحة");}
    }
    private void advanceCapture(TotalCaptureResult result){
        Integer af=result.get(CaptureResult.CONTROL_AF_STATE),ae=result.get(CaptureResult.CONTROL_AE_STATE);
        long elapsed=SystemClock.elapsedRealtime()-shotStart;
        if(shotPhase==0&&CaptureTiming.focusReady(af!=null,af!=null&&(af==CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED||af==CaptureResult.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED),elapsed)){
            beginMetering(ae);
        }else if(shotPhase==1){
            if(ae!=null&&ae==CaptureResult.CONTROL_AE_STATE_PRECAPTURE)sawPrecapture=true;
            if(CaptureTiming.exposureReady(ae!=null,sawPrecapture,ae!=null&&ae==CaptureResult.CONTROL_AE_STATE_PRECAPTURE,elapsed))submitStill();
        }else if(shotPhase==2&&CaptureTiming.normalExposureReady(ae!=null,aeConverged(ae),SystemClock.elapsedRealtime()-normalAeStart)){
            submitStill();
        }
    }
    private static boolean aeConverged(Integer ae){return ae!=null&&(ae==CaptureResult.CONTROL_AE_STATE_CONVERGED||ae==CaptureResult.CONTROL_AE_STATE_LOCKED);}
    private void beginMetering(Integer ae){
        boolean need=CaptureTiming.needsPrecapture(flashMode!=CaptureRequest.CONTROL_AE_MODE_ON);
        if(!need){
            // Preview keeps measuring AE, so wait briefly in quality mode rather than restarting it.
            if((shotFast&&!tapActive)||CaptureTiming.normalExposureReady(ae!=null,aeConverged(ae),0))submitStill();
            else{shotPhase=2;normalAeStart=SystemClock.elapsedRealtime();}
            return;
        }
        shotPhase=1;needsMeterReset=true;
        try{
            request.set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_START);
            session.capture(request.build(),meterCallback,cam);
            request.set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_IDLE);
        }catch(Exception e){submitStill();}
    }
    private void submitStill(){
        if(!capturePending||awaitingImage)return;
        try{
            int token=generation;long shot=shotToken;
            CaptureRequest.Builder b=device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            b.addTarget(reader.getSurface());if(!shotFast)b.addTarget(surface);
            applyAuto(b);applyQuality(b,true);
            if(tapActive){
                Integer meteringAf=request.get(CaptureRequest.CONTROL_AF_MODE);
                if(meteringAf!=null)b.set(CaptureRequest.CONTROL_AF_MODE,meteringAf);
            }
            if(characteristics.getAvailableCaptureRequestKeys()!=null&&characteristics.getAvailableCaptureRequestKeys().contains(CaptureRequest.CONTROL_ENABLE_ZSL)){
                b.set(CaptureRequest.CONTROL_ENABLE_ZSL,shotFast&&!tapActive&&flashMode==CaptureRequest.CONTROL_AE_MODE_ON);
            }
            MeteringRectangle[] afArea=request.get(CaptureRequest.CONTROL_AF_REGIONS),aeArea=request.get(CaptureRequest.CONTROL_AE_REGIONS);
            if(afArea!=null)b.set(CaptureRequest.CONTROL_AF_REGIONS,afArea);
            if(aeArea!=null)b.set(CaptureRequest.CONTROL_AE_REGIONS,aeArea);
            b.set(CaptureRequest.JPEG_ORIENTATION,shotOrientation);b.set(CaptureRequest.JPEG_QUALITY,(byte)(shotFast?90:94));
            awaitingImage=true;message("التقاط الصورة…");
            CameraCaptureSession.CaptureCallback callback=new CameraCaptureSession.CaptureCallback(){
                @Override public void onCaptureStarted(CameraCaptureSession s,CaptureRequest q,long timestamp,long frameNumber){
                    if(valid(token)&&shot==shotToken&&awaitingImage&&shotStartedCallback==0)shotStartedCallback=SystemClock.elapsedRealtime();
                }
                @Override public void onCaptureFailed(CameraCaptureSession s,CaptureRequest q,CaptureFailure f){
                    if(valid(token)&&shot==shotToken&&awaitingImage){
                        ready=false;if(firstFrame!=null)completeFrames(firstFrame,null);else abortShot("فشل التقاط الصورة");
                        runOnUiThread(()->restart());
                    }
                }
            };
            CaptureRequest built=b.build();
            shotSubmitted=SystemClock.elapsedRealtime();
            if(shotNight){
                if(Boolean.TRUE.equals(characteristics.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE)))b.set(CaptureRequest.CONTROL_AE_LOCK,true);
                if(Boolean.TRUE.equals(characteristics.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE)))b.set(CaptureRequest.CONTROL_AWB_LOCK,true);
                if(CameraLab.has(characteristics.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES),CaptureRequest.NOISE_REDUCTION_MODE_FAST))b.set(CaptureRequest.NOISE_REDUCTION_MODE,CaptureRequest.NOISE_REDUCTION_MODE_FAST);
                built=b.build();session.captureBurst(Arrays.asList(built,built),callback,cam);
                cam.postDelayed(()->{if(valid(token)&&shot==shotToken&&awaitingImage&&firstFrame!=null){ready=false;completeFrames(firstFrame,null);runOnUiThread(()->restart());}},3000);
            }else session.capture(built,callback,cam);
        }catch(Exception e){ready=false;abortShot("تعذر التقاط الصورة");runOnUiThread(()->restart());}
    }
    private void resetMetering(){
        if(session==null||request==null)return;
        try{
            request.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_CANCEL);
            request.set(CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER,CaptureRequest.CONTROL_AE_PRECAPTURE_TRIGGER_IDLE);
            session.capture(request.build(),null,cam);
        }catch(Exception ignored){}
        finally{request.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_IDLE);refreshPreview();}
    }
    private void releaseCapture(){
        if(captureSlot){captureSlot=false;pendingSaves.decrementAndGet();}
        busy.set(false);
    }
    private void abortShot(String s){capturePending=false;awaitingImage=false;firstFrame=null;releaseCapture();resetMetering();message(s);}
    private void receive(ImageReader r,int token){
        byte[] bytes;
        try(Image image=r.acquireNextImage()){
            if(image==null||!valid(token)||!awaitingImage)return;
            java.nio.ByteBuffer b=image.getPlanes()[0].getBuffer();bytes=new byte[b.remaining()];b.get(bytes);
        }catch(Exception|OutOfMemoryError e){if(valid(token)){if(firstFrame!=null){ready=false;completeFrames(firstFrame,null);runOnUiThread(()->restart());}else abortShot("تعذر قراءة الصورة");}return;}
        if(shotNight&&firstFrame==null){firstFrame=bytes;message("التقاط إطار ثانٍ…");return;}
        completeFrames(firstFrame==null?bytes:firstFrame,firstFrame==null?null:bytes);
    }
    private void completeFrames(byte[] bytes,byte[] second){
        long captured=SystemClock.elapsedRealtime();
        awaitingImage=false;capturePending=false;firstFrame=null;boolean tapRegion=tapActive;if(needsMeterReset||tapRegion){resetTapRegions();resetMetering();}
        boolean useEnhancer=shotEnhance;long started=shotStart;
        lastCaptureMs=captured-started;
        lastMeterMs=shotSubmitted>0?shotSubmitted-started:0;
        lastShutterMs=shotStartedCallback>0?shotStartedCallback-started:-1;
        lastJpegMs=shotSubmitted>0?captured-shotSubmitted:0;
        // Transfer reservation to the save worker. Shutter is free as soon as the JPEG is copied.
        captureSlot=false;busy.set(false);message("جارٍ الحفظ في الخلفية");
        try{processor.execute(()->{
            String result;
            try{
                PhotoStore.Result saved=PhotoStore.save(getApplicationContext(),bytes,second,useEnhancer,u->{remember(u,u);});
                Uri finalUri=saved.improved()!=null?saved.improved():saved.original();
                remember(saved.original(),finalUri);
                result=saved.status();
            }catch(Exception|OutOfMemoryError e){result="تعذر حفظ الصورة؛ تحقق من المساحة";}
            finally{lastSaveMs=SystemClock.elapsedRealtime()-captured;pendingSaves.decrementAndGet();}
            String finalResult=result;runOnUiThread(()->{if(!isDestroyed()){if(!busy.get())status.setText(finalResult);updateControls();}});
        });}catch(RejectedExecutionException e){pendingSaves.decrementAndGet();message("تعذر بدء الحفظ");}
    }
    private void remember(Uri original,Uri result){
        lastOriginal=original;lastPhoto=result;getSharedPreferences("photos",MODE_PRIVATE).edit().putString("last",result.toString()).putString("original",original.toString()).apply();
        runOnUiThread(()->{if(!isDestroyed()){updateControls();updateThumbnail(result);}});
    }
    private void updateThumbnail(Uri uri){
        try{thumbnails.execute(()->{
            Bitmap bit=null;try{bit=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,source)->decoder.setTargetSampleSize(Math.max(1,Math.max(info.getSize().getWidth(),info.getSize().getHeight())/160)));}catch(Exception|OutOfMemoryError ignored){}
            Bitmap loaded=bit;
            runOnUiThread(()->{if(!isDestroyed()&&uri.equals(lastPhoto)&&loaded!=null){thumbnail.setImageBitmap(loaded);library.setVisibility(View.GONE);}});
        });}catch(RejectedExecutionException ignored){}
    }
    private int jpegOrientation(int degrees){
        Integer sensor=characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION);
        return (360+(sensor==null?0:sensor)+(front?-degrees:degrees))%360;
    }
    private void applyTransform(){
        if(previewSize==null||preview.getWidth()==0||preview.getHeight()==0)return;
        float w=preview.getWidth(),h=preview.getHeight();
        int rotation=getWindowManager().getDefaultDisplay().getRotation();
        Matrix m=new Matrix();RectF view=new RectF(0,0,w,h);
        Integer sensor=characteristics==null?null:characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION);
        int displayDegrees=rotation==Surface.ROTATION_90?90:rotation==Surface.ROTATION_180?180:rotation==Surface.ROTATION_270?270:0;
        int relative=((sensor==null?90:sensor)-displayDegrees+360)%360;
        boolean swapped=relative==90||relative==270;
        float bw=swapped?previewSize.getHeight():previewSize.getWidth(),bh=swapped?previewSize.getWidth():previewSize.getHeight();
        float scale=Math.max(w/bw,h/bh);m.setScale(bw*scale/w,bh*scale/h,w/2,h/2);
        // Preview transform is subject to real-device verification.
        if(rotation==Surface.ROTATION_180)m.postRotate(180,w/2,h/2);
        preview.setTransform(m);
    }
    private static Size chooseJpeg(Size[] sizes,long pixelLimit){if(sizes==null||sizes.length==0)throw new IllegalStateException();Size best=null;for(Size s:sizes){long pixels=(long)s.getWidth()*s.getHeight();if(pixels<=pixelLimit&&(best==null||pixels>(long)best.getWidth()*best.getHeight()))best=s;}if(best!=null)return best;return Arrays.stream(sizes).min(Comparator.comparingLong(s->(long)s.getWidth()*s.getHeight())).orElseThrow();}
    private static Size choosePreview(Size[] sizes,Size jpeg){if(sizes==null||sizes.length==0)throw new IllegalStateException();double ratio=(double)jpeg.getWidth()/jpeg.getHeight();return Arrays.stream(sizes).min(Comparator.comparingDouble(s->Math.abs((double)s.getWidth()/s.getHeight()-ratio)*100+Math.abs((long)s.getWidth()*s.getHeight()-960L*720)/1000000.0+(Math.max(s.getWidth(),s.getHeight())>1280?20:0))).orElseThrow();}
    private void fail(String s){int token=generation;ready=false;closeResources();runOnUiThread(()->{if(generation==token&&!ready)openingRequested=false;});message(s);}
    private void message(String s){runOnUiThread(()->{if(!isDestroyed()){status.setText(s);updateControls();}});}
    private void updateModes(){
        if(normalMode==null)return;
        normalMode.setTextColor(!enhance?GOLD:FG);smart.setTextColor(enhance&&!nightEnabled?GOLD:FG);night.setTextColor(nightEnabled?GOLD:FG);
        normalMode.setBackground(pill(!enhance?0xff30483f:0xff1d292b,13,0));smart.setBackground(pill(enhance&&!nightEnabled?0xff30483f:0xff1d292b,13,0));night.setBackground(pill(nightEnabled?0xff30483f:0xff1d292b,13,0));updateControls();
    }
    private void updateControls(){
        if(shutter==null)return;
        boolean can=ready&&!busy.get()&&pendingSaves.get()<QUEUE_LIMIT, adjust=ready&&!busy.get();
        shutter.setEnabled(can);shutter.setAlpha(can?1f:.45f);flip.setEnabled(!busy.get());zoom.setEnabled(adjust);
        smart.setEnabled(!busy.get());normalMode.setEnabled(!busy.get());night.setEnabled(adjust&&burstSupported);night.setAlpha(night.isEnabled()?1f:.4f);
        flash.setEnabled(adjust&&!nightEnabled&&(autoFlash||forcedFlash));flash.setAlpha(flash.isEnabled()?1f:.45f);
        exposure.setEnabled(adjust&&exposureMax>exposureMin);galleryControl.setEnabled(lastPhoto!=null);galleryControl.setAlpha(lastPhoto!=null?1f:.5f);
    }
    private void showOptions(){
        new AlertDialog.Builder(this).setTitle("إعدادات عدسة").setItems(new String[]{"مختبر الجهاز والأداء","طريقة المعالجة","شبكة التكوين",fastResolution?"الأداء: سريع (اضغط للجودة)":"الأداء: جودة (اضغط للسرعة)"},(d,i)->{
            if(i==0)showLab();else if(i==1)new AlertDialog.Builder(this).setTitle("معالجة الصور").setMessage("ذكي: تحليل الإضاءة ثم تحسين عند الحاجة. أصلي: حفظ مباشر. ليل: دمج إطارين عند دعم الجهاز مع رفض اختلافات الحركة. الأصل محفوظ دائمًا.").setPositiveButton("إغلاق",null).show();
            else if(i==2)gridButton.performClick();
            else if(!busy.get()){fastResolution=!fastResolution;getSharedPreferences("camera",MODE_PRIVATE).edit().putBoolean("fastResolution",fastResolution).apply();restart();}
            else message("انتظر اكتمال الالتقاط");
        }).show();
    }
    private void showLab(){try{
        String report="وضع الأداء: "+(fastResolution?"سريع":"جودة")+"\nزمن أول معاينة: "+openMs+" ms\nفتح الجهاز (من بدء الفتح): "+deviceOpenMs+" ms\nتهيئة الجلسة (من بدء الفتح): "+sessionMs+" ms\nزمن آخر التقاط (الضغط إلى JPEG): "+lastCaptureMs+" ms\nالضغط إلى إرسال الطلب: "+lastMeterMs+" ms\nالضغط إلى إشعار بدء الالتقاط: "+(lastShutterMs<0?"غير متاح":lastShutterMs+" ms")+"\nإرسال الطلب إلى استلام JPEG: "+lastJpegMs+" ms\nزمن آخر حفظ ومعالجة (يشمل انتظار الطابور): "+lastSaveMs+" ms\n\n"+CameraLab.describe(this);TextView t=label(report,13,FG);t.setTextIsSelectable(true);t.setPadding(dp(16),dp(12),dp(16),dp(12));ScrollView scroll=new ScrollView(this);scroll.addView(t);
        new AlertDialog.Builder(this).setTitle("مختبر الكاميرا").setView(scroll).setPositiveButton("إغلاق",null).setNeutralButton("نسخ التقرير",(d,w)->{android.content.ClipboardManager c=getSystemService(android.content.ClipboardManager.class);c.setPrimaryClip(ClipData.newPlainText("Adasa camera report",report));}).show();
    }catch(Exception e){message("تعذر قراءة قدرات الكاميرا");}}
    private void openLast(){
        Uri u=lastPhoto,original=lastOriginal;if(u==null)return;
        boolean comparison=original!=null&&!original.equals(u);
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);content.addView(image,new LinearLayout.LayoutParams(-1,Math.min(dp(360),getResources().getDisplayMetrics().heightPixels/2)));
        TextView hint=label(comparison?"النسخة المحسّنة":"الصورة الأصلية",15,FG);hint.setGravity(Gravity.CENTER);content.addView(hint,new LinearLayout.LayoutParams(-1,dp(44)));
        if(!loadPreview(image,u)){if(u.equals(lastPhoto)){lastPhoto=null;lastOriginal=null;getSharedPreferences("photos",MODE_PRIVATE).edit().clear().apply();thumbnail.setImageDrawable(null);library.setVisibility(View.VISIBLE);}message("الصورة لم تعد متاحة في المعرض");return;}
        AlertDialog.Builder dialog=new AlertDialog.Builder(this).setTitle("آخر صورة").setView(content).setPositiveButton("إغلاق",null)
            .setNeutralButton("فتح في المعرض",(d,w)->openGallery(u));
        if(comparison)dialog.setNegativeButton("قبل / بعد",null);
        AlertDialog shown=dialog.create();shown.show();
        if(comparison){final boolean[] showingOriginal={false};shown.getButton(AlertDialog.BUTTON_NEGATIVE).setOnClickListener(v->{
            boolean next=!showingOriginal[0];if(loadPreview(image,next?original:u)){showingOriginal[0]=next;hint.setText(next?"الصورة الأصلية":"النسخة المحسّنة");}
        });}
    }
    private boolean loadPreview(ImageView target,Uri uri){
        try{
            Bitmap bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,source)->{
                Size sz=info.getSize();int longest=Math.max(sz.getWidth(),sz.getHeight());if(longest>1200)decoder.setTargetSize(Math.max(1,sz.getWidth()*1200/longest),Math.max(1,sz.getHeight()*1200/longest));
            });target.setImageBitmap(bitmap);return true;
        }catch(Exception|OutOfMemoryError e){return false;}
    }
    private void openGallery(Uri u){try{Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(u,"image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}catch(ActivityNotFoundException e){message("الصورة محفوظة في المعرض");}}

    private final class ShutterView extends TextView{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        ShutterView(){super(MainActivity.this);}
        @Override protected void drawableStateChanged(){super.drawableStateChanged();invalidate();}
        @Override protected void onDraw(Canvas c){
            float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-dp(2);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(GOLD);c.drawCircle(x,y,r,p);
            p.setStyle(Paint.Style.FILL);p.setColor(FG);c.drawCircle(x,y,r-dp(isPressed()?11:7),p);
            p.setColor(0xffa4efcf);c.drawCircle(x,y,dp(4),p);
        }
    }
    private final class FocusOverlay extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private float x,y;private boolean visible;
        FocusOverlay(){super(MainActivity.this);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        private final Runnable hide=()->{visible=false;invalidate();};
        void show(float nx,float ny){x=nx;y=ny;visible=true;invalidate();removeCallbacks(hide);postDelayed(hide,850);}
        @Override protected void onDraw(Canvas c){if(!visible)return;p.setColor(GOLD);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));float r=dp(27);c.drawRoundRect(x-r,y-r,x+r,y+r,dp(9),dp(9),p);}
    }
    private final class GridOverlay extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        GridOverlay(){super(MainActivity.this);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        @Override protected void onDraw(Canvas c){p.setColor(0x66ffffff);p.setStrokeWidth(dp(1));float w=getWidth(),h=getHeight();for(int i=1;i<=2;i++){c.drawLine(w*i/3,0,w*i/3,h,p);c.drawLine(0,h*i/3,w,h*i/3,p);}}
    }
    private LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setGravity(Gravity.CENTER_VERTICAL);r.setOrientation(LinearLayout.HORIZONTAL);return r;}
    private TextView label(String t,int size,int color){TextView v=new TextView(this);v.setText(t);v.setTextSize(size);v.setTextColor(color);v.setGravity(Gravity.CENTER_VERTICAL);return v;}
    private TextView button(String t,Runnable r){TextView v=label(t,15,FG);v.setGravity(Gravity.CENTER);v.setBackground(pill(0xc9213032,14,0));v.setOnClickListener(x->r.run());return v;}
    private GradientDrawable pill(int color,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(2),stroke);return d;}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
