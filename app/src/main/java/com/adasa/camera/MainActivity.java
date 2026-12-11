package com.adasa.camera;

import android.Manifest;
import com.adasa.core.CaptureTiming;
import com.adasa.core.PreviewGeometry;
import android.hardware.display.DisplayManager;
import com.adasa.core.ImageProfile;
import com.adasa.core.SceneAnalysis;
import com.adasa.core.LatencyStats;
import com.adasa.core.VideoLimits;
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
import android.provider.MediaStore;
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
    private static final int BG=0xff191513, GOLD=0xffefc79b, FG=0xfffaf5ef;
    private TextureView preview;
    private FrameLayout previewLayer;
    private ImageProfile renderedProfile;
    private int renderedStrength=-1;
    private boolean renderedLut,previewLutEnabled=true;
    private volatile boolean accurateLutPreview=false;
    private boolean sunMode=false;
    private volatile boolean shutterSoundEnabled=false;
    private MediaActionSound shutterSound;
    private volatile int videoQuality=1;
    private volatile boolean zebraEnabled=false;
    private LevelGuide levelGuide;private boolean levelEnabled=false,reduceMotion=false;
    private LinearLayout root, bottomPanel;
    private ScrollView controlsScroll;
    private TextView settingsButton, visibleTimer, enhancementButton, aspectButton, moreButton, photoButton;
    private SeekBar zoomSlider;
    private volatile int aspect=0;
    private int shotAspect;
    private FrameLayout stage;
    private TextView status, shutter, smart, flip, zoom, library, flash, exposureLabel, night, meter, gridButton;
    private LinearLayout light;
    private TextView filterButton, zoomMinus, zoomPlus, proButton;
    private volatile ImageProfile profile=ImageProfile.NONE;
    private volatile boolean keepOriginal=true, haptics=true, manual=false, manualSupported=false;
    private volatile CaptureTiming.Mode captureMode=CaptureTiming.Mode.BALANCED;
    private CaptureTiming.Mode shotMode=CaptureTiming.Mode.BALANCED;
    private volatile int filterStrength=70,sharpening=1;
    private int shotStrength,shotSharpening;
    private TextView lockButton;
    private LinearLayout topBar;
    private volatile boolean meterLocked=false;
    private volatile int whiteBalance=CaptureRequest.CONTROL_AWB_MODE_AUTO;
    private volatile String lastCaptureDetails="—";
    private byte[] thirdCandidate;
    private int nightFrames=2;
    private volatile int smartFrames=0;
    private int shotSmartCount=1;
    private boolean shotSmartRequested,shotSmartBurst;
    private String smartFallback="";
    private final Map<Long,byte[]> smartJpegs=new LinkedHashMap<>();
    private final Map<Long,CaptureMetadata> frameMetadata=new HashMap<>();
    private long firstTimestamp;
    private ImageProfile shotProfile=ImageProfile.NONE;
    private boolean shotKeepOriginal,shotZslRequested,shotLut;
    private volatile boolean rawMode=false,rawSupported=false,rawPrivacyBlocked=false;
    private RawCapture.Frame rawFrame;
    private TotalCaptureResult rawResult;
    private TextView rawButton, videoButton, hdrButton;
    private volatile boolean hdrMode=false;
    private boolean shotHdr=false;
    private long latestExposureNs=0, hdrFirstTs, hdrSecondTs;
    private int latestIso=0;
    private byte[] hdrSecond;
    private double shotHdrRatio=0;
    private final Map<Long,Double> hdrExposures=new HashMap<>();
    private volatile boolean videoMode=false,videoSupported=false,videoAudio=false,recording=false,videoStarting=false;
    private Size recordingSize;
    private VideoRecording video;
    private TextView videoInfo, cameraTitle;
    private volatile String lastVideoFile="—";
    private final Map<String,AtomicInteger> afSamples=new ConcurrentHashMap<>(),afUnconfirmed=new ConcurrentHashMap<>();
    private volatile int videoMinutes=5;
    private volatile String lastPhotoFile="—";
    private volatile int timerSeconds=0, shutterDp=68, manualIso=100;
    private volatile long manualExposureNs=10_000_000L;
    private volatile Range<Integer> isoRange;
    private volatile Range<Long> timeRange;
    private boolean timerPending;
    private android.speech.SpeechRecognizer recognizer;
    private volatile boolean histogramEnabled=false,peakingEnabled=false,fitPreview=false;
    private final AtomicBoolean analysisBusy=new AtomicBoolean();
    private AnalysisOverlay analysisOverlay;
    private long analysisAt;
    private long frameWindow;
    private int frameCount;
    private volatile double previewFps;
    private final LatencyStats previewTimes=new LatencyStats(60),captureTimes=new LatencyStats(100),saveTimes=new LatencyStats(100);
    private volatile long lastQueueMs,lastProcessingMs;
    private long latestFrameNumber=-1;
    private CaptureRequest latestMeterRequest;
    private CaptureRequest currentPreviewRequest;
    private GridOverlay grid;
    private FocusOverlay focusOverlay;
    private ScaleGestureDetector pinch;
    private int focusToken=0;
    private boolean tapActive=false;
    private volatile float zoomMax=1;
    private Rect cropRegion;
    private ImageView thumbnail,filterSample;
    private LinearLayout filterSamplePanel;
    private long filterSampleAt;
    private final AtomicBoolean sampleBusy=new AtomicBoolean();
    private int filterPreviewGeneration;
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
    private final Map<String,LatencyStats> latency=new ConcurrentHashMap<>();
    private String shotMetricProfile;
    private CaptureTiming.Mode effectiveCaptureMode(){return nightEnabled||hdrMode||rawMode?CaptureTiming.Mode.QUALITY:enhance&&!videoMode?profile.captureMode(captureMode):captureMode;}
    private String metricProfile(){return (front?"أمامية":"خلفية")+"/"+(fastResolution?"دقة سريعة":"دقة جودة")+"/"+("التقاط "+effectiveCaptureMode().label);}
    private String metricMode(){return metricProfile()+"/"+(rawMode?"RAW":hdrMode?"حماية إضاءة":nightEnabled?"ليل":enhance?"ذكي":"أصلي")+"/"+profile.name();}
    private void measure(String key,long ms){latency.computeIfAbsent(key,k->new LatencyStats(100)).add(ms);}
    private String summary(String key){LatencyStats stats=latency.get(key);return stats==null?"—":stats.summary().toString();}
    private String latencyReport(){
        String p=metricProfile(),m=metricMode();
        int total=afSamples.getOrDefault(m,new AtomicInteger()).get(),unconfirmed=afUnconfirmed.getOrDefault(m,new AtomicInteger()).get();
        return "\nإحصاءات آخر 100 نتيجة ناجحة في الجلسة ("+m+")"+
                "\nفتح المعاينة: "+summary(p+"/open")+
                "\nالضغط إلى JPEG: "+summary(m+"/capture")+"\nالضغط إلى إشعار بدء الالتقاط: "+summary(m+"/start")+
                "\nالحفظ والمعالجة: "+summary(m+"/save")+"\nالمعالجة والكتابة دون الطابور: "+summary(m+"/processing")+"\nانتظار الطابور: "+summary(m+"/queue")+"\nمحاولات AF دون تأكيد حديث: "+unconfirmed+" / "+total+" (ليس مقياس ضبابية)\n";
    }
    private final Map<Boolean,String> cameraIds=new HashMap<>();
    private final Map<String,CameraCharacteristics> cameraInfo=new HashMap<>();
    private CameraDevice device;
    private CameraCaptureSession session;
    private ImageReader reader;
    private Surface surface;
    private CaptureRequest.Builder request;
    private volatile CameraCharacteristics characteristics;
    private volatile Size previewSize;
    private volatile boolean active=false, ready=false, enhance=true, front=false;
    private boolean openingRequested=false;
    private volatile int cameraAttempt=0;
    private SurfaceTexture currentTexture;
    private final ArrayDeque<String> candidates=new ArrayDeque<>();
    private String currentCameraId;
    private final DisplayManager.DisplayListener displayListener=new DisplayManager.DisplayListener(){
        public void onDisplayAdded(int id){}
        public void onDisplayRemoved(int id){}
        public void onDisplayChanged(int id){if(preview!=null)applyTransform();}
    };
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
            if(result.getFrameNumber()<=latestFrameNumber)return;latestFrameNumber=result.getFrameNumber();latestMeterRequest=req;
            Long exposureTime=result.get(CaptureResult.SENSOR_EXPOSURE_TIME);Integer sensorIso=result.get(CaptureResult.SENSOR_SENSITIVITY);
            latestExposureNs=exposureTime==null?0:exposureTime;latestIso=sensorIso==null?0:sensorIso;
            latestAf=result.get(CaptureResult.CONTROL_AF_STATE);latestAe=result.get(CaptureResult.CONTROL_AE_STATE);latestMeter=SystemClock.elapsedRealtime();
            if(capturePending&&!awaitingImage)advanceCapture(result);
        }
    };
    private long shotToken=0;
    private OrientationEventListener orientationListener;
    private volatile int deviceDegrees=0;
    private boolean awaitingImage=false;

    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        if((getApplicationInfo().flags&android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE)!=0)
            StrictMode.setVmPolicy(new StrictMode.VmPolicy.Builder().detectLeakedClosableObjects().penaltyLog().build());
        SharedPreferences settings=getSharedPreferences("camera",MODE_PRIVATE);
        fastResolution=settings.getBoolean("fastResolution",false);
        histogramEnabled=settings.getBoolean("histogram",false);peakingEnabled=settings.getBoolean("peaking",false);fitPreview=settings.getBoolean("fitPreview",false);
        keepOriginal=settings.getBoolean("keepOriginal",true);
        videoAudio=settings.getBoolean("videoAudio",false);
        rawPrivacyBlocked=settings.getBoolean("rawPrivacyBlocked",false);
        videoMinutes=Math.max(1,Math.min(20,settings.getInt("videoMinutes",5)));
        haptics=settings.getBoolean("haptics",true);
        try{captureMode=CaptureTiming.Mode.valueOf(settings.getString("captureMode",settings.contains("captureSpeed")?(settings.getBoolean("captureSpeed",false)?"FAST":"QUALITY"):"BALANCED"));}catch(IllegalArgumentException ignored){}
        smartFrames=settings.getInt("smartFramePolicy",0);
        if(smartFrames!=1&&smartFrames!=2&&smartFrames!=4)smartFrames=0;
        filterStrength=Math.max(0,Math.min(100,settings.getInt("filterStrength",70)));
        previewLutEnabled=settings.getBoolean("previewLutEnabled",true);sunMode=settings.getBoolean("sunMode",false);shutterSoundEnabled=settings.getBoolean("shutterSound",false);videoQuality=Math.max(0,Math.min(1,settings.getInt("videoQuality",1)));zebraEnabled=settings.getBoolean("zebra",false);levelEnabled=settings.getBoolean("levelEnabled",false);reduceMotion=settings.getBoolean("reduceMotion",false);
        sharpening=Math.max(0,Math.min(2,settings.getInt("sharpeningChoice",settings.getInt("sharpening",1)==0?0:1)));
        whiteBalance=settings.getInt("whiteBalance",CaptureRequest.CONTROL_AWB_MODE_AUTO);
        lastCaptureDetails=settings.getString("lastCaptureDetails","—");
        shutterDp=Math.max(52,Math.min(88,settings.getInt("shutterDp",68)));
        aspect=Math.max(0,Math.min(3,settings.getInt("aspect",0)));
        enhance=settings.getBoolean("simpleEnhance",true);
        timerSeconds=settings.getInt("timerSeconds",0);
        try{profile=ImageProfile.valueOf(settings.getString("profile","NONE"));}catch(IllegalArgumentException ignored){}
        if(profile==ImageProfile.DETAIL)profile=ImageProfile.NONE;
        if(profile.primary()){enhance=true;hdrMode=profile.requestsHdr();nightEnabled=profile.requestsNight();if(profile.requestsDetail())fastResolution=false;}
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        root.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);
        boolean wide=getResources().getConfiguration().orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        if(wide)root.setOrientation(LinearLayout.HORIZONTAL);
        bottomPanel=new LinearLayout(this);bottomPanel.setOrientation(LinearLayout.VERTICAL);bottomPanel.setGravity(Gravity.CENTER);
        if(Build.VERSION.SDK_INT>=30) root.setOnApplyWindowInsetsListener((v,insets)->{
            android.graphics.Insets a=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout());v.setPadding(a.left,a.top,a.right,a.bottom);return insets;});
        stage=new FrameLayout(this);stage.setBackgroundColor(BG);
        stage.setMinimumHeight(0);
        preview=new TextureView(this);preview.setContentDescription("معاينة الكاميرا، المس موضع التركيز المطلوب؛ تفعيل زر الوصول يركز في المنتصف");
        preview.setOnClickListener(v->tapFocus(preview.getWidth()/2f,preview.getHeight()/2f));preview.setFocusable(true);
        previewLayer=new FrameLayout(this);previewLayer.addView(preview,new FrameLayout.LayoutParams(-1,-1));stage.addView(previewLayer,new FrameLayout.LayoutParams(-1,-1));
        filterSamplePanel=new LinearLayout(this);filterSamplePanel.setOrientation(LinearLayout.VERTICAL);filterSamplePanel.setBackgroundColor(0xcc101416);
        filterSample=new ImageView(this);filterSample.setScaleType(ImageView.ScaleType.FIT_CENTER);filterSamplePanel.addView(filterSample,new LinearLayout.LayoutParams(dp(96),dp(72)));
        filterSamplePanel.addView(label("عينة الفلتر",12,FG));
        FrameLayout.LayoutParams sampleLayout=new FrameLayout.LayoutParams(dp(104),-2,Gravity.BOTTOM|Gravity.LEFT);sampleLayout.setMargins(dp(8),0,0,dp(8));stage.addView(filterSamplePanel,sampleLayout);filterSamplePanel.setVisibility(View.GONE);
        levelGuide=new LevelGuide(this);levelGuide.setVisibility(View.GONE);stage.addView(levelGuide,new FrameLayout.LayoutParams(-1,-1));
        grid=new GridOverlay();stage.addView(grid,new FrameLayout.LayoutParams(-1,-1));grid.setVisibility(settings.getBoolean("grid",false)?View.VISIBLE:View.GONE);
        analysisOverlay=new AnalysisOverlay();stage.addView(analysisOverlay,new FrameLayout.LayoutParams(-1,-1));
        focusOverlay=new FocusOverlay();stage.addView(focusOverlay,new FrameLayout.LayoutParams(-1,-1));
        pinch=new ScaleGestureDetector(this,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){
                if(ready&&!busy.get()){
                    float next=Math.max(1,Math.min(zoomMax,zoomRatio*d.getScaleFactor()));
                    zoomRatio=next;syncZoom();
                    Handler h=cam;if(h!=null){h.removeCallbacks(refreshTask);h.postDelayed(refreshTask,35);}
                }return true;
            }
        });
        preview.setOnTouchListener(new View.OnTouchListener(){
            private boolean multi;private float x,y;
            public boolean onTouch(View v,android.view.MotionEvent e){
                pinch.onTouchEvent(e);
                if(e.getActionMasked()==MotionEvent.ACTION_DOWN){multi=false;x=e.getX();y=e.getY();}
                if(e.getPointerCount()>1)v.getParent().requestDisallowInterceptTouchEvent(true);
                if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL)v.getParent().requestDisallowInterceptTouchEvent(false);
                if(e.getPointerCount()>1)multi=true;
                if(e.getActionMasked()==MotionEvent.ACTION_UP&&!multi&&Math.abs(e.getX()-x)<dp(15)&&Math.abs(e.getY()-y)<dp(15))tapFocus(e.getX(),e.getY());
                return true;
            }
        });
        LinearLayout top=row();topBar=top;top.setBackgroundColor(sunMode?0xff000000:0x00191513);top.setPadding(dp(8),dp(2),dp(8),dp(2));
        TextView title=label("عدسة",16,FG);cameraTitle=title;title.setTypeface(null,1);title.setShadowLayer(dp(3),0,1,0xff000000);title.setMinHeight(dp(40));top.addView(title,new LinearLayout.LayoutParams(0,-2,1));
        aspectButton=button(aspectLabel(),this::showAspect);top.addView(aspectButton,new LinearLayout.LayoutParams(dp(54),dp(44)));
        flash=button("فلاش",()->changeFlash());
        top.addView(flash,new LinearLayout.LayoutParams(dp(76),dp(48)));
        visibleTimer=button("مؤقت",()->showTimer());top.addView(visibleTimer,new LinearLayout.LayoutParams(dp(55),dp(48)));
        settingsButton=button("⚙",()->showOptions());settingsButton.setContentDescription("الإعدادات");top.addView(settingsButton,new LinearLayout.LayoutParams(dp(48),dp(48)));
        for(TextView control:new TextView[]{flash,visibleTimer,settingsButton,aspectButton})control.setBackground(null);
        stage.addView(top,new FrameLayout.LayoutParams(-1,-2,Gravity.TOP));
        status=label("جارٍ تهيئة الكاميرا",12,FG);status.setBackground(pill(0xb5101719,16,0));status.setGravity(Gravity.CENTER);status.setMaxLines(2);status.setEllipsize(android.text.TextUtils.TruncateAt.END);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setOnClickListener(v->retryCamera());
        FrameLayout.LayoutParams sp=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.CENTER_HORIZONTAL);sp.topMargin=dp(58);status.setPadding(dp(12),dp(8),dp(12),dp(8));stage.addView(status,sp);
        top.addOnLayoutChangeListener((v,l,t,r,bottom,ol,ot,or,ob)->{
            FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)status.getLayoutParams();
            int margin=Math.max(dp(58),v.getHeight()+dp(6));if(lp.topMargin!=margin){lp.topMargin=margin;status.setLayoutParams(lp);}
        });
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
        zoomMinus=button("تبعيد −",()->setZoom(zoomRatio/1.3f));zoomMinus.setContentDescription("تبعيد");
        zoom=button("1×",()->setZoom(1));zoom.setTextColor(GOLD);zoom.setContentDescription("إعادة التقريب إلى واحد");
        zoomPlus=button("تقريب +",()->setZoom(zoomRatio*1.3f));zoomPlus.setContentDescription("تقريب");
        meter=button("± EV",()->showExposure());
        gridButton=button("شبكة",()->{boolean show=grid.getVisibility()!=View.VISIBLE;grid.setVisibility(show?View.VISIBLE:View.GONE);gridButton.setTextColor(show?GOLD:FG);gridButton.setSelected(show);gridButton.setText(show?"شبكة ✓":"شبكة");getSharedPreferences("camera",MODE_PRIVATE).edit().putBoolean("grid",show).apply();});
        gridButton.setSelected(grid.getVisibility()==View.VISIBLE);gridButton.setText(grid.isSelected()?"شبكة ✓":"شبكة");gridButton.setTextColor(grid.isSelected()?GOLD:FG);
        filterButton=button("الفلاتر",()->showFilters());
        proButton=button("احترافي",()->showProMenu());
        lockButton=button("قفل AE/AF",()->toggleMeterLock());

        LinearLayout tools=row();tools.setPadding(dp(6),0,dp(6),0);
        enhancementButton=button("تحسين",this::toggleEnhancement);
        enhancementButton.setOnLongClickListener(v->{showEnhancement();return true;});
        for(TextView tool:new TextView[]{filterButton,enhancementButton}){tool.setBackground(null);tools.addView(tool,new LinearLayout.LayoutParams(0,dp(44),1));}
        bottomPanel.addView(tools);
        LinearLayout zoomStrip=row();zoomStrip.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);zoomStrip.setGravity(Gravity.CENTER);
        zoom.setText("1×");zoom.setBackground(null);
        zoomStrip.addView(zoom,new LinearLayout.LayoutParams(dp(58),dp(44)));
        zoomSlider=new SeekBar(this);zoomSlider.setMax(100);zoomSlider.setContentDescription("التقريب بالسحب");zoomStrip.addView(zoomSlider,new LinearLayout.LayoutParams(dp(146),dp(44)));
        zoomSlider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int v,boolean user){if(user)setZoom((float)Math.pow(Math.max(1,zoomMax),v/100.0));}
        });
        FrameLayout.LayoutParams zp=new FrameLayout.LayoutParams(-2,-2,Gravity.BOTTOM|Gravity.CENTER_HORIZONTAL);stage.addView(zoomStrip,zp);
        stage.addOnLayoutChangeListener((v,l,t,r,bottom,ol,ot,or,ob)->layoutFrame());
        root.addView(stage,wide?new LinearLayout.LayoutParams(0,-1,1):new LinearLayout.LayoutParams(-1,0,1));
        smart=button("ذكي",()->{selectPhotoMode(true,false);});
        night=button("ليل",()->{if(burstSupported)selectPhotoMode(true,true);});
        TextView normal=button("أصلي",()->{selectPhotoMode(false,false);});
        normalMode=normal;
        rawButton=button("RAW",()->{if(!ready||busy.get()||rawPrivacyBlocked||!rawSupported)return;rawMode=!rawMode;videoMode=false;hdrMode=false;nightEnabled=false;updateModes();restart();});
        videoButton=button("فيديو",()->{if(!ready||busy.get())return;boolean restartNeeded=rawMode;videoMode=true;rawMode=false;hdrMode=false;nightEnabled=false;manual=false;flashMode=CaptureRequest.CONTROL_AE_MODE_ON;updateModes();updateFlashLabel();if(restartNeeded)restart();else if(cam!=null)cam.post(refreshTask);});
        hdrButton=button("حماية إضاءة",()->{if(!ready||busy.get())return;boolean restartNeeded=rawMode;clearIncompatiblePreset(true,false,true);hdrMode=true;rawMode=false;videoMode=false;manual=false;nightEnabled=false;enhance=true;flashMode=CaptureRequest.CONTROL_AE_MODE_ON;updateModes();updateFlashLabel();if(restartNeeded)restart();else if(cam!=null)cam.post(refreshTask);});

        HorizontalScrollView modeScroll=new HorizontalScrollView(this);modeScroll.setHorizontalScrollBarEnabled(false);modeScroll.setFillViewport(true);
        LinearLayout modes=row();modes.setGravity(Gravity.CENTER);modes.setPadding(dp(8),0,dp(8),0);
        photoButton=button("صورة",()->{if(videoMode||nightEnabled||hdrMode||rawMode)selectPhotoMode(enhance,false);});
        moreButton=button("المزيد",()->showMenu("أوضاع وأدوات",hdrButton,rawButton,proButton,meter,gridButton));
        for(TextView m:new TextView[]{videoButton,photoButton,night,moreButton}){
            LinearLayout.LayoutParams item=new LinearLayout.LayoutParams(-2,dp(44));item.setMargins(dp(4),0,dp(4),0);m.setPadding(dp(12),0,dp(12),0);m.setBackground(null);modes.addView(m,item);
        }
        modeScroll.addView(modes,new HorizontalScrollView.LayoutParams(-2,-2));bottomPanel.addView(modeScroll);
        videoInfo=label("",12,FG);videoInfo.setGravity(Gravity.CENTER);videoInfo.setVisibility(View.GONE);bottomPanel.addView(videoInfo,new LinearLayout.LayoutParams(-1,-2));
        LinearLayout controls=row();controls.setGravity(Gravity.CENTER);controls.setPadding(dp(24),0,dp(24),dp(6));
        flip=button("↻",()->{if(!busy.get()&&!timerPending){front=!front;manual=false;rawMode=false;hdrMode=false;zoomRatio=1;exposureIndex=0;nightEnabled=false;if(!videoMode&&profile.primary()){enhance=true;hdrMode=profile.requestsHdr();nightEnabled=profile.requestsNight();}flashMode=CaptureRequest.CONTROL_AE_MODE_ON;zoom.setText("1×");restart();}});
        FrameLayout gallery=new FrameLayout(this);gallery.setBackground(pill(0xff263335,14,0));gallery.setContentDescription("آخر صورة");
        thumbnail=new ImageView(this);thumbnail.setScaleType(ImageView.ScaleType.CENTER_CROP);thumbnail.setClipToOutline(true);thumbnail.setBackground(pill(0xff263335,14,0));gallery.addView(thumbnail,new FrameLayout.LayoutParams(-1,-1));
        library=label("المعرض",12,FG);library.setGravity(Gravity.CENTER);gallery.addView(library,new FrameLayout.LayoutParams(-1,-1));gallery.setOnClickListener(v->openLast());gallery.setOnLongClickListener(v->{pickPhoto();return true;});
        galleryControl=gallery;
        controls.addView(gallery,new LinearLayout.LayoutParams(dp(50),dp(50)));
        Space space1=new Space(this);controls.addView(space1,new LinearLayout.LayoutParams(0,1,1));
        shutter=new ShutterView();shutter.setContentDescription("التقاط صورة");shutter.setOnClickListener(v->triggerPhoto());
        controls.addView(shutter,new LinearLayout.LayoutParams(dp(shutterDp),dp(shutterDp)));
        Space space2=new Space(this);controls.addView(space2,new LinearLayout.LayoutParams(0,1,1));
        flip.setContentDescription("تبديل الكاميرا");flip.setTextSize(24);flip.setBackground(null);controls.addView(flip,new LinearLayout.LayoutParams(dp(52),dp(52)));bottomPanel.addView(controls,new LinearLayout.LayoutParams(-1,-2));
        controlsScroll=new ScrollView(this);controlsScroll.setFillViewport(true);controlsScroll.addView(bottomPanel,new ScrollView.LayoutParams(-1,-2));
        root.addView(controlsScroll,wide?new LinearLayout.LayoutParams(dp(270),-1):new LinearLayout.LayoutParams(-1,-2));
        updateModes();
        setContentView(root);
        android.content.SharedPreferences prefs=getSharedPreferences("photos",MODE_PRIVATE);
        String saved=prefs.getString("last",null), original=prefs.getString("original",null);
        if(saved!=null)lastPhoto=Uri.parse(saved);
        if(original!=null)lastOriginal=Uri.parse(original);
        applyFilterPreview();
        if(lastPhoto!=null)updateThumbnail(lastPhoto);
        processor.execute(()->PhotoStore.cleanCache(getApplicationContext()));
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
                if(!ready)return;
                long now=SystemClock.elapsedRealtime();
                if(!firstPreview){firstPreview=true;openMs=now-openStart;previewTimes.add(openMs);measure(metricProfile()+"/open",openMs);frameWindow=now;frameCount=0;}
                if(++frameCount>1&&now-frameWindow>=1000){previewFps=1000.0*(frameCount-1)/(now-frameWindow);frameWindow=now;frameCount=1;}
                if((histogramEnabled||peakingEnabled||zebraEnabled)&&!busy.get()&&now-analysisAt>=650)analyzePreview(now);
                if(filterSamplePanel.getVisibility()==View.VISIBLE&&!busy.get()&&now-filterSampleAt>=400)updateFilterSample(now);
            }
        });
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED&&!settings.getBoolean("cameraPermissionAsked",false))requestPermissions(new String[]{Manifest.permission.CAMERA},7);
        updateControls();
        if(shutterSoundEnabled)preview.post(this::prepareShutterSound);
    }
    private void prepareShutterSound(){if(shutterSoundEnabled&&shutterSound==null&&!isDestroyed())try{shutterSound=new MediaActionSound();shutterSound.load(MediaActionSound.SHUTTER_CLICK);}catch(RuntimeException ignored){}}
    @Override public void onConfigurationChanged(android.content.res.Configuration config){
        super.onConfigurationChanged(config);
        boolean wide=config.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        root.setOrientation(wide?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
        stage.setLayoutParams(wide?new LinearLayout.LayoutParams(0,-1,1):new LinearLayout.LayoutParams(-1,0,1));
        controlsScroll.setLayoutParams(wide?new LinearLayout.LayoutParams(dp(270),-1):new LinearLayout.LayoutParams(-1,-2));
        preview.post(()->{layoutFrame();applyTransform();});
    }
    @Override protected void onResume(){super.onResume();getSystemService(DisplayManager.class).registerDisplayListener(displayListener,new Handler(Looper.getMainLooper()));if(orientationListener!=null&&orientationListener.canDetectOrientation())orientationListener.enable();active=true;if(levelGuide!=null)levelGuide.start(levelEnabled&&!reduceMotion);if(cameraThread==null){cameraThread=new HandlerThread("adasa-camera");cameraThread.start();cam=new Handler(cameraThread.getLooper());}restart();}
    @Override protected void onPause(){
        getSystemService(DisplayManager.class).unregisterDisplayListener(displayListener);active=false;timerPending=false;stopVoice();if(levelGuide!=null)levelGuide.stop();if(orientationListener!=null)orientationListener.disable();stopCamera();
        super.onPause();
    }
    @Override protected void onDestroy(){if(shutterSound!=null){shutterSound.release();shutterSound=null;}thumbnails.shutdown();HandlerThread thread=cameraThread;Handler h=cam;if(thread!=null&&h!=null){h.post(()->{closeResources();processor.shutdown();thread.quitSafely();});}else processor.shutdown();super.onDestroy();}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] g){super.onRequestPermissionsResult(r,p,g);if(r==7){if(g.length>0)getSharedPreferences("camera",MODE_PRIVATE).edit().putBoolean("cameraPermissionAsked",true).apply();if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)restart();else message("يلزم إذن الكاميرا — اضغط هنا للمتابعة");}else if(r==9){if(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED)message("تم منح إذن الصوت؛ افتح الالتقاط الصوتي مجددًا");else message("لم يُمنح إذن الميكروفون");}else if(r==8){message(g.length>0&&g[0]==PackageManager.PERMISSION_GRANTED?"تم منح إذن الصوت؛ اضغط التسجيل":"رفض إذن الصوت؛ أوقف الصوت من الإعدادات لتسجيل صامت");}}
    private void retryCamera(){
        if(busy.get()||ready||!active)return;
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){
            if(!getSharedPreferences("camera",MODE_PRIVATE).getBoolean("cameraPermissionAsked",false)||shouldShowRequestPermissionRationale(Manifest.permission.CAMERA))requestPermissions(new String[]{Manifest.permission.CAMERA},7);
            else new AlertDialog.Builder(this,getResources().getIdentifier("CameraDialog","style",getPackageName())).setTitle("إذن الكاميرا").setMessage("فعّل إذن الكاميرا من إعدادات النظام للمتابعة.")
                .setPositiveButton("فتح الإعدادات",(d,w)->startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName()))))
                .setNegativeButton("إلغاء",null).show();
        }else restart();
    }
    private void restart(){
        if(!active||cam==null)return;
        if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){openingRequested=false;message("يلزم إذن الكاميرا — اضغط هنا للمتابعة");return;}
        timerPending=false;stopVoice();analysisOverlay.clear();int token=++generation;openingRequested=true;ready=false;firstPreview=false;openStart=SystemClock.elapsedRealtime();deviceOpenMs=0;sessionMs=0;openMs=0;previewFps=0;updateControls();message("جارٍ فتح الكاميرا");
        SurfaceTexture texture=preview.isAvailable()?preview.getSurfaceTexture():null;
        cam.post(()->{closeResources();if(valid(token))open(token,texture);});
    }
    private boolean valid(int t){return active&&generation==t;}
    private void stopCamera(){openingRequested=false;generation++;ready=false;Handler h=cam;if(h!=null)h.post(this::closeResources);}
    private void closeResources(){
        if(video!=null||recording||videoStarting){
            if(session!=null){try{session.stopRepeating();}catch(Exception ignored){}session.close();session=null;}
            Uri saved=finishVideoFile(recording);
            video=null;recording=false;videoStarting=false;busy.set(false);
            if(saved!=null)message("تم حفظ الفيديو في المعرض");else message("انتهى التسجيل دون ملف صالح للحفظ");
            clearVideoInfo();
        }
        if(session!=null){session.close();session=null;}if(device!=null){device.close();device=null;}if(reader!=null){reader.close();reader=null;}if(surface!=null){surface.release();surface=null;}
        request=null;jpegSize=null;focusToken++;tapActive=false;meterLocked=false;latestAf=null;latestAe=null;latestMeter=0;latestExposureNs=0;latestIso=0;latestFrameNumber=-1;latestMeterRequest=null;currentPreviewRequest=null;if(capturePending&&firstFrame!=null)completeFrames(firstFrame,null);else if(capturePending){capturePending=false;awaitingImage=false;releaseCapture();}firstFrame=null;hdrSecond=null;thirdCandidate=null;smartJpegs.clear();frameMetadata.clear();hdrExposures.clear();rawFrame=null;rawResult=null;
    }
    private static boolean usableSizes(Size[] sizes){
        return sizes!=null&&Arrays.stream(sizes).anyMatch(size->size!=null&&size.getWidth()>0&&size.getHeight()>0);
    }
    private void open(int token,SurfaceTexture texture){
        currentTexture=texture;candidates.clear();
        try{
            CameraManager manager=getSystemService(CameraManager.class);
            String preferred=cameraIds.get(front);
            for(String id:manager.getCameraIdList()){
                try{
                    CameraCharacteristics item=cameraInfo.get(id);
                    if(item==null){item=manager.getCameraCharacteristics(id);cameraInfo.put(id,item);}
                    Integer facing=item.get(CameraCharacteristics.LENS_FACING);
                    StreamConfigurationMap sm=item.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
                    if(facing!=null&&facing==(front?CameraCharacteristics.LENS_FACING_FRONT:CameraCharacteristics.LENS_FACING_BACK)
                            &&sm!=null&&usableSizes(sm.getOutputSizes(ImageFormat.JPEG))&&usableSizes(sm.getOutputSizes(SurfaceTexture.class))){
                        if(id.equals(preferred))candidates.addFirst(id);else candidates.addLast(id);
                    }
                }catch(CameraAccessException|RuntimeException ignored){}
            }
            tryNextCamera(token,"لا توجد كاميرا تدعم JPEG والمعاينة");
        }catch(Exception e){if(valid(token))fail("تعذر قراءة الكاميرات");}
    }
    private boolean validAttempt(int token,int attempt){return valid(token)&&cameraAttempt==attempt;}
    private void tryNextCamera(int token,String reason){
        if(!valid(token))return;
        int attempt=++cameraAttempt;
        ready=false;closeResources();
        String chosen=candidates.pollFirst();
        if(chosen==null){fail(reason);return;}
        currentCameraId=chosen;
        try{
            CameraManager manager=getSystemService(CameraManager.class);
            CameraCharacteristics c=cameraInfo.get(chosen);
            characteristics=c;
            Float supportedZoom=c.get(CameraCharacteristics.SCALER_AVAILABLE_MAX_DIGITAL_ZOOM);zoomMax=supportedZoom==null?1:Math.max(1,Math.min(8,supportedZoom));zoomRatio=Math.min(zoomRatio,zoomMax);
            burstSupported=CameraLab.has(c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES),CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_BURST_CAPTURE);
            rawSupported=!rawPrivacyBlocked&&CameraLab.has(c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES),CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_RAW)
                &&c.get(CameraCharacteristics.SENSOR_INFO_COLOR_FILTER_ARRANGEMENT)!=null
                &&c.get(CameraCharacteristics.SENSOR_INFO_WHITE_LEVEL)!=null
                &&c.get(CameraCharacteristics.SENSOR_BLACK_LEVEL_PATTERN)!=null;
            if(!rawSupported)rawMode=false;
            if(!burstSupported){nightEnabled=false;hdrMode=false;}
            manualSupported=CameraLab.has(c.get(CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES),CameraCharacteristics.REQUEST_AVAILABLE_CAPABILITIES_MANUAL_SENSOR);
            isoRange=c.get(CameraCharacteristics.SENSOR_INFO_SENSITIVITY_RANGE);timeRange=c.get(CameraCharacteristics.SENSOR_INFO_EXPOSURE_TIME_RANGE);
            if(!manualSupported||isoRange==null||timeRange==null){manual=false;hdrMode=false;}
            else{manualIso=isoRange.clamp(manualIso);manualExposureNs=timeRange.clamp(manualExposureNs);}
            Range<Integer> range=c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_RANGE);
            Rational step=c.get(CameraCharacteristics.CONTROL_AE_COMPENSATION_STEP);
            exposureMin=range==null?0:range.getLower();exposureMax=range==null?0:range.getUpper();
            exposureStep=step==null?0:step.floatValue();exposureIndex=Math.max(exposureMin,Math.min(exposureMax,exposureIndex));
            int[] aeModes=c.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES);
            boolean hasFlash=Boolean.TRUE.equals(c.get(CameraCharacteristics.FLASH_INFO_AVAILABLE));
            autoFlash=hasFlash&&CameraLab.has(aeModes,CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH);
            forcedFlash=hasFlash&&CameraLab.has(aeModes,CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH);
            if((flashMode==CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH&&!autoFlash)||(flashMode==CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH&&!forcedFlash))flashMode=CaptureRequest.CONTROL_AE_MODE_ON;
            runOnUiThread(()->{if(validAttempt(token,attempt)){exposure.setMax(Math.max(0,exposureMax-exposureMin));exposure.setProgress(exposureIndex-exposureMin);updateExposureLabel();updateFlashLabel();updateModes();updateControls();}});
            StreamConfigurationMap map=c.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);if(map==null)throw new IllegalStateException("formats");
            jpegSize=chooseJpeg(map,fastResolution);
            Size[] videoSizes=map.getOutputSizes(MediaRecorder.class);
            recordingSize=null;if(videoSizes!=null)for(Size candidate:videoSizes){
                if(candidate.getWidth()<=1920&&candidate.getHeight()<=1080&&candidate.getWidth()>=640&&candidate.getHeight()>=480&&(recordingSize==null||(long)candidate.getWidth()*candidate.getHeight()>(long)recordingSize.getWidth()*recordingSize.getHeight()))recordingSize=candidate;
            }
            videoSupported=recordingSize!=null;if(!videoSupported)videoMode=false;
            if(rawMode){Size[] rs=map.getOutputSizes(ImageFormat.RAW_SENSOR);if(rs==null||rs.length==0){rawSupported=false;rawMode=false;}else{
                Size best=null;for(Size size:rs){long pixels=(long)size.getWidth()*size.getHeight();if(pixels<=30_000_000L&&(best==null||pixels>(long)best.getWidth()*best.getHeight()))best=size;}
                if(best==null){rawMode=false;rawSupported=false;message("RAW يتجاوز ميزانية الذاكرة");}else jpegSize=best;
            }}
            previewSize=choosePreview(map.getOutputSizes(SurfaceTexture.class),jpegSize);
            manager.openCamera(chosen,new CameraDevice.StateCallback(){
                @Override public void onOpened(CameraDevice d){if(!validAttempt(token,attempt)||jpegSize==null){d.close();return;}device=d;deviceOpenMs=SystemClock.elapsedRealtime()-openStart;if(surface!=null)configure(token);}
                @Override public void onDisconnected(CameraDevice d){d.close();if(validAttempt(token,attempt))tryNextCamera(token,"انقطع اتصال الكاميرا");}
                @Override public void onError(CameraDevice d,int e){d.close();if(validAttempt(token,attempt))tryNextCamera(token,"تعذر فتح الكاميرا ("+e+")");}
            },cam);
            // Driver opening overlaps allocation and UI layout; no camera is kept open off-screen.
            reader=ImageReader.newInstance(jpegSize.getWidth(),jpegSize.getHeight(),(rawMode?ImageFormat.RAW_SENSOR:ImageFormat.JPEG),rawMode?2:3);
            final boolean rawReader=rawMode;reader.setOnImageAvailableListener(r->{if(!validAttempt(token,attempt)||r!=reader)return;if(rawReader)receiveRaw(r,token);else receive(r,token);},cam);
            if(currentTexture!=null)attachPreview(token,currentTexture);
            cam.postDelayed(()->{if(validAttempt(token,attempt)&&!ready&&(device==null||surface!=null))tryNextCamera(token,"انتهت مهلة فتح الكاميرا");},5000);
        }catch(Exception e){if(validAttempt(token,attempt))tryNextCamera(token,"تعذر تشغيل الكاميرا");}
    }
    private void attachPreview(int token,SurfaceTexture texture){
        if(!valid(token)||surface!=null||jpegSize==null)return;
        currentTexture=texture;
        try{
            texture.setDefaultBufferSize(previewSize.getWidth(),previewSize.getHeight());
            surface=new Surface(texture);
            runOnUiThread(()->{if(valid(token))applyTransform();});
            if(device!=null)configure(token);
        }catch(Exception e){if(valid(token))tryNextCamera(token,"تعذر تجهيز سطح المعاينة");}
    }
    @SuppressWarnings("deprecation") private void configure(int token){
        int attempt=cameraAttempt;
        try{
            request=device.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW);request.addTarget(surface);applyAuto(request);applyQuality(request,false);
            device.createCaptureSession(Arrays.asList(surface,reader.getSurface()),new CameraCaptureSession.StateCallback(){
                public void onConfigured(CameraCaptureSession s){if(!validAttempt(token,attempt)||device==null||request==null){s.close();return;}session=s;sessionMs=SystemClock.elapsedRealtime()-openStart;try{currentPreviewRequest=request.build();s.setRepeatingRequest(currentPreviewRequest,meterCallback,cam);ready=true;cameraIds.put(front,currentCameraId);message("جاهز للتصوير");}catch(Exception e){tryNextCamera(token,"تعذر عرض المعاينة");}}
                public void onConfigureFailed(CameraCaptureSession s){s.close();if(validAttempt(token,attempt)){if(rawMode){rawMode=false;runOnUiThread(()->{if(valid(token)){updateModes();restart();}});}else tryNextCamera(token,"تعذر إعداد الكاميرا");}}
            },cam);
        }catch(Exception e){if(validAttempt(token,attempt))tryNextCamera(token,"تعذر إعداد الكاميرا");}
    }
    private void applyQuality(CaptureRequest.Builder b,boolean still){
        int[] noise=characteristics.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES);
        int[] edge=characteristics.get(CameraCharacteristics.EDGE_AVAILABLE_EDGE_MODES);
        boolean highQuality=still&&(shotMode==CaptureTiming.Mode.QUALITY||shotEnhance&&!shotFast);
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
        int[] awb=characteristics.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES);
        int wanted=CameraLab.has(awb,whiteBalance)?whiteBalance:CaptureRequest.CONTROL_AWB_MODE_AUTO;
        if(CameraLab.has(awb,wanted))b.set(CaptureRequest.CONTROL_AWB_MODE,wanted);
        int[] af=characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES);
        if(CameraLab.has(af,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE))b.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
        else if(CameraLab.has(af,CaptureRequest.CONTROL_AF_MODE_AUTO))b.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_AUTO);
        int[] ae=characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_MODES);
        if(CameraLab.has(ae,flashMode))b.set(CaptureRequest.CONTROL_AE_MODE,flashMode);
        if(manual&&manualSupported){
            b.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_OFF);
            b.set(CaptureRequest.SENSOR_SENSITIVITY,manualIso);
            b.set(CaptureRequest.SENSOR_EXPOSURE_TIME,manualExposureNs);
            Long maxFrame=characteristics.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION);
            long duration=Math.max(manualExposureNs,33_333_333L);
            b.set(CaptureRequest.SENSOR_FRAME_DURATION,maxFrame==null?duration:Math.min(duration,maxFrame));
        }else if(exposureMax>exposureMin)b.set(CaptureRequest.CONTROL_AE_EXPOSURE_COMPENSATION,exposureIndex);
        int[] ois=characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION);
        if(CameraLab.has(ois,CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON))b.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_ON);
        android.graphics.Rect a=characteristics.get(CameraCharacteristics.SENSOR_INFO_ACTIVE_ARRAY_SIZE);
        if(a!=null&&zoomRatio>1){int w=(int)(a.width()/zoomRatio),h=(int)(a.height()/zoomRatio);cropRegion=new Rect(a.centerX()-w/2,a.centerY()-h/2,a.centerX()+w/2,a.centerY()+h/2);b.set(CaptureRequest.SCALER_CROP_REGION,cropRegion);}
        else if(a!=null){cropRegion=new Rect(a);b.set(CaptureRequest.SCALER_CROP_REGION,a);}
    }
    private void tapFocus(float x,float y){
        if(!ready||busy.get()||cam==null||meterLocked)return;
        Matrix inverse=new Matrix();float[] p={x,y};if(preview.getTransform(null).invert(inverse))inverse.mapPoints(p);
        if(fitPreview&&(aspect==0||rawMode)&&(p[0]<0||p[1]<0||p[0]>preview.getWidth()||p[1]>preview.getHeight()))return;
        final float u=Math.max(0,Math.min(1,p[0]/Math.max(1,preview.getWidth()))),v=Math.max(0,Math.min(1,p[1]/Math.max(1,preview.getHeight())));
        focusOverlay.show(x,y);
        cam.post(()->{
            if(!ready||capturePending||session==null||request==null||cropRegion==null)return;
            try{
                Integer afMax=characteristics.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF),aeMax=characteristics.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE);
                Integer sensor=characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION);
                float[] point=PreviewGeometry.sensorPoint(sensor==null?90:sensor,front,u,v);
                Rect crop=cropRegion;
                point=PreviewGeometry.cropPoint(point[0],point[1],crop.width(),crop.height(),previewSize.getWidth(),previewSize.getHeight());
                float sx=point[0],sy=point[1];
                int box=Math.max(1,Math.min(crop.width(),crop.height())/8);
                int left=Math.max(crop.left,Math.min(crop.right-box,crop.left+(int)(sx*crop.width())-box/2));
                int top=Math.max(crop.top,Math.min(crop.bottom-box,crop.top+(int)(sy*crop.height())-box/2));
                MeteringRectangle[] area={new MeteringRectangle(left,top,box,box,800)};
                boolean hasAf=afMax!=null&&afMax>0&&CameraLab.has(characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES),CaptureRequest.CONTROL_AF_MODE_AUTO);
                if(hasAf){request.set(CaptureRequest.CONTROL_AF_REGIONS,area);request.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_AUTO);request.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_START);}
                if(!manual&&aeMax!=null&&aeMax>0)request.set(CaptureRequest.CONTROL_AE_REGIONS,area);
                if(!hasAf&&(manual||aeMax==null||aeMax==0)){message("التركيز اليدوي غير مدعوم");return;}
                latestMeter=0;session.capture(request.build(),meterCallback,cam);request.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_IDLE);
                currentPreviewRequest=request.build();session.setRepeatingRequest(currentPreviewRequest,meterCallback,cam);
                tapActive=true;int token=++focusToken;cam.postDelayed(()->{
                    if(token!=focusToken||capturePending||meterLocked||session==null||request==null)return;
                    resetTapRegions();resetMetering();
                },1600);
            }catch(Exception e){message("تعذر ضبط التركيز");}
        });
    }
    private void toggleMeterLock(){
        if(!ready||busy.get()||cam==null)return;
        cam.post(()->{
            if(!ready||capturePending||request==null||session==null)return;
            if(meterLocked){resetTapRegions();resetMetering();message("تم إلغاء قفل القياس");return;}
            if(manual||flashMode!=CaptureRequest.CONTROL_AE_MODE_ON||!Boolean.TRUE.equals(characteristics.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE))){
                message("القفل غير متاح مع الفلاش أو التعريض اليدوي أو هذه العدسة");return;
            }
            Integer af=request.get(CaptureRequest.CONTROL_AF_MODE);
            boolean fixed=af==null||af==CaptureRequest.CONTROL_AF_MODE_OFF;
            if((!fixed&&(!tapActive||latestAf==null||latestAf!=CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED))||!aeConverged(latestAe)||latestMeterRequest!=currentPreviewRequest||SystemClock.elapsedRealtime()-latestMeter>=250){
                message("المس موضع التركيز وانتظر استقرار القياس ثم اضغط القفل");return;
            }
            try{
                request.set(CaptureRequest.CONTROL_AE_LOCK,true);currentPreviewRequest=request.build();
                session.setRepeatingRequest(currentPreviewRequest,meterCallback,cam);
                meterLocked=true;focusToken++;message("تم طلب قفل التعريض والتركيز؛ اضغط مجددًا للإلغاء");
            }catch(Exception e){resetTapRegions();resetMetering();message("تعذر قفل القياس");}
        });
    }
    private void resetTapRegions(){
        tapActive=false;meterLocked=false;if(request==null)return;
        try{
            if(Boolean.TRUE.equals(characteristics.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE)))request.set(CaptureRequest.CONTROL_AE_LOCK,false);
            Integer a=characteristics.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AF),e=characteristics.get(CameraCharacteristics.CONTROL_MAX_REGIONS_AE);
            if(a!=null&&a>0)request.set(CaptureRequest.CONTROL_AF_REGIONS,null);
            if(e!=null&&e>0)request.set(CaptureRequest.CONTROL_AE_REGIONS,null);
        }catch(Exception ignored){}
    }
    private void setZoom(float desired){
        if(!ready||busy.get())return;zoomRatio=Math.max(1,Math.min(zoomMax,desired));
        syncZoom();updateControls();Handler h=cam;if(h!=null){h.removeCallbacks(refreshTask);h.postDelayed(refreshTask,25);}
    }
    private void syncZoom(){
        if(zoom==null)return;
        zoom.setText(String.format(Locale.ROOT,"%.1f×",zoomRatio));
        if(zoomSlider!=null){int progress=zoomMax<=1?0:(int)Math.round(100*Math.log(Math.max(1,zoomRatio))/Math.log(zoomMax));zoomSlider.setProgress(Math.max(0,Math.min(100,progress)));}
    }
    private String aspectLabel(){return new String[]{"4:3","1:1","16:9","13:9"}[aspect];}
    private void showAspect(){
        if(!aspectButton.isEnabled())return;
        new AlertDialog.Builder(this,getResources().getIdentifier("CameraDialog","style",getPackageName())).setTitle("إطار الصورة")
            .setSingleChoiceItems(new String[]{"4:3 • كامل","1:1 • مربع","16:9 • عريض","13:9"},aspect,(d,i)->{
                aspect=i;aspectButton.setText(aspectLabel());getSharedPreferences("camera",MODE_PRIVATE).edit().putInt("aspect",aspect).apply();layoutFrame();d.dismiss();
            }).setNegativeButton("إغلاق",null).show();
    }
    private void layoutFrame(){
        if(stage==null||previewLayer==null||grid==null||focusOverlay==null)return;
        int availableW=stage.getWidth(),availableH=stage.getHeight()-dp(100);
        if(availableW<=0||availableH<=0)return;
        float ratio=videoMode?16f/9:com.adasa.core.AspectFrame.ratio(rawMode?0:aspect);
        if(availableW<stage.getHeight())ratio=1/ratio;
        int w=Math.min(availableW,Math.round(availableH*ratio)),h=Math.min(availableH,Math.round(w/ratio));
        for(View v:new View[]{previewLayer,grid,focusOverlay,analysisOverlay,levelGuide}){
            FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)v.getLayoutParams();
            if(lp.width!=w||lp.height!=h||lp.gravity!=Gravity.CENTER){lp.width=w;lp.height=h;lp.gravity=Gravity.CENTER;v.setLayoutParams(lp);}
        }
    }
    private void toggleEnhancement(){
        if(!enhancementButton.isEnabled())return;
        boolean next=!enhance;
        smartFrames=0;sharpening=1;
        if(nightEnabled||hdrMode)selectPhotoMode(next,false);else{enhance=next;updateModes();if(cam!=null)cam.post(refreshTask);}
        getSharedPreferences("camera",MODE_PRIVATE).edit().putBoolean("simpleEnhance",enhance).putInt("smartFramePolicy",0).putInt("sharpeningChoice",1).apply();
        message(enhance?"التحسين التلقائي مفعّل":"التحسين التلقائي متوقف");
    }
    private void triggerPhoto(){
        if(rawMode&&rawPrivacyBlocked){message("RAW معطل لعدم ضمان خصوصية الموقع");return;}
        if(videoMode){
            if(recording){cam.post(()->stopVideo(true));return;}
            if(ready&&!busy.get())startVideo();
            return;
        }
        if(timerPending||!ready||busy.get())return;
        if(timerSeconds<=0){takePhoto();return;}
        timerPending=true;int token=generation;countdown(timerSeconds,token);
    }
    private void startVideo(){
        if(!videoSupported||cam==null)return;stopVoice();
        if(getSystemService(PowerManager.class).getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE){message("الهاتف ساخن؛ انتظر انخفاض الحرارة قبل تسجيل الفيديو");return;}
        try{if(VideoLimits.fileLimit(VideoRecording.availableBytes())==0){message("مساحة التخزين غير كافية لتسجيل الفيديو");return;}}
        catch(RuntimeException e){message("تعذر فحص مساحة التخزين");return;}
        if(videoAudio&&checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},8);return;
        }
        if(!busy.compareAndSet(false,true))return;
        videoStarting=true;updateControls();message("جارٍ تجهيز الفيديو");
        int token=generation;int degrees=deviceDegrees;
        if(!cam.post(()->{
            try{
                if(!valid(token)||session==null||device==null||surface==null)throw new IllegalStateException();
                session.stopRepeating();session.close();session=null;ready=false;
                int fps=30;Range<Integer>[] fpsRanges=characteristics.get(CameraCharacteristics.CONTROL_AE_AVAILABLE_TARGET_FPS_RANGES);
                Range<Integer> selected=null;if(fpsRanges!=null)for(Range<Integer> r:fpsRanges)if(r.getUpper()<=30&&(selected==null||r.getUpper()>selected.getUpper()||(r.getUpper().equals(selected.getUpper())&&r.getLower()>selected.getLower())))selected=r;
                if(selected!=null)fps=selected.getUpper();
                int therm=getSystemService(PowerManager.class).getCurrentThermalStatus();
                if(therm>=PowerManager.THERMAL_STATUS_SEVERE)throw new IllegalStateException("thermal");
                Size[] sizes=characteristics.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP).getOutputSizes(MediaRecorder.class);
                VideoRecording.EncoderChoice choice=VideoRecording.chooseEncoder(sizes,fps,videoQuality,therm>=PowerManager.THERMAL_STATUS_MODERATE);
                if(choice==null)throw new IllegalStateException("no compatible AVC encoder");
                try{video=new VideoRecording(getApplicationContext(),choice.size(),fps,jpegOrientation(degrees),videoAudio,videoMinutes,choice.bitrate());}
                catch(java.io.IOException first){
                    VideoRecording.EncoderChoice fallback=VideoRecording.chooseEncoder(sizes,fps,0,true);
                    if(fallback==null||fallback.equals(choice))throw first;
                    video=new VideoRecording(getApplicationContext(),fallback.size(),fps,jpegOrientation(degrees),videoAudio,videoMinutes,fallback.bitrate());
                }
                VideoRecording current=video;
                video.onError(()->{if(valid(token)&&video==current)stopVideo(recording,"انقطع التسجيل");});
                video.onLimit(()->{if(valid(token)&&video==current)stopVideo(true,"تم بلوغ حد التسجيل");});
                Surface output=video.surface();CaptureRequest.Builder b=device.createCaptureRequest(CameraDevice.TEMPLATE_RECORD);
                b.addTarget(surface);b.addTarget(output);applyAuto(b);applyQuality(b,false);
                if(selected!=null)b.set(CaptureRequest.CONTROL_AE_TARGET_FPS_RANGE,selected);
                if(CameraLab.has(characteristics.get(CameraCharacteristics.CONTROL_AF_AVAILABLE_MODES),CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO))b.set(CaptureRequest.CONTROL_AF_MODE,CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_VIDEO);
                if(CameraLab.has(characteristics.get(CameraCharacteristics.CONTROL_AVAILABLE_VIDEO_STABILIZATION_MODES),CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON)){
                    current.stabilization="قيد التحقق";
                    b.set(CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE,CaptureRequest.CONTROL_VIDEO_STABILIZATION_MODE_ON);
                    if(CameraLab.has(characteristics.get(CameraCharacteristics.LENS_INFO_AVAILABLE_OPTICAL_STABILIZATION),CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF))b.set(CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE,CaptureRequest.LENS_OPTICAL_STABILIZATION_MODE_OFF);
                }
                device.createCaptureSession(Arrays.asList(surface,output),new CameraCaptureSession.StateCallback(){
                    public void onConfigured(CameraCaptureSession s){
                        if(!valid(token)||video==null||!videoStarting){s.close();return;}
                        try{session=s;s.setRepeatingRequest(b.build(),new CameraCaptureSession.CaptureCallback(){
                            @Override public void onCaptureCompleted(CameraCaptureSession session,CaptureRequest request,TotalCaptureResult result){
                                if(!"غير مدعوم".equals(current.stabilization)){
                                    Integer mode=result.get(CaptureResult.CONTROL_VIDEO_STABILIZATION_MODE);
                                    current.stabilization=mode==null?"غير مؤكد":mode==CaptureResult.CONTROL_VIDEO_STABILIZATION_MODE_ON?"تشغيل":"إيقاف";
                                }
                            }
                        },cam);video.start();recording=true;videoStarting=false;ready=true;message("● تسجيل الفيديو — اضغط للإيقاف");monitorVideo(token,video);}
                        catch(Exception e){stopVideo(false);}
                    }
                    public void onConfigureFailed(CameraCaptureSession s){s.close();if(valid(token))stopVideo(false);}
                },cam);
            }catch(Exception e){if(valid(token))stopVideo(false);}
        })){videoStarting=false;busy.set(false);message("تعذر بدء الفيديو");}
    }
    private Uri finishVideoFile(boolean publish){
        if(video==null)return null;
        Uri saved=video.finish(publish);
        if(saved!=null)lastVideoFile=video.savedSummary;
        return saved;
    }
    private void clearVideoInfo(){runOnUiThread(()->{if(videoInfo!=null&&!recording)videoInfo.setVisibility(View.GONE);});}
    private void monitorVideo(int token,VideoRecording current){
        if(!valid(token)||!recording||video!=current)return;
        long ms=current.elapsedMs(),bytes=current.bytes();
        try{
            if(getSystemService(PowerManager.class).getCurrentThermalStatus()>=PowerManager.THERMAL_STATUS_SEVERE){stopVideo(true,"تم إيقاف التسجيل لحماية الهاتف من الحرارة");return;}
            if(current.audioInterrupted()){stopVideo(true,"تم إيقاف التسجيل بسبب انقطاع الميكروفون");return;}
            if(VideoLimits.lowSpace(VideoRecording.availableBytes())){stopVideo(true,"التخزين منخفض");return;}
        }catch(RuntimeException e){stopVideo(true,"تعذر فحص التخزين");return;}
        if(ms>=current.maxDurationMs-1000||bytes>=current.maxBytes-4L*1024*1024){stopVideo(true,"تم بلوغ حد التسجيل");return;}
        String info=String.format(Locale.ROOT,"%02d:%02d · %s · هدف %d FPS · %.1f MB · %.1f Mbps · %s · تثبيت: %s",
            ms/60000,(ms/1000)%60,current.size,current.fps,bytes/1048576.0,current.bitrate/1e6,videoAudio?"صوت":"صامت",current.stabilization);
        runOnUiThread(()->{if(valid(token)&&recording){videoInfo.setText(info);videoInfo.setVisibility(View.VISIBLE);}});
        cam.postDelayed(()->monitorVideo(token,current),500);
    }
    private void stopVideo(boolean publish){stopVideo(publish,"");}
    private void stopVideo(boolean publish,String reason){
        if(!recording&&!videoStarting&&video==null)return;
        ready=false;boolean wasRecording=recording;recording=false;videoStarting=false;
        if(session!=null){try{session.stopRepeating();}catch(Exception ignored){}session.close();session=null;}
        Uri saved=finishVideoFile(publish&&wasRecording);video=null;busy.set(false);
        clearVideoInfo();
        String result=saved!=null?"تم حفظ الفيديو في المعرض":"تعذر حفظ الفيديو أو تم إلغاء التسجيل";
        message(reason.isEmpty()?result:reason+" — "+result);
        runOnUiThread(()->{if(active&&!isDestroyed()){restart();Toast.makeText(this,reason.isEmpty()?result:reason+" — "+result,Toast.LENGTH_LONG).show();}});
    }
    private void countdown(int remaining,int token){
        if(!timerPending||!valid(token)){timerPending=false;updateControls();return;}
        if(remaining==0){timerPending=false;takePhoto();return;}
        message("التقاط بعد "+remaining+" ث");
        shutter.postDelayed(()->countdown(remaining-1,token),1000);
    }
    private void updateExposureLabel(){exposureLabel.setText(String.format(Locale.ROOT,"EV %+.1f",exposureIndex*exposureStep));if(exposure!=null){exposure.setContentDescription("تعويض التعريض");if(Build.VERSION.SDK_INT>=30)exposure.setStateDescription(exposureLabel.getText());}}
    private void updateFlashLabel(){flash.setText(flashMode==CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH?"فلاش آلي":flashMode==CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH?"فلاش ✓":"فلاش ×");}
    private void changeFlash(){
        if(!ready||busy.get()||cam==null||nightEnabled||hdrMode||manual)return;
        if(flashMode==CaptureRequest.CONTROL_AE_MODE_ON&&autoFlash)flashMode=CaptureRequest.CONTROL_AE_MODE_ON_AUTO_FLASH;
        else if(flashMode!=CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH&&forcedFlash)flashMode=CaptureRequest.CONTROL_AE_MODE_ON_ALWAYS_FLASH;
        else flashMode=CaptureRequest.CONTROL_AE_MODE_ON;
        updateFlashLabel();cam.post(this::refreshPreview);
    }
    private void refreshPreview(){
        if(!ready||capturePending||session==null||request==null)return;
        try{latestMeter=0;if(tapActive||meterLocked){resetTapRegions();focusToken++;}applyAuto(request);currentPreviewRequest=request.build();session.setRepeatingRequest(currentPreviewRequest,meterCallback,cam);}
        catch(Exception e){message("تعذر ضبط الكاميرا");}
    }
    private void takePhoto(){
        if(!ready||cam==null||pendingSaves.get()>=QUEUE_LIMIT||!busy.compareAndSet(false,true))return;
        long pressed=SystemClock.elapsedRealtime();
        pendingSaves.incrementAndGet();captureSlot=true;
        updateControls();message("التقاط…");int token=generation;
        shotAspect=aspect;shotEnhance=enhance;shotMetricProfile=metricMode();shotProfile=profile;shotKeepOriginal=true;shotStrength=filterStrength;shotSharpening=sharpening;shotLut=true;CaptureTiming.Mode requestedMode=effectiveCaptureMode();boolean requestNight=nightEnabled;int degrees=deviceDegrees;
        if(haptics)shutter.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY);
        if(!cam.post(()->{
            try{
                if(!valid(token)||session==null||device==null)throw new IllegalStateException();
                long shot=++shotToken;capturePending=true;awaitingImage=false;shotPhase=0;sawPrecapture=false;
                smartJpegs.clear();shotSmartBurst=false;smartFallback="";
                shotSmartCount=com.adasa.core.CaptureTiming.smartFrameCount(smartFrames,requestedMode,latestIso,latestExposureNs);
                shotSmartRequested=shotEnhance&&!requestNight&&!hdrMode&&!rawMode&&!shotProfile.requestsHdr()&&!shotProfile.requestsNight()&&shotSmartCount>1;
                shotStart=pressed;shotSubmitted=0;shotStartedCallback=0;firstFrame=null;thirdCandidate=null;frameMetadata.clear();firstTimestamp=0;hdrSecond=null;hdrExposures.clear();shotHdrRatio=0;rawFrame=null;rawResult=null;needsMeterReset=false;
                shotNight=requestNight&&!rawMode&&!manual&&burstSupported&&hasNightMemory()&&flashMode==CaptureRequest.CONTROL_AE_MODE_ON&&getSystemService(PowerManager.class).getCurrentThermalStatus()<PowerManager.THERMAL_STATUS_SEVERE;
                shotHdr=hdrMode&&manualSupported&&burstSupported&&timeRange!=null&&isoRange!=null&&hasNightMemory()&&latestExposureNs>0&&latestIso>0&&getSystemService(PowerManager.class).getCurrentThermalStatus()<PowerManager.THERMAL_STATUS_SEVERE;
                shotMode=requestNight||hdrMode||rawMode?CaptureTiming.Mode.QUALITY:requestedMode;
                shotFast=shotMode==CaptureTiming.Mode.FAST;
                nightFrames=shotNight&&hasThirdFrameMemory()?3:2;
                shotOrientation=jpegOrientation(degrees);
                Integer afMode=request.get(CaptureRequest.CONTROL_AF_MODE);
                boolean fixed=afMode==null||afMode==CaptureRequest.CONTROL_AF_MODE_OFF;
                boolean afReady=fixed||(latestAf!=null&&(latestAf==CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED||latestAf==CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED));
                if(afMode!=null&&afMode==CaptureRequest.CONTROL_AF_MODE_AUTO&&latestAf!=null&&latestAf==CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED)afReady=true;
                boolean aeReady=manual||latestAe!=null&&(latestAe==CaptureResult.CONTROL_AE_STATE_CONVERGED||latestAe==CaptureResult.CONTROL_AE_STATE_LOCKED);
                boolean fresh=latestMeterRequest==currentPreviewRequest&&SystemClock.elapsedRealtime()-latestMeter<250;
                if(meterLocked||manual&&afReady||CaptureTiming.fastPath(fresh,afReady,aeReady,flashMode==CaptureRequest.CONTROL_AE_MODE_ON,shotFast&&!tapActive)){submitStill();}
                else {
                Integer af=request.get(CaptureRequest.CONTROL_AF_MODE);
                if(af!=null&&(af==CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE||af==CaptureRequest.CONTROL_AF_MODE_AUTO)){
                    needsMeterReset=true;request.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_START);
                    session.capture(request.build(),meterCallback,cam);
                    request.set(CaptureRequest.CONTROL_AF_TRIGGER,CaptureRequest.CONTROL_AF_TRIGGER_IDLE);
                }else{beginMetering(latestAe);}}
                cam.postDelayed(()->{if(valid(token)&&shot==shotToken&&capturePending&&!awaitingImage)submitStill();},CaptureTiming.meterTimeout(tapActive?CaptureTiming.Mode.QUALITY:shotMode,flashMode==CaptureRequest.CONTROL_AE_MODE_ON));
                cam.postDelayed(()->{if(valid(token)&&shot==shotToken&&capturePending){ready=false;if(firstFrame!=null)completeFrames(firstFrame,null);else abortShot("انتهت مهلة التصوير");runOnUiThread(()->restart());}},CaptureTiming.SHOT_TIMEOUT_MS);
            }catch(Exception e){abortShot("تعذر التقاط الصورة");}
        })){releaseCapture();message("الكاميرا غير متاحة");}
    }
    private boolean hasNightMemory(){
        if(jpegSize==null)return false;Runtime r=Runtime.getRuntime();
        long pixels=(long)jpegSize.getWidth()*jpegSize.getHeight();
        return r.maxMemory()-(r.totalMemory()-r.freeMemory())>pixels*8+32_000_000L;
    }
    private boolean hasThirdFrameMemory(){
        if(jpegSize==null||pendingSaves.get()>1)return false;
        Runtime r=Runtime.getRuntime();long pixels=(long)jpegSize.getWidth()*jpegSize.getHeight();
        return r.maxMemory()-(r.totalMemory()-r.freeMemory())>pixels*10+48_000_000L;
    }
    private void advanceCapture(TotalCaptureResult result){
        Integer af=result.get(CaptureResult.CONTROL_AF_STATE),ae=result.get(CaptureResult.CONTROL_AE_STATE);
        long elapsed=SystemClock.elapsedRealtime()-shotStart;
        if(shotPhase==0&&CaptureTiming.focusReady(tapActive?CaptureTiming.Mode.QUALITY:shotMode,af!=null,af!=null&&(af==CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED||af==CaptureResult.CONTROL_AF_STATE_NOT_FOCUSED_LOCKED),elapsed)){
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
        if(manual){submitStill();return;}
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
        // A fallback or failed AF lock is not evidence of a sharp photo.
        // Count only AF confirmation at submission; visual blur needs device samples.
        Integer afMode=request==null?null:request.get(CaptureRequest.CONTROL_AF_MODE);
        if(afMode!=null&&afMode!=CaptureRequest.CONTROL_AF_MODE_OFF){
            String key=shotMetricProfile;
            afSamples.computeIfAbsent(key,k->new AtomicInteger()).incrementAndGet();
            boolean fresh=SystemClock.elapsedRealtime()-latestMeter<250;
            boolean locked=latestAf!=null&&(latestAf==CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED||latestAf==CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED);
            if(!fresh||!locked)afUnconfirmed.computeIfAbsent(key,k->new AtomicInteger()).incrementAndGet();
        }
        try{
            int token=generation;long shot=shotToken;
            CaptureRequest.Builder b=device.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
            b.addTarget(reader.getSurface());
            applyAuto(b);applyQuality(b,true);
            if(meterLocked)b.set(CaptureRequest.CONTROL_AE_LOCK,true);
            {
                Integer meteringAf=request.get(CaptureRequest.CONTROL_AF_MODE);
                if(meteringAf!=null)b.set(CaptureRequest.CONTROL_AF_MODE,meteringAf);
            }
            shotZslRequested=false;
            if(characteristics.getAvailableCaptureRequestKeys()!=null&&characteristics.getAvailableCaptureRequestKeys().contains(CaptureRequest.CONTROL_ENABLE_ZSL)){
                shotZslRequested=shotFast&&!rawMode&&!manual&&!tapActive&&!meterLocked&&flashMode==CaptureRequest.CONTROL_AE_MODE_ON;
                b.set(CaptureRequest.CONTROL_ENABLE_ZSL,shotZslRequested);
            }
            MeteringRectangle[] afArea=request.get(CaptureRequest.CONTROL_AF_REGIONS),aeArea=request.get(CaptureRequest.CONTROL_AE_REGIONS);
            if(afArea!=null)b.set(CaptureRequest.CONTROL_AF_REGIONS,afArea);
            if(aeArea!=null)b.set(CaptureRequest.CONTROL_AE_REGIONS,aeArea);
            if(!rawMode){b.set(CaptureRequest.JPEG_ORIENTATION,shotOrientation);b.set(CaptureRequest.JPEG_QUALITY,(byte)(shotFast?93:96));}
            awaitingImage=true;message("التقاط الصورة…");
            CameraCaptureSession.CaptureCallback callback=new CameraCaptureSession.CaptureCallback(){
                @Override public void onCaptureStarted(CameraCaptureSession s,CaptureRequest q,long timestamp,long frameNumber){
                    if(valid(token)&&shot==shotToken&&awaitingImage&&shotStartedCallback==0){
                        shotStartedCallback=SystemClock.elapsedRealtime();
                        if(shutterSoundEnabled)runOnUiThread(()->{if(!isDestroyed()){try{prepareShutterSound();if(shutterSound!=null)shutterSound.play(MediaActionSound.SHUTTER_CLICK);}catch(RuntimeException ignored){}}});
                    }
                }
                @Override public void onCaptureCompleted(CameraCaptureSession s,CaptureRequest q,TotalCaptureResult result){
                    if(!valid(token)||shot!=shotToken||!awaitingImage)return;
                    if(rawMode){rawResult=result;finishRaw();}
                    else {
                        Long actualTs=result.get(CaptureResult.SENSOR_TIMESTAMP);
                        if(actualTs!=null)frameMetadata.put(actualTs,CaptureMetadata.from(result));
                        if(shotSmartBurst)finishSmartBurst();
                    }
                    if(!rawMode&&shotHdr){Long ts=result.get(CaptureResult.SENSOR_TIMESTAMP),exp=result.get(CaptureResult.SENSOR_EXPOSURE_TIME);Integer iso=result.get(CaptureResult.SENSOR_SENSITIVITY);
                        if(ts!=null&&exp!=null&&iso!=null&&exp>0&&iso>0){hdrExposures.put(ts,(double)exp*iso);finishHdr();}
                    }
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
            if(shotHdr){
                long base=timeRange.clamp(latestExposureNs),shortExp=timeRange.clamp(base/4);
                int sensitivity=isoRange.clamp(latestIso);
                if(base/(double)shortExp<1.4){shotHdr=false;session.capture(built,callback,cam);}
                else{
                    b.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_OFF);
                    b.set(CaptureRequest.SENSOR_SENSITIVITY,sensitivity);b.set(CaptureRequest.SENSOR_EXPOSURE_TIME,base);
                    Long maxFrame=characteristics.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION);
                    long frameDuration=Math.max(base,33_333_333L);b.set(CaptureRequest.SENSOR_FRAME_DURATION,maxFrame==null?frameDuration:Math.min(maxFrame,frameDuration));
                    if(Boolean.TRUE.equals(characteristics.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE)))b.set(CaptureRequest.CONTROL_AWB_LOCK,true);
                    CaptureRequest baseRequest=b.build();b.set(CaptureRequest.SENSOR_EXPOSURE_TIME,shortExp);
                    session.captureBurst(Arrays.asList(baseRequest,b.build()),callback,cam);
                    cam.postDelayed(()->{if(valid(token)&&shot==shotToken&&awaitingImage&&firstFrame!=null){ready=false;completeFrames(firstFrame,null);runOnUiThread(()->restart());}},3500);
                }
            }else if(shotSmartRequested&&smartBurstReady(afMode)){
                long exposure=timeRange.clamp(latestExposureNs);
                b.set(CaptureRequest.CONTROL_AE_LOCK,false);b.set(CaptureRequest.CONTROL_AE_MODE,CaptureRequest.CONTROL_AE_MODE_OFF);
                b.set(CaptureRequest.SENSOR_SENSITIVITY,isoRange.clamp(latestIso));b.set(CaptureRequest.SENSOR_EXPOSURE_TIME,exposure);
                Long maxFrame=characteristics.get(CameraCharacteristics.SENSOR_INFO_MAX_FRAME_DURATION);
                long duration=Math.max(exposure,33_333_333L);b.set(CaptureRequest.SENSOR_FRAME_DURATION,maxFrame==null?duration:Math.min(duration,maxFrame));
                if(Boolean.TRUE.equals(characteristics.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE)))b.set(CaptureRequest.CONTROL_AWB_LOCK,true);
                built=b.build();shotSmartBurst=true;session.captureBurst(Collections.nCopies(shotSmartCount,built),callback,cam);
                cam.postDelayed(()->{if(valid(token)&&shot==shotToken&&awaitingImage&&firstFrame!=null){ready=false;smartFallback="انتهت مهلة الإطارات";completeFrames(firstFrame,null);runOnUiThread(()->restart());}},3500);
            }else if(shotNight){
                if(Boolean.TRUE.equals(characteristics.get(CameraCharacteristics.CONTROL_AE_LOCK_AVAILABLE)))b.set(CaptureRequest.CONTROL_AE_LOCK,true);
                if(Boolean.TRUE.equals(characteristics.get(CameraCharacteristics.CONTROL_AWB_LOCK_AVAILABLE)))b.set(CaptureRequest.CONTROL_AWB_LOCK,true);
                if(CameraLab.has(characteristics.get(CameraCharacteristics.NOISE_REDUCTION_AVAILABLE_NOISE_REDUCTION_MODES),CaptureRequest.NOISE_REDUCTION_MODE_FAST))b.set(CaptureRequest.NOISE_REDUCTION_MODE,CaptureRequest.NOISE_REDUCTION_MODE_FAST);
                built=b.build();session.captureBurst(nightFrames==3?Arrays.asList(built,built,built):Arrays.asList(built,built),callback,cam);
                cam.postDelayed(()->{if(valid(token)&&shot==shotToken&&awaitingImage&&firstFrame!=null){ready=false;completeFrames(firstFrame,null);runOnUiThread(()->restart());}},3000);
            }else {if(shotSmartRequested)smartFallback="لم تتوفر الذاكرة أو ثبات AF/AE أو دعم التعريض الثابت";session.capture(built,callback,cam);}
        }catch(Exception e){ready=false;abortShot("تعذر التقاط الصورة");runOnUiThread(()->restart());}
    }
    private boolean smartBurstReady(Integer afMode){
        boolean afStable=afMode==null||afMode==CaptureRequest.CONTROL_AF_MODE_OFF||latestAf!=null&&(latestAf==CaptureResult.CONTROL_AF_STATE_FOCUSED_LOCKED||latestAf==CaptureResult.CONTROL_AF_STATE_PASSIVE_FOCUSED);
        if(!afStable||!aeConverged(latestAe)||SystemClock.elapsedRealtime()-latestMeter>=250||manual||!manualSupported||!burstSupported||isoRange==null||timeRange==null||latestIso<=0||latestExposureNs<=0||flashMode!=CaptureRequest.CONTROL_AE_MODE_ON||pendingSaves.get()>1||jpegSize==null)return false;
        long count=(long)jpegSize.getWidth()*jpegSize.getHeight();
        return PhotoStore.thermalAllows(this)&&PhotoStore.hasBudget(this,count,shotSmartCount);
    }
    private void finishSmartBurst(){
        if(!awaitingImage||smartJpegs.size()!=shotSmartCount||!frameMetadata.keySet().containsAll(smartJpegs.keySet()))return;
        completeFrames(firstFrame,null);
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
    private void abortShot(String s){shotSmartBurst=false;shotSmartRequested=false;if(meterLocked)resetTapRegions();capturePending=false;awaitingImage=false;firstFrame=null;hdrSecond=null;thirdCandidate=null;smartJpegs.clear();frameMetadata.clear();hdrExposures.clear();rawFrame=null;rawResult=null;releaseCapture();resetMetering();message(s);}
    private void receiveRaw(ImageReader reader,int token){
        try(Image image=reader.acquireNextImage()){
            if(image==null||!valid(token)||!awaitingImage||!rawMode)return;
            Runtime rt=Runtime.getRuntime();if(rt.maxMemory()-(rt.totalMemory()-rt.freeMemory())<(long)image.getWidth()*image.getHeight()*2+24_000_000L)throw new IllegalStateException("low memory");
            rawFrame=RawCapture.copy(image);finishRaw();
        }catch(Exception|OutOfMemoryError e){if(valid(token)){abortShot("تعذر قراءة RAW");runOnUiThread(()->restart());}}
    }
    private void finishRaw(){
        if(rawFrame==null||rawResult==null||!awaitingImage)return;
        Long timestamp=rawResult.get(CaptureResult.SENSOR_TIMESTAMP);
        if(timestamp==null||timestamp!=rawFrame.timestamp()){abortShot("لا يتطابق إطار RAW مع بيانات الحساس");return;}
        RawCapture.Frame frame=rawFrame;TotalCaptureResult result=rawResult;CaptureMetadata actual=CaptureMetadata.from(result);String sampleProfile=shotMetricProfile;float ev=exposureIndex*exposureStep;float shotZoom=zoomRatio;CameraCharacteristics info=characteristics;int rotation=shotOrientation;
        rawFrame=null;rawResult=null;awaitingImage=false;capturePending=false;
        if(!meterLocked&&(needsMeterReset||tapActive)){resetTapRegions();resetMetering();}
        long captured=SystemClock.elapsedRealtime();lastCaptureMs=captured-shotStart;captureTimes.add(lastCaptureMs);measure(sampleProfile+"/capture",lastCaptureMs);
        lastMeterMs=shotSubmitted-shotStart;lastJpegMs=captured-shotSubmitted;lastShutterMs=shotStartedCallback>0?shotStartedCallback-shotStart:-1;if(lastShutterMs>=0)measure(sampleProfile+"/start",lastShutterMs);
        captureSlot=false;busy.set(false);message("جارٍ حفظ DNG");
        try{processor.execute(()->{
            long processingStart=SystemClock.elapsedRealtime();lastQueueMs=processingStart-captured;
            String state;boolean savedOk=false;try{if(rawPrivacyBlocked)throw new RawCapture.LocationUnverified();Uri saved=RawCapture.save(getApplicationContext(),info,result,frame,rotation);state="تم حفظ RAW/DNG في المعرض";savedOk=true;
                try{String rawSize="حجم غير متاح";try(android.database.Cursor row=getContentResolver().query(saved,new String[]{MediaStore.Images.Media.SIZE},null,null,null)){if(row!=null&&row.moveToFirst())rawSize=row.getLong(0)+" bytes";}catch(Exception ignored){}
                logCapture(CaptureMetadata.describe(null,actual,sampleProfile,ev,shotZoom,0,0)+" / "+frame.size()+" / "+rawSize+" / "+state);}catch(Exception|OutOfMemoryError ignored){}}
            catch(RawCapture.LocationUnverified e){
                rawPrivacyBlocked=true;getSharedPreferences("camera",MODE_PRIVATE).edit().putBoolean("rawPrivacyBlocked",true).apply();
                state="تعطّل RAW: الموقع موجود أو لم يمكن التحقق من خلو الملف";
                runOnUiThread(()->{if(!isDestroyed()){rawSupported=false;if(rawMode){rawMode=false;updateModes();restart();}else updateModes();}});
            }
            catch(Exception|OutOfMemoryError e){state="تعذر حفظ DNG";}
            finally{long finished=SystemClock.elapsedRealtime();lastSaveMs=finished-captured;lastProcessingMs=finished-processingStart;if(savedOk){measure(sampleProfile+"/save",lastSaveMs);measure(sampleProfile+"/processing",lastProcessingMs);measure(sampleProfile+"/queue",processingStart-captured);saveTimes.add(lastSaveMs);}pendingSaves.decrementAndGet();}
            message(state);
        });}catch(RejectedExecutionException e){pendingSaves.decrementAndGet();message("تعذر بدء الحفظ");}
    }
    private void receive(ImageReader r,int token){
        byte[] bytes;long timestamp;
        try(Image image=r.acquireNextImage()){
            if(image==null||!valid(token)||!awaitingImage)return;
            timestamp=image.getTimestamp();java.nio.ByteBuffer b=image.getPlanes()[0].getBuffer();bytes=new byte[b.remaining()];b.get(bytes);
        }catch(Exception|OutOfMemoryError e){if(valid(token)){if(firstFrame!=null){ready=false;completeFrames(firstFrame,null);runOnUiThread(()->restart());}else abortShot("تعذر قراءة الصورة");}return;}
        if(shotSmartBurst){
            if(firstFrame==null){firstFrame=bytes;firstTimestamp=timestamp;}
            if(smartJpegs.size()<shotSmartCount)smartJpegs.put(timestamp,bytes);
            message("التقاط "+smartJpegs.size()+" من "+shotSmartCount+"…");finishSmartBurst();return;
        }
        if(shotHdr){
            if(firstFrame==null){firstFrame=bytes;firstTimestamp=timestamp;hdrFirstTs=timestamp;message("التقاط تعريض ثانٍ…");}
            else if(hdrSecond==null){hdrSecond=bytes;hdrSecondTs=timestamp;}
            finishHdr();return;
        }
        if(shotNight&&firstFrame==null){firstFrame=bytes;firstTimestamp=timestamp;message("التقاط إطار ثانٍ…");return;}
        if(shotNight&&nightFrames==3&&thirdCandidate==null){thirdCandidate=bytes;message("التقاط إطار ثالث…");return;}
        if(firstFrame==null)firstTimestamp=timestamp;
        completeFrames(firstFrame==null?bytes:firstFrame,firstFrame==null?null:bytes);
    }
    private void finishHdr(){
        if(firstFrame==null||hdrSecond==null)return;
        Double base=hdrExposures.get(hdrFirstTs),shortFrame=hdrExposures.get(hdrSecondTs);
        if(base==null||shortFrame==null)return;
        shotHdrRatio=base/shortFrame;
        if(!Double.isFinite(shotHdrRatio)||shotHdrRatio<1.4||shotHdrRatio>8){shotHdrRatio=0;completeFrames(firstFrame,null);}
        else completeFrames(firstFrame,hdrSecond);
    }
    private void completeFrames(byte[] bytes,byte[] second){
        long captured=SystemClock.elapsedRealtime();
        byte[] extraCandidate=thirdCandidate;thirdCandidate=null;
        List<SmartBurstStore.Frame> burst=new ArrayList<>(4);
        if(shotSmartBurst)for(var entry:smartJpegs.entrySet())burst.add(new SmartBurstStore.Frame(entry.getValue(),frameMetadata.get(entry.getKey())));
        smartJpegs.clear();
        final String fallback=shotProfile.requestsHdr()&&(second==null||shotHdrRatio<=0)?"Smart HDR: تعذّر التعريض المزدوج، تحسين بإطار واحد":
            shotProfile.requestsNight()&&second==null?"Night AI: تعذّر الدمج الليلي، تحسين بإطار واحد":
            shotSmartRequested?(burst.size()==shotSmartCount?"":smartFallback.isEmpty()?"لم تكتمل الإطارات":smartFallback):"";
        shotSmartBurst=false;shotSmartRequested=false;
        CaptureMetadata actual=frameMetadata.get(firstTimestamp);
        boolean burstRisk=frameMetadata.values().stream().anyMatch(m->com.adasa.core.PhotoPipeline.sharpeningRisk(m.iso()==null?0:m.iso(),m.exposureNs()==null?0:m.exposureNs(),zoomRatio));
        String frameDetails=frameMetadata.size()>1?new java.util.TreeMap<>(frameMetadata).values().toString():"";
        frameMetadata.clear();
        awaitingImage=false;capturePending=false;firstFrame=null;hdrSecond=null;hdrExposures.clear();boolean tapRegion=tapActive;if(!meterLocked&&(needsMeterReset||tapRegion)){resetTapRegions();resetMetering();}
        int outputAspect=shotAspect;boolean useEnhancer=shotEnhance;ImageProfile useProfile=shotProfile;boolean preserve=shotKeepOriginal;int strength=shotStrength,sharp=shotSharpening;boolean zslRequested=shotZslRequested;boolean useLut=shotLut;float shotZoom=zoomRatio;String mode=shotMetricProfile;float ev=exposureIndex*exposureStep;double hdrRatio=shotHdrRatio;long started=shotStart;String sampleProfile=shotMetricProfile;
        lastCaptureMs=captured-started;captureTimes.add(lastCaptureMs);measure(sampleProfile+"/capture",lastCaptureMs);
        lastMeterMs=shotSubmitted>0?shotSubmitted-started:0;
        lastShutterMs=shotStartedCallback>0?shotStartedCallback-started:-1;
        lastJpegMs=shotSubmitted>0?captured-shotSubmitted:0;
        if(lastShutterMs>=0)measure(sampleProfile+"/start",lastShutterMs);
        // Transfer reservation to the save worker. Shutter is free as soon as the JPEG is copied.
        captureSlot=false;busy.set(false);message("جارٍ الحفظ في الخلفية");
        try{processor.execute(()->{
            long processingStart=SystemClock.elapsedRealtime();lastQueueMs=processingStart-captured;
            String result;boolean savedOk=false;
            try{
                PhotoStore.Result saved=!burst.isEmpty()?SmartBurstStore.save(getApplicationContext(),burst,useProfile,strength,sharp,shotZoom,u->remember(u,u)):
                    PhotoStore.save(getApplicationContext(),bytes,second,extraCandidate,useEnhancer,useProfile,strength,sharp,preserve,hdrRatio,actual,shotZoom,burstRisk,useLut,u->{remember(u,u);});
                if(burst.isEmpty()&&!fallback.isEmpty())saved=new PhotoStore.Result(saved.original(),saved.improved(),"حُفظ إطار واحد؛ "+fallback+" — "+saved.status());
                Uri finalUri=saved.improved()!=null?saved.improved():saved.original();
                if(outputAspect!=0){try{Uri cropped=PhotoEditor.export(getApplicationContext(),finalUri,false,ImageProfile.NONE,0,0,0,0,outputAspect);if(cropped!=null){finalUri=cropped;saved=new PhotoStore.Result(saved.original(),cropped,saved.status()+"؛ قص الإطار");}}catch(Exception|OutOfMemoryError cropFailure){saved=new PhotoStore.Result(saved.original(),saved.improved(),saved.status()+"؛ لم يتاح قص الإطار");}}
                remember(saved.original(),finalUri);PhotoRecipes.remember(getApplicationContext(),saved.original(),saved.improved(),useProfile,strength,useEnhancer,sharp,hdrRatio);
                try(android.database.Cursor metadata=getContentResolver().query(finalUri,new String[]{MediaStore.Images.Media.WIDTH,MediaStore.Images.Media.HEIGHT,MediaStore.Images.Media.SIZE},null,null,null)){
                    if(metadata!=null&&metadata.moveToFirst())lastPhotoFile=metadata.getInt(0)+"×"+metadata.getInt(1)+" / "+metadata.getLong(2)+" bytes";else lastPhotoFile="غير متاح";
                }catch(Exception ignored){lastPhotoFile="غير متاح";}
                result=saved.status();savedOk=true;
                try{
                    String details=CaptureMetadata.describe(bytes,actual,mode,ev,shotZoom,strength,sharp)+(burst.isEmpty()?"":" / إعدادات أول إطار (المرجع يختار لاحقًا)");
                    logCapture(details+" / ZSL requested: "+zslRequested+" / "+lastPhotoFile+" / "+CaptureMetadata.edgeSummary(bytes)+" / "+saved.status()+(frameDetails.isEmpty()?"":" / بيانات إطارات الالتقاط: "+frameDetails));
                    if(CaptureMetadata.motionRisk(bytes,actual,shotZoom))result+="؛ انتبه لاحتمال اهتزاز اليد";
                }catch(Exception|OutOfMemoryError ignored){}
            }catch(Exception|OutOfMemoryError e){result="تعذر حفظ الصورة؛ تحقق من المساحة";}
            finally{long finished=SystemClock.elapsedRealtime();lastSaveMs=finished-captured;lastProcessingMs=finished-processingStart;if(savedOk){measure(sampleProfile+"/save",lastSaveMs);measure(sampleProfile+"/processing",lastProcessingMs);measure(sampleProfile+"/queue",processingStart-captured);saveTimes.add(lastSaveMs);}pendingSaves.decrementAndGet();}
            String finalResult=result;runOnUiThread(()->{if(!isDestroyed()){if(!busy.get()&&ready){status.setVisibility(View.VISIBLE);status.setText(finalResult.startsWith("تعذر")?finalResult:finalResult.contains("لم يتاح قص")?"تم الحفظ • تعذر قص الإطار":finalResult.contains("اهتزاز")?"تم الحفظ • احتمال اهتزاز":finalResult.contains("حُفظ إطار واحد")||finalResult.contains("حُفظ الأصل؛")?"تم الحفظ • الأصل محفوظ":"تم الحفظ");status.postDelayed(()->{if(status.getText().toString().startsWith("تم الحفظ"))status.setVisibility(View.INVISIBLE);},1400);}updateControls();}});
        });}catch(RejectedExecutionException e){pendingSaves.decrementAndGet();message("تعذر بدء الحفظ");}
    }
    /** Local bounded audit of capture settings, no paths, location or image bytes. Save worker only. */
    private void logCapture(String details){
        try{
            lastCaptureDetails=details;SharedPreferences prefs=getSharedPreferences("camera",MODE_PRIVATE);
            org.json.JSONArray old;
            try{old=new org.json.JSONArray(prefs.getString("captureHistory","[]"));}catch(Exception e){old=new org.json.JSONArray();}
            org.json.JSONArray recent=new org.json.JSONArray();
            for(int i=Math.max(0,old.length()-19);i<old.length();i++)recent.put(old.optString(i));
            recent.put(details);prefs.edit().putString("lastCaptureDetails",details).putString("captureHistory",recent.toString()).apply();
        }catch(Exception ignored){}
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
        Matrix m=new Matrix();
        Integer sensor=characteristics==null?null:characteristics.get(CameraCharacteristics.SENSOR_ORIENTATION);
        int displayDegrees=rotation*90;
        float[] scale=PreviewGeometry.scale(sensor==null?90:sensor,displayDegrees,previewSize.getWidth(),previewSize.getHeight(),(int)w,(int)h,fitPreview&&(aspect==0||rawMode));
        m.setScale(scale[0],scale[1],w/2,h/2);
        // TextureView compensates sensor orientation. Rotate the scaled preview for display.
        m.postRotate(-displayDegrees,w/2,h/2);
        preview.setTransform(m);
    }
    private static Size chooseJpeg(StreamConfigurationMap map,boolean fast){Size[] sizes=map.getOutputSizes(ImageFormat.JPEG);long pixelLimit=fast?8_000_000:13_000_000;if(sizes==null||sizes.length==0)throw new IllegalStateException();Size best=null;for(Size s:sizes){if(s==null||s.getWidth()<=0||s.getHeight()<=0)continue;long pixels=(long)s.getWidth()*s.getHeight();if(pixels<=pixelLimit&&(best==null||pixels>(long)best.getWidth()*best.getHeight()))best=s;}if(best!=null&&fast){
        Size preferred=best;long max=(long)best.getWidth()*best.getHeight();
        for(Size candidate:sizes){if(candidate==null||candidate.getWidth()<=0||candidate.getHeight()<=0)continue;long pixels=(long)candidate.getWidth()*candidate.getHeight();
            if(pixels>=max*0.75&&pixels<=pixelLimit&&map.getOutputStallDuration(ImageFormat.JPEG,candidate)<map.getOutputStallDuration(ImageFormat.JPEG,preferred))preferred=candidate;
        }return preferred;
    }if(best!=null)return best;return Arrays.stream(sizes).filter(s->s!=null&&s.getWidth()>0&&s.getHeight()>0).min(Comparator.comparingLong(s->(long)s.getWidth()*s.getHeight())).orElseThrow();}
    private static Size choosePreview(Size[] sizes,Size jpeg){if(sizes==null||sizes.length==0)throw new IllegalStateException();double ratio=(double)jpeg.getWidth()/jpeg.getHeight();return Arrays.stream(sizes).filter(s->s!=null&&s.getWidth()>0&&s.getHeight()>0).min(Comparator.comparingDouble(s->Math.abs((double)s.getWidth()/s.getHeight()-ratio)*100+Math.abs((long)s.getWidth()*s.getHeight()-960L*720)/1000000.0+(Math.max(s.getWidth(),s.getHeight())>1280?20:0))).orElseThrow();}
    private void fail(String s){int token=generation;cameraAttempt++;ready=false;closeResources();runOnUiThread(()->{if(generation==token&&!ready){openingRequested=false;message(s+" — اضغط لإعادة المحاولة");}});}
    private void message(String s){runOnUiThread(()->{if(!isDestroyed()){status.setVisibility(View.VISIBLE);status.setText(s);updateControls();if(ready&&"جاهز للتصوير".equals(s))status.postDelayed(()->{if(ready&&"جاهز للتصوير".contentEquals(status.getText()))status.setVisibility(View.INVISIBLE);},1300);}});}
    private void selectPhotoMode(boolean improved,boolean lowLight){
        if(busy.get()||timerPending||recording||videoStarting)return;boolean restartNeeded=rawMode;clearIncompatiblePreset(improved,lowLight,false);rawMode=false;videoMode=false;hdrMode=false;enhance=improved;nightEnabled=lowLight;
        if(lowLight){manual=false;flashMode=CaptureRequest.CONTROL_AE_MODE_ON;updateFlashLabel();}
        updateModes();if(restartNeeded)restart();else if(cam!=null)cam.post(refreshTask);
    }
    private void updateModes(){
        if(normalMode==null)return;
        proButton.setTextColor(manual?GOLD:FG);applyFilterPreview();
        normalMode.setSelected(!hdrMode&&!videoMode&&!rawMode&&!enhance);smart.setSelected(!hdrMode&&!videoMode&&!rawMode&&enhance&&!nightEnabled);night.setSelected(nightEnabled);rawButton.setSelected(rawMode);hdrButton.setSelected(hdrMode);videoButton.setSelected(videoMode);
        for(TextView mode:new TextView[]{normalMode,smart,night,hdrButton,rawButton,videoButton}){
            String name=mode==normalMode?"أصلي":mode==smart?"ذكي":mode==night?"ليل":mode==hdrButton?"حماية إضاءة":mode==rawButton?"RAW":"فيديو";
            mode.setText(name);mode.setTypeface(null,mode.isSelected()?1:0);
        }
        normalMode.setTextColor(!hdrMode&&!videoMode&&!rawMode&&!enhance?GOLD:FG);smart.setTextColor(!hdrMode&&!videoMode&&!rawMode&&enhance&&!nightEnabled?GOLD:FG);night.setTextColor(nightEnabled?GOLD:FG);rawButton.setTextColor(rawMode?GOLD:FG);rawButton.setBackground(pill(rawMode?0xff574337:0xff332a24,13,0));hdrButton.setTextColor(hdrMode?GOLD:FG);hdrButton.setBackground(pill(hdrMode?0xff574337:0xff332a24,13,0));videoButton.setTextColor(videoMode?GOLD:FG);videoButton.setBackground(pill(videoMode?0xff574337:0xff332a24,13,0));
        normalMode.setBackground(null);smart.setBackground(null);night.setBackground(null);videoButton.setBackground(null);photoButton.setTextColor(!videoMode&&!nightEnabled&&!hdrMode&&!rawMode?GOLD:FG);moreButton.setTextColor(hdrMode||rawMode?GOLD:FG);updateControls();layoutFrame();
    }
    private void updateControls(){
        if(shutter==null)return;
        cameraTitle.setText("عدسة");
        if(lockButton!=null){lockButton.setText(meterLocked?"قفل مطلوب ✓":"قفل AE/AF");lockButton.setEnabled(ready&&!busy.get()&&!videoMode&&!rawMode&&!hdrMode&&!nightEnabled&&!manual);lockButton.setContentDescription(meterLocked?"إلغاء طلب قفل التعريض والتركيز":"قفل التعريض والتركيز بعد لمس الهدف");}
        boolean can=ready&&!timerPending&&!busy.get()&&pendingSaves.get()<QUEUE_LIMIT, adjust=ready&&!busy.get()&&!timerPending&&!recording&&!videoStarting;
        boolean retry=!ready&&!openingRequested&&!busy.get();
        status.setClickable(retry);status.setFocusable(retry);status.setMinimumHeight(retry?dp(48):0);
        galleryControl.setContentDescription(lastPhoto==null?"اختيار صورة من المعرض":"فتح آخر صورة محفوظة، ضغط مطول لاختيار صورة");
        flip.setContentDescription(front?"التبديل إلى الكاميرا الخلفية":"التبديل إلى الكاميرا الأمامية");
        shutter.setEnabled(can||recording);shutter.invalidate();videoButton.setEnabled(adjust&&videoSupported);hdrButton.setEnabled(adjust&&!videoMode&&manualSupported&&burstSupported);hdrButton.setAlpha(hdrButton.isEnabled()?1f:.4f);videoButton.setAlpha(videoButton.isEnabled()?1f:.4f);zoomMinus.setEnabled(adjust&&zoomRatio>1);zoomPlus.setEnabled(adjust&&zoomRatio<zoomMax);proButton.setEnabled(adjust&&!videoMode);rawButton.setEnabled(adjust&&!videoMode&&rawSupported&&!rawPrivacyBlocked);rawButton.setAlpha(rawButton.isEnabled()?1f:.4f);filterButton.setEnabled(!busy.get()&&!timerPending);shutter.setAlpha(can||recording?1f:.45f);shutter.setContentDescription(videoMode?(recording?"إيقاف تسجيل الفيديو":"بدء تسجيل الفيديو"):"التقاط صورة");flip.setEnabled(!busy.get()&&!timerPending&&!recording&&!videoStarting);zoom.setEnabled(adjust);
        smart.setEnabled(!busy.get()&&!timerPending&&!recording&&!videoStarting);normalMode.setEnabled(!busy.get()&&!timerPending&&!recording&&!videoStarting);night.setEnabled(adjust&&!manual&&burstSupported);night.setAlpha(night.isEnabled()?1f:.4f);
        flash.setEnabled(adjust&&!hdrMode&&!videoMode&&!manual&&!nightEnabled&&(autoFlash||forcedFlash));flash.setAlpha(flash.isEnabled()?1f:.45f);
        rawButton.setContentDescription(rawPrivacyBlocked?"RAW معطل: تعذر ضمان خلو الملف من الموقع":rawSupported?"RAW: ملف DNG للتحرير اللاحق، بدون ZSL أو دمج أو فلاتر":"RAW غير مدعوم على هذه العدسة أو يتجاوز الذاكرة");
        hdrButton.setContentDescription(manualSupported&&burstSupported?"حماية إضاءة: حماية المناطق الساطعة بتعريضين JPEG":"حماية إضاءة غير مدعومة على هذه العدسة");
        night.setContentDescription(burstSupported?"ليل: اختيار ودمج تجريبي من إطارين أو ثلاثة":"ليل: الدمج غير مدعوم");
        videoButton.setContentDescription(videoSupported?"فيديو، ينتهي التسجيل عند مغادرة التطبيق":"الفيديو غير مدعوم على هذه العدسة");
        filterButton.setText(profile.primary()?switch(profile){case ULTRA_HD -> "Ultra HD";case SMART_HDR -> "HDR";case NATURAL_PORTRAIT -> "بورتريه";case NIGHT_AI -> "Night AI";case CINEMATIC -> "سينمائي";default -> profile.label;}:profile==ImageProfile.NONE||filterStrength==0?"الفلاتر":"فلتر · "+profile.label);
        filterButton.setEnabled(adjust&&!rawMode&&!videoMode);
        enhancementButton.setEnabled(adjust&&!rawMode&&!videoMode&&!recording);enhancementButton.setText(enhance?"تحسين ✓":"تحسين");enhancementButton.setTextColor(enhance?GOLD:FG);
        aspectButton.setEnabled(adjust&&!rawMode&&!videoMode&&!recording);zoomSlider.setEnabled(adjust&&zoomMax>1&&!recording);syncZoom();
        photoButton.setEnabled(!busy.get()&&!timerPending&&!recording&&!videoStarting);moreButton.setEnabled(adjust&&!recording&&!videoStarting);
        settingsButton.setEnabled(!busy.get()&&!timerPending&&!recording&&!videoStarting);
        visibleTimer.setEnabled(adjust&&!videoMode);visibleTimer.setText(timerSeconds==0?"مؤقت":timerSeconds+" ث");
        filterButton.setContentDescription("الفلاتر ومعالجات التصوير؛ "+profile.label+"؛ "+(accurateLutPreview?"معاينة LUT اجتازت فحص الألوان":"عينة LUT")+"، التحسين والشحذ عند الحفظ");
        meter.setEnabled(adjust&&!videoMode&&!manual&&!hdrMode&&!rawMode&&exposureMax>exposureMin);
        exposure.setEnabled(adjust&&!manual&&exposureMax>exposureMin);galleryControl.setEnabled(!busy.get());galleryControl.setAlpha(1f);
    }
    private void applyFilterPreview(){
        if(preview==null)return;
        ImageProfile effective=rawMode||videoMode||filterStrength==0||profile==ImageProfile.DETAIL?ImageProfile.NONE:profile;
        if(effective==renderedProfile&&filterStrength==renderedStrength&&previewLutEnabled==renderedLut)return;
        renderedProfile=effective;renderedStrength=filterStrength;renderedLut=previewLutEnabled;
        LutPreview.clear(previewLayer);preview.setLayerPaint(null);accurateLutPreview=false;
        int check=++filterPreviewGeneration, strength=filterStrength;
        filterSample.setImageDrawable(null);filterSamplePanel.setVisibility(effective==ImageProfile.NONE?View.GONE:View.VISIBLE);
        if(effective==ImageProfile.NONE)return;
        if(previewLutEnabled&&Build.VERSION.SDK_INT>=33){
            try{thumbnails.execute(()->{
                boolean verified=LutPreview.verify(effective,strength);
                runOnUiThread(()->{
                    if(isDestroyed()||check!=filterPreviewGeneration)return;
                    if(verified&&LutPreview.apply(previewLayer,effective,strength)){
                        accurateLutPreview=true;filterSamplePanel.setVisibility(View.GONE);filterSample.setImageDrawable(null);updateControls();
                    }
                });
            });}catch(RejectedExecutionException ignored){}
        }
    }
    private void updateFilterSample(long now){
        if(!sampleBusy.compareAndSet(false,true))return;
        filterSampleAt=now;Bitmap bitmap;
        try{bitmap=preview.getBitmap(160,120);}catch(RuntimeException|OutOfMemoryError e){sampleBusy.set(false);return;}
        if(bitmap==null){sampleBusy.set(false);return;}
        int check=filterPreviewGeneration,strength=renderedStrength;ImageProfile selected=renderedProfile;
        try{thumbnails.execute(()->{
            try{
                int[] p=new int[160*120];bitmap.getPixels(p,0,160,0,0,160,120);
                com.adasa.core.ColorLut lut=com.adasa.core.ColorLut.forProfile(selected);
                for(int i=0;i<p.length;i++)p[i]=lut.apply(p[i],strength);
                Bitmap result=Bitmap.createBitmap(p,160,120,Bitmap.Config.ARGB_8888);
                runOnUiThread(()->{if(!isDestroyed()&&check==filterPreviewGeneration&&filterSamplePanel.getVisibility()==View.VISIBLE)filterSample.setImageBitmap(result);else result.recycle();});
            }catch(RuntimeException|OutOfMemoryError ignored){}
            finally{bitmap.recycle();sampleBusy.set(false);}
        });}catch(RejectedExecutionException e){bitmap.recycle();sampleBusy.set(false);}

    }
    private void analyzePreview(long now){
        if(!analysisBusy.compareAndSet(false,true))return;analysisAt=now;
        Bitmap frame;
        try{frame=preview.getBitmap(128,96);}catch(Exception|OutOfMemoryError e){analysisBusy.set(false);return;}
        if(frame==null){analysisBusy.set(false);return;}
        final int token=generation;final boolean edges=peakingEnabled,zebra=zebraEnabled;
        try{thumbnails.execute(()->{
            try{
                int[] pixels=new int[128*96];frame.getPixels(pixels,0,128,0,0,128,96);
                SceneAnalysis.Result stats=SceneAnalysis.analyze(pixels,128,96,edges);
                int[] zebras=zebra?SceneAnalysis.zebra(pixels,128,96):null;
                runOnUiThread(()->{if(valid(token)&&(histogramEnabled||peakingEnabled||zebraEnabled))analysisOverlay.update(stats,zebras);});
            }catch(Exception|OutOfMemoryError ignored){}
            finally{frame.recycle();analysisBusy.set(false);}
        });}catch(RejectedExecutionException e){frame.recycle();analysisBusy.set(false);}
    }
    private void showMenu(String title,TextView... actions){
        ArrayList<TextView> available=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
        for(TextView action:actions)if(action.isEnabled()){available.add(action);labels.add(action.getText().toString());}
        new AlertDialog.Builder(this,getResources().getIdentifier("CameraDialog","style",getPackageName())).setTitle(title).setItems(labels.toArray(new String[0]),(d,i)->{
            TextView action=available.get(i);if(!busy.get()&&!timerPending&&action.isEnabled())action.performClick();
        }).setNegativeButton("إغلاق",null).show();
    }
    private void showProMenu(){
        if(busy.get()||videoMode)return;
        TextView manualSettings=button("ISO وزمن التعريض",()->showPro());
        manualSettings.setEnabled(manualSupported&&isoRange!=null&&timeRange!=null);
        TextView wb=button("توازن الأبيض",()->showWhiteBalance());
        TextView voice=button("التقاط صوتي محلي",()->voiceCapture());voice.setEnabled(ready&&!rawMode&&!videoMode);
        showMenu(rawPrivacyBlocked?"احترافي — RAW معطل لعدم ضمان خصوصية الموقع":"احترافي",
            manualSettings,meter,wb,lockButton,rawButton,hdrButton,voice);
    }
    private void showExposure(){
        if(!meter.isEnabled()||light.getParent()!=null)return;
        AlertDialog dialog=new AlertDialog.Builder(this,getResources().getIdentifier("CameraDialog","style",getPackageName())).setTitle("تعويض التعريض").setView(light).setPositiveButton("تم",null).create();
        dialog.setOnDismissListener(d->{if(light.getParent() instanceof ViewGroup parent)parent.removeView(light);});
        dialog.show();
    }
    private void showWhiteBalance(){
        int[] values={CaptureRequest.CONTROL_AWB_MODE_AUTO,CaptureRequest.CONTROL_AWB_MODE_DAYLIGHT,CaptureRequest.CONTROL_AWB_MODE_INCANDESCENT,CaptureRequest.CONTROL_AWB_MODE_FLUORESCENT,CaptureRequest.CONTROL_AWB_MODE_CLOUDY_DAYLIGHT};
        String[] names={"تلقائي","ضوء النهار","داخلي متوهج","فلورسنت","غائم"};
        ArrayList<Integer> available=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
        int[] supported=characteristics==null?null:characteristics.get(CameraCharacteristics.CONTROL_AWB_AVAILABLE_MODES);
        for(int i=0;i<values.length;i++)if(i==0||CameraLab.has(supported,values[i])){available.add(values[i]);labels.add(names[i]);}
        new AlertDialog.Builder(this,getResources().getIdentifier("CameraDialog","style",getPackageName())).setTitle("توازن الأبيض").setSingleChoiceItems(labels.toArray(new String[0]),Math.max(0,available.indexOf(whiteBalance)),(d,i)->{
            if(!busy.get()&&!videoMode){whiteBalance=available.get(i);getSharedPreferences("camera",MODE_PRIVATE).edit().putInt("whiteBalance",whiteBalance).apply();if(cam!=null)cam.post(refreshTask);}d.dismiss();
        }).setNegativeButton("إلغاء",null).show();
    }
    private boolean activatePreset(ImageProfile chosen,ImageProfile previous){
        boolean restartNeeded=false;
        if(chosen.primary()){
            enhance=true;manual=false;
            flashMode=CaptureRequest.CONTROL_AE_MODE_ON;
            hdrMode=chosen.requestsHdr()&&manualSupported&&burstSupported&&isoRange!=null&&timeRange!=null;
            nightEnabled=chosen.requestsNight()&&burstSupported;
            if(chosen.requestsDetail()&&fastResolution){fastResolution=false;restartNeeded=true;}
            updateFlashLabel();
        }else if(previous.requestsHdr()||previous.requestsNight()){
            hdrMode=false;nightEnabled=false;
        }
        return restartNeeded;
    }
    private void clearIncompatiblePreset(boolean improved,boolean lowLight,boolean hdr){
        if(!profile.primary())return;
        if(improved&&profile.requestsNight()==lowLight&&profile.requestsHdr()==hdr)return;
        profile=ImageProfile.NONE;
        getSharedPreferences("camera",MODE_PRIVATE).edit().putString("profile",profile.name()).apply();
    }
    private void showFilters(){
        if(!ready||busy.get()||videoMode||rawMode||timerPending)return;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(12),dp(8),dp(12),dp(8));
        ImageProfile[] profiles={ImageProfile.ULTRA_HD,ImageProfile.SMART_HDR,ImageProfile.NATURAL_PORTRAIT,ImageProfile.NIGHT_AI,ImageProfile.CINEMATIC,ImageProfile.NONE,ImageProfile.NATURAL,ImageProfile.SOFT,ImageProfile.VIVID,ImageProfile.WARM,ImageProfile.COOL,ImageProfile.FILM,ImageProfile.MONO,ImageProfile.DOCUMENT};
        final ImageProfile originalProfile=profile;final int originalStrength=filterStrength;
        final ImageProfile[] chosen={profile};
        TextView description=label(profile.explanation(),13,FG);
        TextView strengthLabel=label("شدة اللون: "+filterStrength+"%",15,FG);panel.addView(strengthLabel);
        SeekBar strengthBar=new SeekBar(this);strengthBar.setMax(100);strengthBar.setProgress(filterStrength);panel.addView(strengthBar);
        HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);
        LinearLayout cards=row();strip.addView(cards);panel.addView(strip);
        Bitmap frame=null;
        try{if(preview.isAvailable())frame=preview.getBitmap(112,84);}catch(RuntimeException|OutOfMemoryError ignored){}
        boolean illustrative=frame==null;
        if(frame==null){frame=Bitmap.createBitmap(112,84,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(frame);Paint paint=new Paint(3);
            int[] colors={0xff6497bb,0xffddb477,0xffa7604b,0xff426f57,0xffe6e3dd,0xff40464d};
            for(int i=0;i<colors.length;i++){paint.setColor(colors[i]);c.drawRect((i%3)*38,(i/3)*42,(i%3+1)*38,(i/3+1)*42,paint);}}
        int[] sample=new int[112*84];frame.getPixels(sample,0,112,0,0,112,84);frame.recycle();
        ArrayList<LinearLayout> items=new ArrayList<>();ArrayList<ImageView> pictures=new ArrayList<>();
        Runnable markSelection=()->{
            description.setText(chosen[0].explanation());
            for(int i=0;i<profiles.length;i++)items.get(i).setBackground(pill(chosen[0]==profiles[i]?0xff574337:0xff302720,12,chosen[0]==profiles[i]?GOLD:0));
        };
        Runnable render=()->{
            markSelection.run();
            for(int i=0;i<profiles.length;i++){
                int[] pixels=sample.clone();com.adasa.core.ColorLut lut=com.adasa.core.ColorLut.forProfile(profiles[i]);
                for(int j=0;j<pixels.length;j++)pixels[j]=lut.apply(pixels[j],strengthBar.getProgress());
                pictures.get(i).setImageBitmap(Bitmap.createBitmap(pixels,112,84,Bitmap.Config.ARGB_8888));
            }
        };
        for(ImageProfile item:profiles){
            LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setPadding(dp(5),dp(5),dp(5),dp(5));card.setGravity(Gravity.CENTER);
            ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);card.addView(image,new LinearLayout.LayoutParams(dp(82),dp(62)));
            TextView name=label(item.label,12,FG);name.setGravity(Gravity.CENTER);name.setMinHeight(dp(36));name.setMaxLines(2);card.addView(name);
            LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(dp(104),-2);lp.setMargins(dp(3),dp(6),dp(3),dp(6));cards.addView(card,lp);items.add(card);pictures.add(image);
            card.setContentDescription(item.label);card.setFocusable(true);card.setOnClickListener(v->{chosen[0]=item;profile=item;filterStrength=strengthBar.getProgress();markSelection.run();applyFilterPreview();updateControls();});
        }
        render.run();
        strengthBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){filterStrength=b.getProgress();render.run();applyFilterPreview();updateControls();}
            public void onProgressChanged(SeekBar b,int v,boolean user){strengthLabel.setText("شدة اللون: "+v+"%");}
        });
        panel.addView(description);
        panel.addView(label(illustrative?"عينات ألوان توضيحية • المعاينة غير جاهزة":"عينات من المشهد • اللون فقط في المعاينة، والدمج عند الالتقاط",12,FG));
        final boolean[] applied={false};
        AlertDialog dialog=new AlertDialog.Builder(this,getResources().getIdentifier("CameraDialog","style",getPackageName())).setTitle("الفلاتر").setView(panel).setPositiveButton("تم",(d,w)->{
            profile=chosen[0];filterStrength=strengthBar.getProgress();applied[0]=true;
            boolean restartNeeded=activatePreset(profile,originalProfile);
            getSharedPreferences("camera",MODE_PRIVATE).edit().putString("profile",profile.name()).putInt("filterStrength",filterStrength).putBoolean("fastResolution",fastResolution).apply();
            updateModes();if(restartNeeded)restart();else if(cam!=null)cam.post(refreshTask);
            if((profile.requestsHdr()&&!hdrMode)||(profile.requestsNight()&&!nightEnabled))message("الدمج غير مدعوم على هذه العدسة؛ سيُستخدم تحسين إطار واحد");
        }).setNegativeButton("إلغاء",null).create();
        dialog.setOnDismissListener(d->{if(!applied[0]){profile=originalProfile;filterStrength=originalStrength;applyFilterPreview();updateControls();}});dialog.show();
        Window win=dialog.getWindow();if(win!=null){win.setGravity(Gravity.BOTTOM);win.setLayout(ViewGroup.LayoutParams.MATCH_PARENT,ViewGroup.LayoutParams.WRAP_CONTENT);win.setDimAmount(.08f);}
        int selectedIndex=Math.max(0,Arrays.asList(profiles).indexOf(profile));
        strip.post(()->strip.smoothScrollTo(Math.max(0,items.get(selectedIndex).getLeft()-dp(12)),0));
    }
    private void showEnhancement(){
        if(busy.get()||videoMode||rawMode)return;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(16),dp(8),dp(16),dp(8));
        panel.addView(label("تحسين الصورة • مستقل عن الفلتر",16,FG));
        int[] options={0,1,2,4};String[] frameLabels={"تلقائي حسب الإضاءة والأداء","إطار واحد — سريع","إطاران — متوازن","4 إطارات — جودة، أبطأ"};
        Spinner frames=new Spinner(this);frames.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,frameLabels));
        frames.setSelection(smartFrames==4?3:smartFrames==2?2:smartFrames==1?1:0);panel.addView(frames);
        panel.addView(label("حدة التفاصيل",15,FG));
        Spinner sharp=new Spinner(this);sharp.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"إيقاف","تلقائي محافظ","خفيف يدوي"}));sharp.setSelection(sharpening);panel.addView(sharp);
        panel.addView(label("في الوضع الذكي يتم الدمج عند ثبات التركيز والتعريض؛ يُحتفظ بالأصل. فلاتر اللون لا تزيد الدقة.",13,FG));
        new AlertDialog.Builder(this,getResources().getIdentifier("CameraDialog","style",getPackageName())).setTitle("التحسين").setView(panel).setPositiveButton("حفظ",(d,w)->{
            smartFrames=options[frames.getSelectedItemPosition()];sharpening=sharp.getSelectedItemPosition();
            getSharedPreferences("camera",MODE_PRIVATE).edit().putInt("smartFramePolicy",smartFrames).putInt("sharpeningChoice",sharpening).apply();
        }).setNegativeButton("إلغاء",null).show();
    }
    private void showTimer(){
        String[] labels={"إيقاف","3 ثوانٍ","5 ثوانٍ","10 ثوانٍ"};int[] values={0,3,5,10};
        new AlertDialog.Builder(this,getResources().getIdentifier("CameraDialog","style",getPackageName())).setTitle("مؤقت التصوير").setItems(labels,(d,i)->{
            timerPending=false;updateControls();timerSeconds=values[i];updateControls();getSharedPreferences("camera",MODE_PRIVATE).edit().putInt("timerSeconds",timerSeconds).apply();
        }).show();
    }
    private void showPro(){
        if(!manualSupported||isoRange==null||timeRange==null||busy.get())return;
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(18),dp(8),dp(18),dp(8));
        CheckBox enable=new CheckBox(this);enable.setText("تفعيل التعريض اليدوي");enable.setChecked(manual);panel.addView(enable);
        Range<Integer> iso=isoRange;Range<Long> times=timeRange;
        // Bound exposure to two seconds while preview remains active; long exposures require a dedicated mode.
        long lo=times.getLower(),hi=Math.max(lo,Math.min(times.getUpper(),1_000_000_000L));
        TextView isoText=label("ISO "+manualIso,15,FG),timeText=label("",15,FG);
        SeekBar isoBar=new SeekBar(this);isoBar.setMax(100);
        int[] selectedIso={iso.clamp(manualIso)};long[] selectedTime={Math.min(hi,Math.max(lo,manualExposureNs))};
        isoBar.setProgress((int)(100*Math.log(selectedIso[0]/(double)iso.getLower())/Math.max(.00001,Math.log(iso.getUpper()/(double)iso.getLower()))));
        SeekBar timeBar=new SeekBar(this);timeBar.setMax(100);
        timeBar.setProgress((int)(100*Math.log(selectedTime[0]/(double)lo)/Math.max(.00001,Math.log(hi/(double)lo))));
        isoText.setText("ISO "+selectedIso[0]);isoBar.setContentDescription("حساسية ISO "+selectedIso[0]);if(Build.VERSION.SDK_INT>=30)isoBar.setStateDescription(String.valueOf(selectedIso[0]));
        timeText.setText(String.format(Locale.ROOT,"التعريض %.2f ms",selectedTime[0]/1e6));timeBar.setContentDescription(timeText.getText());if(Build.VERSION.SDK_INT>=30)timeBar.setStateDescription(timeText.getText());
        isoBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int v,boolean user){selectedIso[0]=iso.clamp((int)Math.round(iso.getLower()*Math.pow(iso.getUpper()/(double)iso.getLower(),v/100.0)));isoText.setText("ISO "+selectedIso[0]);b.setContentDescription("حساسية ISO "+selectedIso[0]);if(Build.VERSION.SDK_INT>=30)b.setStateDescription(String.valueOf(selectedIso[0]));}
        });
        timeBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int v,boolean user){selectedTime[0]=Math.max(lo,Math.min(hi,Math.round(lo*Math.pow(hi/(double)lo,v/100.0))));timeText.setText(String.format(Locale.ROOT,"التعريض %.2f ms",selectedTime[0]/1e6));b.setContentDescription(timeText.getText());if(Build.VERSION.SDK_INT>=30)b.setStateDescription(timeText.getText());}
        });
        panel.addView(isoText);panel.addView(isoBar);panel.addView(timeText);panel.addView(timeBar);
        Spinner presets=new Spinner(this);presets.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"إعداد احترافي 1","إعداد احترافي 2","إعداد احترافي 3"}));
        presets.setContentDescription("اختيار إعداد احترافي محفوظ");panel.addView(presets);
        LinearLayout presetActions=row();SharedPreferences presetStore=getSharedPreferences("proPresets",MODE_PRIVATE);
        TextView savePreset=button("حفظ الإعداد",()->{int slot=presets.getSelectedItemPosition();presetStore.edit().putInt("iso"+slot,selectedIso[0]).putLong("time"+slot,selectedTime[0]).apply();Toast.makeText(this,"تم حفظ الإعداد محليًا",Toast.LENGTH_SHORT).show();});
        TextView loadPreset=button("استعادة",()->{int slot=presets.getSelectedItemPosition();if(!presetStore.contains("iso"+slot)){Toast.makeText(this,"لا يوجد إعداد محفوظ",Toast.LENGTH_SHORT).show();return;}
            int value=iso.clamp(presetStore.getInt("iso"+slot,selectedIso[0]));long time=Math.min(hi,Math.max(lo,presetStore.getLong("time"+slot,selectedTime[0])));
            isoBar.setProgress((int)Math.round(100*Math.log(value/(double)iso.getLower())/Math.max(.00001,Math.log(iso.getUpper()/(double)iso.getLower()))));
            timeBar.setProgress((int)Math.round(100*Math.log(time/(double)lo)/Math.max(.00001,Math.log(hi/(double)lo))));
            enable.setChecked(true);
        });
        presetActions.addView(savePreset,new LinearLayout.LayoutParams(0,-2,1));presetActions.addView(loadPreset,new LinearLayout.LayoutParams(0,-2,1));panel.addView(presetActions);
        ScrollView scroll=new ScrollView(this);scroll.addView(panel);
        panel.addView(label("القيم هنا مطلوبة من الكاميرا؛ آخر نتيجة فعلية في مختبر الأداء.",13,FG));
        new AlertDialog.Builder(this,getResources().getIdentifier("CameraDialog","style",getPackageName())).setTitle("وضع احترافي").setView(scroll).setPositiveButton("تطبيق",(d,w)->{
            if(busy.get())return;manual=enable.isChecked();manualIso=selectedIso[0];manualExposureNs=selectedTime[0];if(manual){clearIncompatiblePreset(false,false,false);hdrMode=false;nightEnabled=false;flashMode=CaptureRequest.CONTROL_AE_MODE_ON;}proButton.setTextColor(manual?GOLD:FG);updateFlashLabel();updateModes();cam.post(refreshTask);
        }).setNegativeButton("إلغاء",null).show();
    }
    private void stopVoice(){
        if(recognizer!=null){try{recognizer.cancel();recognizer.destroy();}catch(Exception ignored){}recognizer=null;}
    }
    private void voiceCapture(){
        if(!active||!ready||busy.get()||videoMode)return;
        if(Build.VERSION.SDK_INT<31||!android.speech.SpeechRecognizer.isOnDeviceRecognitionAvailable(this)){message("التعرف الصوتي المحلي غير متوفر على هذا الجهاز");return;}
        if(checkSelfPermission(Manifest.permission.RECORD_AUDIO)!=PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},9);return;}
        stopVoice();
        try{
            recognizer=android.speech.SpeechRecognizer.createOnDeviceSpeechRecognizer(this);
            recognizer.setRecognitionListener(new android.speech.RecognitionListener(){
                public void onReadyForSpeech(Bundle p){message("قل: التقط صورة");}
                public void onBeginningOfSpeech(){}public void onRmsChanged(float rms){}public void onBufferReceived(byte[] b){}
                public void onEndOfSpeech(){}public void onPartialResults(Bundle b){}public void onEvent(int t,Bundle b){}
                public void onError(int error){stopVoice();message("تعذر التعرف الصوتي المحلي");}
                public void onResults(Bundle b){
                    ArrayList<String> words=b.getStringArrayList(android.speech.SpeechRecognizer.RESULTS_RECOGNITION);boolean match=false;
                    if(words!=null)for(String word:words){if(word.contains("التقط")||word.contains("التقاط")||word.trim().equals("صور")||word.trim().equals("صورة")||word.toLowerCase(Locale.ROOT).trim().equals("capture")){match=true;break;}}
                    stopVoice();if(match&&active)triggerPhoto();else message("لم أتعرف على أمر التصوير");
                }
            });
            Intent i=new Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL,android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
            i.putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE,"ar");
            i.putExtra(android.speech.RecognizerIntent.EXTRA_PREFER_OFFLINE,true);
            recognizer.startListening(i);
        }catch(Exception e){stopVoice();message("التعرف الصوتي المحلي غير جاهز");}
    }
    private LinearLayout sectionPanel(){LinearLayout p=new LinearLayout(this);p.setOrientation(LinearLayout.VERTICAL);p.setPadding(dp(4),dp(8),dp(4),dp(8));return p;}
    private void showOptions(){
        if(busy.get())return;
        SharedPreferences prefs=getSharedPreferences("camera",MODE_PRIVATE);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setPadding(dp(16),dp(8),dp(16),dp(8));
        LinearLayout photo=sectionPanel(), assist=sectionPanel(), videoSettings=sectionPanel(), interfaceSettings=sectionPanel();
        RadioGroup speed=new RadioGroup(this);speed.setOrientation(RadioGroup.VERTICAL);
        RadioButton faster=new RadioButton(this);faster.setId(View.generateViewId());faster.setText("أسرع — قد تقل حدة الأهداف القريبة أو المتحركة");speed.addView(faster);
        RadioButton clearer=new RadioButton(this);clearer.setId(View.generateViewId());clearer.setText("جودة — ينتظر التركيز أو انتهاء المهلة");speed.addView(clearer);
        RadioButton balanced=new RadioButton(this);balanced.setId(View.generateViewId());balanced.setText("متوازن — انتظار قصير للتركيز والتعريض");speed.addView(balanced,1);
        speed.check(captureMode==CaptureTiming.Mode.FAST?faster.getId():captureMode==CaptureTiming.Mode.QUALITY?clearer.getId():balanced.getId());photo.addView(speed);
        CheckBox res=new CheckBox(this);res.setText("دقة خفيفة لتقليل زمن JPEG");res.setChecked(fastResolution);res.setEnabled(!profile.requestsDetail());photo.addView(res);if(profile.requestsDetail())photo.addView(label("Ultra HD 4K يستخدم أعلى دقة JPEG مدعومة ضمن حدود الذاكرة.",12,FG));
        photo.addView(label("حفظ الأصل دائمًا؛ تُحفظ النسخة المحسنة بشكل منفصل.",13,FG));
        CheckBox histogram=new CheckBox(this);histogram.setText("Histogram • توزيع الإضاءة");histogram.setChecked(histogramEnabled);assist.addView(histogram);
        CheckBox peaking=new CheckBox(this);peaking.setText("إبراز الحواف التجريبي (يزيد الحمل)");peaking.setChecked(peakingEnabled);assist.addView(peaking);
        CheckBox zebra=new CheckBox(this);zebra.setText("Zebra — تنبيه المناطق شديدة السطوع");zebra.setChecked(zebraEnabled);assist.addView(zebra);
        CheckBox level=new CheckBox(this);level.setText("ميزان الميل (مستشعر الجاذبية)");level.setChecked(levelEnabled);level.setEnabled(levelGuide!=null&&levelGuide.supported());assist.addView(level);
        CheckBox reduced=new CheckBox(this);reduced.setText("تقليل الحركة — إيقاف ميزان الميل المتحرك");reduced.setChecked(reduceMotion);assist.addView(reduced);
        CheckBox lutPreview=new CheckBox(this);lutPreview.setText("معاينة LUT على Android 13+ بعد فحص التطابق");lutPreview.setChecked(previewLutEnabled);lutPreview.setEnabled(Build.VERSION.SDK_INT>=33);assist.addView(lutPreview);
        CheckBox sun=new CheckBox(this);sun.setText("وضع الشمس — شريط علوي عالي التباين");sun.setChecked(sunMode);assist.addView(sun);
        CheckBox sound=new CheckBox(this);sound.setText("صوت الغالق (اختياري)");sound.setChecked(shutterSoundEnabled);interfaceSettings.addView(sound);
        videoSettings.addView(label("دقة الفيديو (معدل بت ثابت حسب الدقة)",15,FG));Spinner videoQualitySpinner=new Spinner(this);videoQualitySpinner.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"HD اقتصادي","FHD تلقائي عند الدعم"}));videoQualitySpinner.setSelection(videoQuality);videoSettings.addView(videoQualitySpinner);
        CheckBox fit=new CheckBox(this);fit.setText("معاينة كامل إطار الصورة");fit.setChecked(fitPreview);assist.addView(fit);
        CheckBox audio=new CheckBox(this);audio.setText("تسجيل الفيديو بالصوت (إذن اختياري)");audio.setChecked(videoAudio);videoSettings.addView(audio);
        TextView duration=label("أقصى مدة للفيديو (دقائق): "+videoMinutes,15,FG);videoSettings.addView(duration);
        SeekBar durationBar=new SeekBar(this);durationBar.setMax(19);durationBar.setProgress(videoMinutes-1);durationBar.setContentDescription(duration.getText());
        durationBar.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){} public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int v,boolean user){duration.setText("أقصى مدة للفيديو (دقائق): "+(v+1));b.setContentDescription(duration.getText());}
        });videoSettings.addView(durationBar);videoSettings.addView(label("التسجيل ينتهي عند مغادرة التطبيق أو بلوغ حد المدة/المساحة (حتى 1 GB تقريباً).",13,FG));
        CheckBox vibration=new CheckBox(this);vibration.setText("اهتزاز زر التصوير");vibration.setChecked(haptics);interfaceSettings.addView(vibration);
        TextView size=label("حجم زر التصوير: "+shutterDp+" dp",15,FG);interfaceSettings.addView(size);
        SeekBar seek=new SeekBar(this);seek.setMax(36);seek.setProgress(shutterDp-52);interfaceSettings.addView(seek);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}public void onStopTrackingTouch(SeekBar b){}
            public void onProgressChanged(SeekBar b,int v,boolean user){size.setText("حجم زر التصوير: "+(52+v)+" dp");}
        });
        TextView lab=button("مختبر الجهاز والأداء",()->showLab());interfaceSettings.addView(lab,new LinearLayout.LayoutParams(-1,dp(48)));
        LinearLayout tabs=row();panel.addView(tabs);
        LinearLayout[] pages={photo,assist,videoSettings,interfaceSettings};String[] names={"التصوير","المعاينة","الفيديو","الواجهة"};
        FrameLayout body=new FrameLayout(this);panel.addView(body,new LinearLayout.LayoutParams(-1,Math.min(dp(310),getResources().getDisplayMetrics().heightPixels/2)));
        ArrayList<TextView> tabButtons=new ArrayList<>();
        for(int i=0;i<pages.length;i++){final int index=i;
            ScrollView scroll=new ScrollView(this);scroll.addView(pages[i]);body.addView(scroll,new FrameLayout.LayoutParams(-1,-1));scroll.setVisibility(i==0?View.VISIBLE:View.GONE);
            TextView tab=button(names[i],()->{for(int j=0;j<pages.length;j++){body.getChildAt(j).setVisibility(j==index?View.VISIBLE:View.GONE);tabButtons.get(j).setTextColor(j==index?GOLD:FG);}});tab.setTextColor(i==0?GOLD:FG);tabButtons.add(tab);tabs.addView(tab,new LinearLayout.LayoutParams(0,dp(48),1));
        }
        photo.addView(button("التحسين الذكي",()->showEnhancement()));
        assist.addView(button("شبكة التصوير",()->gridButton.performClick()));

        AlertDialog settingsDialog=new AlertDialog.Builder(this,getResources().getIdentifier("CameraDialog","style",getPackageName())).setTitle("إعدادات عدسة").setView(panel).setPositiveButton("حفظ",(d,w)->{
            if(busy.get())return;boolean restartNeeded=fastResolution!=res.isChecked()&&!profile.requestsDetail();
            histogramEnabled=histogram.isChecked();peakingEnabled=peaking.isChecked();zebraEnabled=zebra.isChecked();levelEnabled=level.isChecked();reduceMotion=reduced.isChecked();if(levelGuide!=null)levelGuide.start(levelEnabled&&!reduceMotion);previewLutEnabled=lutPreview.isChecked();sunMode=sun.isChecked();shutterSoundEnabled=sound.isChecked();videoQuality=videoQualitySpinner.getSelectedItemPosition();topBar.setBackgroundColor(sunMode?0xff000000:0x00191513);prepareShutterSound();fitPreview=fit.isChecked();analysisOverlay.clear();applyTransform();videoAudio=audio.isChecked();captureMode=speed.getCheckedRadioButtonId()==faster.getId()?CaptureTiming.Mode.FAST:speed.getCheckedRadioButtonId()==clearer.getId()?CaptureTiming.Mode.QUALITY:CaptureTiming.Mode.BALANCED;videoMinutes=durationBar.getProgress()+1;fastResolution=res.isChecked();keepOriginal=true;haptics=vibration.isChecked();shutterDp=52+seek.getProgress();
            ViewGroup.LayoutParams lp=shutter.getLayoutParams();lp.width=dp(shutterDp);lp.height=dp(shutterDp);shutter.setLayoutParams(lp);
            prefs.edit().putBoolean("histogram",histogramEnabled).putBoolean("zebra",zebraEnabled).putBoolean("levelEnabled",levelEnabled).putBoolean("reduceMotion",reduceMotion).putBoolean("previewLutEnabled",previewLutEnabled).putBoolean("sunMode",sunMode).putBoolean("shutterSound",shutterSoundEnabled).putInt("videoQuality",videoQuality).putBoolean("peaking",peakingEnabled).putBoolean("fitPreview",fitPreview).putBoolean("videoAudio",videoAudio).putInt("videoMinutes",videoMinutes).putString("captureMode",captureMode.name()).putBoolean("fastResolution",fastResolution).putBoolean("keepOriginal",keepOriginal).putBoolean("haptics",haptics).putInt("shutterDp",shutterDp).apply();
            if(restartNeeded)restart();else{applyFilterPreview();updateControls();if(cam!=null)cam.post(refreshTask);}
        }).setNegativeButton("إلغاء",null).create();
        settingsDialog.show();Window settingsWindow=settingsDialog.getWindow();if(settingsWindow!=null){settingsWindow.setGravity(Gravity.BOTTOM);settingsWindow.setLayout(-1,-2);settingsWindow.setDimAmount(.22f);}
    }
    private void showLab(){thumbnails.execute(()->{try{
        String report="مسار المعاينة: "+(accurateLutPreview?"LUT GPU":"عينة LUT أو بدون فلتر")+"\nآخر إعدادات التصوير الفعلية: "+lastCaptureDetails+"\nآخر فيديو محفوظ: "+lastVideoFile+"\nآخر JPEG محفوظ (الأبعاد والحجم): "+lastPhotoFile+"\nعيّنات جلسة الاستخدام (متنوعة الأوضاع):\nمعاينة: "+previewTimes.summary()+"\nالتقاط: "+captureTimes.summary()+"\nحفظ: "+saveTimes.summary()+"\nانتظار طابور آخر حفظ: "+lastQueueMs+" ms\nعمل المعالجة والحفظ: "+lastProcessingMs+" ms\nFPS المعاينة: "+String.format(Locale.ROOT,"%.1f",previewFps)+"\nالدقة الفعلية: "+jpegSize+"\nوضع الأداء: "+(fastResolution?"سريع":"جودة")+"\nزمن أول معاينة: "+openMs+" ms\nفتح الجهاز (من بدء الفتح): "+deviceOpenMs+" ms\nتهيئة الجلسة (من بدء الفتح): "+sessionMs+" ms\nزمن آخر التقاط (الضغط إلى JPEG/DNG): "+lastCaptureMs+" ms\nالضغط إلى إرسال الطلب: "+lastMeterMs+" ms\nالضغط إلى إشعار بدء الالتقاط: "+(lastShutterMs<0?"غير متاح":lastShutterMs+" ms")+"\nإرسال الطلب إلى استلام الإطار: "+lastJpegMs+" ms\nزمن آخر حفظ ومعالجة (يشمل انتظار الطابور): "+lastSaveMs+" ms\nحالة الحرارة: "+getSystemService(PowerManager.class).getCurrentThermalStatus()+"\nذاكرة Java المستخدمة MB: "+(Runtime.getRuntime().totalMemory()-Runtime.getRuntime().freeMemory())/1048576+"\n\n"+latencyReport()+"\nآخر 20 لقطة (محليًا): "+getSharedPreferences("camera",MODE_PRIVATE).getString("captureHistory","[]")+"\n"+CameraLab.describe(this);runOnUiThread(()->{if(isDestroyed())return;TextView t=label(report,13,FG);t.setTextIsSelectable(true);t.setPadding(dp(16),dp(12),dp(16),dp(12));ScrollView scroll=new ScrollView(this);scroll.addView(t);
        new AlertDialog.Builder(this,getResources().getIdentifier("CameraDialog","style",getPackageName())).setTitle("مختبر الكاميرا").setView(scroll).setPositiveButton("إغلاق",null).setNeutralButton("نسخ التقرير",(d,w)->{android.content.ClipboardManager c=getSystemService(android.content.ClipboardManager.class);c.setPrimaryClip(ClipData.newPlainText("Adasa camera report",report));}).show();});
    }catch(Exception e){message("تعذر قراءة قدرات الكاميرا");}});}
    private void openLast(){
        Uri u=lastPhoto,original=lastOriginal;if(u==null){pickPhoto();return;}
        showEditor(u,original);
    }
    private void showEditor(Uri source,Uri original){
        if(busy.get())return;
        Dialog dialog=new Dialog(this,android.R.style.Theme_Material_NoActionBar);
        LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);panel.setBackgroundColor(BG);panel.setLayoutDirection(View.LAYOUT_DIRECTION_RTL);panel.setPadding(dp(12),dp(8),dp(12),dp(8));
        LinearLayout header=row();TextView title=label("تحرير الصورة",18,FG);header.addView(title,new LinearLayout.LayoutParams(0,dp(48),1));
        TextView done=button("حفظ نسخة",()->{});header.addView(done,new LinearLayout.LayoutParams(dp(96),dp(48)));
        TextView close=button("إغلاق",dialog::dismiss);header.addView(close,new LinearLayout.LayoutParams(dp(64),dp(48)));panel.addView(header);
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.FIT_CENTER);panel.addView(image,new LinearLayout.LayoutParams(-1,0,1));
        TextView hint=label("الأصل محفوظ • جميع التعديلات محلية",12,FG);hint.setGravity(Gravity.CENTER);panel.addView(hint);
        final boolean[] auto={false},comparing={false},editing={false};final int[] values={0,0,0,70,-1},selected={0},latest={0};
        final ImageProfile[] look={ImageProfile.NONE};
        String[] names={"إضاءة","تباين","ألوان","شدة الفلتر"};
        SeekBar slider=new SeekBar(this);slider.setLayoutDirection(View.LAYOUT_DIRECTION_LTR);slider.setMax(200);slider.setProgress(100);
        TextView value=label("إضاءة  0",14,GOLD);value.setGravity(Gravity.CENTER);
        Runnable refresh=()->{
            if(comparing[0])return;
            int request=++latest[0];boolean improve=auto[0];int[] v=values.clone();ImageProfile chosen=look[0];
            hint.setText("جارٍ عرض التعديل…");
            try{thumbnails.execute(()->{
                Bitmap bitmap=null;
                try{bitmap=PhotoEditor.decode(getApplicationContext(),source,true);bitmap=PhotoEditor.render(bitmap,improve,chosen,v[3],v[0],v[1],v[2],v[4]);Bitmap result=bitmap;
                    runOnUiThread(()->{if(dialog.isShowing()&&!comparing[0]&&request==latest[0]){image.setImageBitmap(result);hint.setText("معاينة • الأصل محفوظ");}else result.recycle();});
                }catch(Exception|OutOfMemoryError ex){if(bitmap!=null&&!bitmap.isRecycled())bitmap.recycle();runOnUiThread(()->{if(dialog.isShowing()&&request==latest[0])hint.setText("تعذر عرض التعديل");});}
            });}catch(RejectedExecutionException ignored){}
        };
        LinearLayout actions=row();
        TextView automatic=button("تحسين تلقائي",()->{});automatic.setOnClickListener(v->{auto[0]=!auto[0];automatic.setText(auto[0]?"تحسين ✓":"تحسين تلقائي");automatic.setTextColor(auto[0]?GOLD:FG);refresh.run();});
        TextView compare=button("قبل / بعد",()->{comparing[0]=!comparing[0];latest[0]++;if(comparing[0]){hint.setText("قبل التعديل");int request=latest[0];Uri before=original==null?source:original;try{thumbnails.execute(()->{try{Bitmap result=PhotoEditor.decode(getApplicationContext(),before,true);runOnUiThread(()->{if(dialog.isShowing()&&comparing[0]&&request==latest[0])image.setImageBitmap(result);else result.recycle();});}catch(Exception|OutOfMemoryError ex){runOnUiThread(()->{if(dialog.isShowing()&&request==latest[0])hint.setText("تعذر فتح الأصل");});}});}catch(RejectedExecutionException ignored){}}else refresh.run();});
        TextView choose=button("اختيار صورة",()->{dialog.dismiss();pickPhoto();});
        for(TextView t:new TextView[]{automatic,compare,choose})actions.addView(t,new LinearLayout.LayoutParams(0,dp(44),1));
        panel.addView(actions);
        HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);LinearLayout tools=row();strip.addView(tools);
        for(int i=0;i<names.length;i++){final int index=i;TextView tool=button(names[i],()->{selected[0]=index;slider.setMax(index==3?100:200);slider.setProgress(index==3?values[index]:values[index]+100);value.setText(names[index]+"  "+values[index]);});tools.addView(tool,new LinearLayout.LayoutParams(dp(84),dp(44)));}
        TextView filters=button("الفلاتر",()->{
            ImageProfile[] options=Arrays.stream(ImageProfile.values()).filter(f->f!=ImageProfile.DETAIL).toArray(ImageProfile[]::new);String[] labels=Arrays.stream(options).map(f->f.label).toArray(String[]::new);
            new AlertDialog.Builder(this,getResources().getIdentifier("CameraDialog","style",getPackageName())).setTitle("مظهر الصورة").setItems(labels,(d,i)->{look[0]=options[i];refresh.run();}).show();
        });tools.addView(filters,new LinearLayout.LayoutParams(dp(84),dp(44)));
        TextView crop=button("الإطار",()->new AlertDialog.Builder(this,getResources().getIdentifier("CameraDialog","style",getPackageName())).setTitle("إطار الصورة").setItems(new String[]{"الأصل","4:3","1:1","16:9","13:9"},(d,i)->{values[4]=i-1;refresh.run();}).show());tools.addView(crop,new LinearLayout.LayoutParams(dp(84),dp(44)));
        panel.addView(strip);panel.addView(value);panel.addView(slider,new LinearLayout.LayoutParams(-1,dp(48)));
        slider.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){refresh.run();}
            public void onProgressChanged(SeekBar b,int v,boolean user){if(user){int i=selected[0];values[i]=i==3?v:v-100;value.setText(names[i]+"  "+values[i]);}}
        });
        done.setOnClickListener(v->{
            if(editing[0]||pendingSaves.get()>=QUEUE_LIMIT)return;editing[0]=true;done.setEnabled(false);hint.setText("جارٍ حفظ نسخة جديدة…");
            boolean improve=auto[0];int[] edits=values.clone();ImageProfile chosen=look[0];
            try{processor.execute(()->{
                try{Uri result=PhotoEditor.export(getApplicationContext(),source,improve,chosen,edits[3],edits[0],edits[1],edits[2],edits[4]);remember(original==null?source:original,result);
                    runOnUiThread(()->{if(dialog.isShowing())dialog.dismiss();message("تم حفظ النسخة المعدلة");});
                }catch(Exception|OutOfMemoryError ex){runOnUiThread(()->{if(dialog.isShowing()){editing[0]=false;done.setEnabled(true);hint.setText("تعذر الحفظ • تحقق من الدقة والمساحة");}});}
            });}catch(RejectedExecutionException ex){editing[0]=false;done.setEnabled(true);hint.setText("المعالجة غير متاحة");}
        });
        dialog.setContentView(panel);dialog.show();if(dialog.getWindow()!=null)dialog.getWindow().setLayout(-1,-1);refresh.run();
    }
    private void pickPhoto(){
        if(busy.get())return;
        try{
            Intent i=Build.VERSION.SDK_INT>=33?new Intent(MediaStore.ACTION_PICK_IMAGES):new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE);
            i.setType("image/*");startActivityForResult(i,41);
        }catch(ActivityNotFoundException e){message("منتقي الصور غير متاح على هذا الجهاز");}
    }
    @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
        super.onActivityResult(requestCode,resultCode,data);
        if(requestCode!=41||resultCode!=RESULT_OK||data==null||data.getData()==null)return;
        Uri uri=data.getData();if(!"content".equals(uri.getScheme()))return;
        try{getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException ignored){}
        showEditor(uri,null);
    }
    private void loadPreview(ImageView target,Uri uri,Runnable success,Runnable failure){
        thumbnails.execute(()->{try{
            Bitmap bitmap=ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,source)->{
                Size sz=info.getSize();int longest=Math.max(sz.getWidth(),sz.getHeight());if(longest>1200)decoder.setTargetSize(Math.max(1,sz.getWidth()*1200/longest),Math.max(1,sz.getHeight()*1200/longest));
            });runOnUiThread(()->{if(!isDestroyed()){target.setImageBitmap(bitmap);success.run();}});
        }catch(Exception|OutOfMemoryError e){runOnUiThread(()->{if(!isDestroyed())failure.run();});}});
    }
    private void openGallery(Uri u){try{Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(u,"image/jpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivity(i);}catch(ActivityNotFoundException e){message("الصورة محفوظة في المعرض");}}

    private final class ShutterView extends Button{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        ShutterView(){super(MainActivity.this);setBackground(null);setPadding(0,0,0,0);setFocusable(true);}
        @Override protected void drawableStateChanged(){super.drawableStateChanged();invalidate();}
        @Override protected void onDraw(Canvas c){
            float x=getWidth()/2f,y=getHeight()/2f,r=Math.min(x,y)-dp(2);
            p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));p.setColor(GOLD);c.drawCircle(x,y,r,p);
            p.setStyle(Paint.Style.FILL);p.setColor(videoMode?0xffe75050:FG);
            if(recording){float t=r*.48f;c.drawRoundRect(x-t,y-t,x+t,y+t,dp(6),dp(6),p);}
            else c.drawCircle(x,y,r-dp(isPressed()?11:7),p);

        }
    }
    private final class AnalysisOverlay extends View{
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        private int[] hist;
        private Bitmap mask,zebraMask;
        AnalysisOverlay(){super(MainActivity.this);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void clear(){hist=null;if(mask!=null){mask.recycle();mask=null;}if(zebraMask!=null){zebraMask.recycle();zebraMask=null;}invalidate();}
        void update(SceneAnalysis.Result stats,int[] zebras){
            hist=stats.histogram();
            if(mask!=null){mask.recycle();mask=null;}
            if(peakingEnabled&&stats.peaking()!=null)mask=Bitmap.createBitmap(stats.peaking(),128,96,Bitmap.Config.ARGB_8888);
            if(zebraMask!=null){zebraMask.recycle();zebraMask=null;}if(zebraEnabled&&zebras!=null)zebraMask=Bitmap.createBitmap(zebras,128,96,Bitmap.Config.ARGB_8888);
            invalidate();
        }
        @Override protected void onDraw(Canvas c){
            if(peakingEnabled&&mask!=null&&!busy.get()){
                p.setFilterBitmap(false);c.drawBitmap(mask,null,new Rect(0,0,getWidth(),getHeight()),p);
            }
            if(zebraEnabled&&zebraMask!=null&&!busy.get()){p.setFilterBitmap(false);c.drawBitmap(zebraMask,null,new Rect(0,0,getWidth(),getHeight()),p);}
            if(!histogramEnabled||hist==null)return;
            int max=1;for(int n:hist)max=Math.max(max,n);
            float left=dp(12),top=dp(98),width=dp(104),height=dp(48),bar=width/hist.length;
            p.setColor(0xc0101416);c.drawRoundRect(left-dp(4),top-dp(4),left+width+dp(4),top+height+dp(4),dp(6),dp(6),p);
            p.setColor(GOLD);
            for(int i=0;i<hist.length;i++){float bh=height*hist[i]/max;c.drawRect(left+i*bar,top+height-bh,left+(i+1)*bar-1,top+height,p);}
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
    private TextView button(String t,Runnable r){Button v=new Button(this);v.setText(t);v.setTextSize(13);v.setTextColor(FG);v.setAllCaps(false);v.setMinWidth(0);v.setMinHeight(dp(48));v.setMinimumWidth(0);v.setMinimumHeight(dp(48));v.setPadding(dp(3),0,dp(3),0);v.setGravity(Gravity.CENTER);v.setBackground(pill(0x99473a30,12,0));v.setOnClickListener(x->r.run());return v;}
    private GradientDrawable pill(int color,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(2),stroke);return d;}
    private int dp(int value){return Math.round(value*getResources().getDisplayMetrics().density);}
}
