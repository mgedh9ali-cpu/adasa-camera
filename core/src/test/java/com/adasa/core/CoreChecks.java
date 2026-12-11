package com.adasa.core;

public final class CoreChecks {
    private static int checks=0;
    static void check(boolean pass,String name){if(!pass)throw new AssertionError(name);checks++;System.out.println("PASS "+name);}
    public static void main(String[] args) throws Exception {
        check(ToneEngine.improve(0xff000000,0.2)==0xff000000,"black preserved");
        check(ToneEngine.improve(0xffffffff,0.2)==0xffffffff,"white preserved");
        check(ToneEngine.improve(0xff404040,0.1)>0xff404040,"shadows brighten");
        check(ToneEngine.strength(0.7,0)==0,"bright scene unchanged");
        check(ToneEngine.strength(0.1,1)==0,"clipped scene strength limited");
        check(ToneEngine.improve(0xff667788,Double.NaN)==0xff667788,"nonfinite fallback");
        int w=12,h=12; float[] a=new float[w*h], b=new float[w*h];
        for(int i=0;i<a.length;i++)a[i]=(i*37%97)/100f;
        for(int y=0;y<h;y++)for(int x=1;x<w;x++)b[y*w+x]=a[y*w+x-1];
        var shift=BurstFusion.align(a,b,w,h,2);
        check(shift.x()==1 && shift.y()==0,"translation recovered");
        var result=BurstFusion.merge(a,new float[][]{b},w,h,2,0.08f);
        check(java.util.Arrays.equals(a,result),"aligned identical values preserved");
        float[] altered=a.clone(); altered[60]=a[60]>0.5f?0:1;
        result=BurstFusion.merge(a,new float[][]{altered},w,h,1,0.08f);
        check(result[60]==a[60],"moving outlier rejected");
        float[] b2=a.clone(); for(int i=0;i<b2.length;i++)b2[i]=Math.min(1,a[i]+0.02f);
        result=BurstFusion.merge(a,new float[][]{b2},w,h,1,0.08f);
        check(Math.abs(result[25]-(a[25]+b2[25])/2)<0.00001,"consistent pixels average");
        try {BurstFusion.align(a,b,w,h,17);throw new AssertionError("invalid radius accepted");}catch(IllegalArgumentException expected){check(true,"limits enforced");}
        check(CaptureTiming.smartFrameCount(0,CaptureTiming.Mode.BALANCED,586,8_001_000)==2,"adaptive moderate ISO uses two frames");
        check(CaptureTiming.smartFrameCount(0,CaptureTiming.Mode.BALANCED,100,8_000_000)==1,"bright scene avoids burst");
        check(CaptureTiming.smartFrameCount(0,CaptureTiming.Mode.QUALITY,1000,10_000_000)==4,"quality can use four frames");
        check(CaptureTiming.smartFrameCount(4,CaptureTiming.Mode.FAST,1000,10_000_000)==1,"speed overrides explicit burst");
        check(CaptureTiming.smartFrameCount(4,CaptureTiming.Mode.BALANCED,586,8_000_000)==4,"explicit burst preserved");
        check(QualityPolicy.frames(false)==1&&!QualityPolicy.enhance(false)&&QualityPolicy.sharpening(false)==0,"original quality is one frame without software processing");
        check(QualityPolicy.frames(true)==1&&!QualityPolicy.enhance(true)&&QualityPolicy.sharpening(true)==0,"clarity locked until device validation");
        check(!ImageProfile.ULTRA_HD.selectable()&&!ImageProfile.SMART_HDR.selectable()&&!ImageProfile.NIGHT_AI.selectable(),"legacy computational labels hidden");
        check(ImageProfile.restore("NIGHT_AI")==ImageProfile.NONE&&ImageProfile.restore("CINEMATIC")==ImageProfile.CINEMATIC,"legacy profile migration");
        check(ColorLut.forProfile(ImageProfile.NATURAL_PORTRAIT).apply(0xffc28f70,100)!=0xffc28f70,"portrait tone is not identity");
        check(ColorLut.forProfile(ImageProfile.CINEMATIC).apply(0xff46576b,100)!=0xff46576b,"cinematic tone is not identity");
        check(ColorLut.forProfile(ImageProfile.NIGHT_AI).apply(0xff000000,100)==0xff000000,"night preset protects black");
        check(!CaptureTiming.focusReady(true,false,200),"wait for AF");
        check(CaptureTiming.focusReady(true,true,200),"AF lock advances capture");
        check(CaptureTiming.focusReady(false,false,0),"fixed or unknown AF fallback");
        check(CaptureTiming.focusReady(true,false,650),"AF timeout is bounded");
        check(CaptureTiming.needsPrecapture(true),"flash still meters");
        check(!CaptureTiming.needsPrecapture(false),"converged AE avoids delay");
        check(!CaptureTiming.normalExposureReady(true,false,100),"quality allows brief continuous AE convergence");
        check(CaptureTiming.normalExposureReady(true,true,0),"converged AE immediate");
        check(CaptureTiming.normalExposureReady(true,false,200),"continuous AE wait bounded");
        check(CaptureTiming.normalExposureReady(false,false,0),"missing AE metadata fallback");
        check(CaptureTiming.meterTimeout(true,true)==300,"speed mode metering deadline");
        check(CaptureTiming.meterTimeout(false,true)==850,"quality mode metering deadline");
        check(CaptureTiming.meterTimeout(true,false)==1600,"flash keeps full deadline");
        check(!CaptureTiming.exposureReady(true,false,false,200),"wait for precapture");
        check(!CaptureTiming.exposureReady(true,true,true,300),"wait until precapture ends");
        check(CaptureTiming.exposureReady(true,true,false,400),"precapture completed");
        check(CaptureTiming.exposureReady(true,false,false,1250),"AE timeout is bounded");
        check(CaptureTiming.METER_TIMEOUT_MS<CaptureTiming.SHOT_TIMEOUT_MS,"metering within shot deadline");
        int[] hist=new int[256];hist[45]=1000;
        FastTone tone=new FastTone(hist);
        check(tone.active()&&tone.apply(0xff303030)>0xff303030,"fast LUT lifts shadows");
        check(tone.apply(0xff000000)==0xff000000&&tone.apply(0xffffffff)==0xffffffff,"LUT endpoints");
        check((tone.apply(0xffff3010)&0xff0000)==0xff0000,"LUT protects saturated channel");
        int[] bright=new int[256];bright[200]=1000;
        check(!new FastTone(bright).active(),"bright JPEG skipped");
        int[] ra=new int[32*32],rb=new int[32*32];
        for(int i=0;i<ra.length;i++){int v=(i*37%251);ra[i]=0xff000000|(v<<16)|(v<<8)|v;}
        for(int y=0;y<32;y++)for(int x=1;x<32;x++)rb[y*32+x]=ra[y*32+x-1];
        var alignment=ColorFusion.align(ra,rb,32,32,2);
        check(alignment.accepted()&&alignment.dx()==1&&alignment.dy()==0,"RGB alignment");
        java.util.Arrays.fill(rb,0xffffffff);
        check(!ColorFusion.align(ra,rb,32,32,2).accepted(),"mismatched frame rejected");
        check(ColorFusion.mergePixel(0xff404040,0xff464646)==0xff424242,"consistent frame fusion");
        check(ColorFusion.mergePixel(0xff404040,0xffeeeeee)==0xff404040,"motion rejection");
        check(CaptureTiming.fastPath(true,true,true,true,false),"fresh converged capture avoids redundant metering");
        check(!CaptureTiming.fastPath(false,true,true,true,false),"stale meter triggers new measurement");
        check(!CaptureTiming.fastPath(true,true,true,false,false),"flash preserves metering");
        check(!CaptureTiming.fastPath(true,false,true,true,false),"unfocused scene preserves AF");
        check(CaptureTiming.fastPath(true,false,true,true,true),"speed can use continuous AF");
        check(!CaptureTiming.fastPath(false,false,true,true,true),"speed rejects stale metering");
        check(!CaptureTiming.fastPath(true,false,false,true,true),"speed rejects unstable AE");
        check(!CaptureTiming.fastPath(true,false,true,false,true),"speed preserves flash");
        check(ImageProfile.NONE.transform(0xff123456)==0xff123456,"no filter preserves original");
        check(ImageProfile.MONO.transform(0xff808080)==0xff808080,"mono neutral");
        check(ImageProfile.WARM.transform(0xff808080)>0xff808080,"warm profile");
        check(ImageProfile.COOL.transform(0xff808080)<0xff808080,"cool profile");
        check(ImageProfile.DETAIL.transform(0xff123456)==0xff123456,"detail color identity");
        check(ImageProfile.detail(0xff808080,0xff808080,0xff808080)==0xff808080,"no synthetic flat detail");
        check(ImageProfile.detail(0xff505050,0xff606060,0xff505050)>0xff606060,"detail sharpens edge conservatively");
        for(ImageProfile profile:ImageProfile.values())check((profile.transform(0xffe0f010)>>>24)==255,"alpha preserved "+profile);
        // Compare shared hardware matrix with saved color transforms, before JPEG and scene enhancement.
        for(ImageProfile profile:ImageProfile.values()){
            float[] matrix=profile.previewMatrix();int worst=0;
            for(int r=0;r<=255;r+=17)for(int g=0;g<=255;g+=17)for(int blue=0;blue<=255;blue+=17){
                int actual=profile.transform(0xff000000|r<<16|g<<8|blue);
                for(int ch=0;ch<3;ch++){
                    int approx=ImageProfile.clamp(Math.round(matrix[ch*5]*r+matrix[ch*5+1]*g+matrix[ch*5+2]*blue+matrix[ch*5+4]));
                    worst=Math.max(worst,Math.abs(approx-((actual>>>(16-8*ch))&255)));
                }
            }
            check(worst<=1,"preview color tolerance "+profile+" max="+worst);
        }
        for(ImageProfile profile:ImageProfile.values())for(int strength:new int[]{0,25,50,75,100}){
            float[] matrix=profile.previewMatrix(strength);int[] colors={0xff000000,0xffffffff,0xffff0000,0xffe6a078,0xff317bc3};
            int[] actual=colors.clone();profile.apply(actual,actual.length,strength);
            for(int i=0;i<colors.length;i++)check(actual[i]==ImageProfile.applyMatrix(colors[i],matrix),"color parity "+profile+" "+strength+" "+i);
        }
        check(!PhotoPipeline.sharpeningRisk(800,10_000_000,1),"ISO 800 not high risk");
        check(PhotoPipeline.sharpeningRisk(801,10_000_000,1),"ISO above 800 blocks automatic sharpen");
        check(PhotoPipeline.sharpeningRisk(100,50_000_000,1),"slow exposure blocks automatic sharpen");
        check(PhotoPipeline.sharpeningStrength(1,false,100,true,true,false)==0,"smart sharpening suppressed by risk");
        check(PhotoPipeline.sharpeningStrength(1,false,100,false,true,false)==1,"safe smart sharpening");
        check(PhotoPipeline.sharpeningStrength(1,false,100,false,true,true)==0,"smart document not sharpened");
        check(PhotoPipeline.sharpeningStrength(2,false,100,true,false,false)==1,"explicit light overrides risk");
        check(PhotoPipeline.sharpeningStrength(3,false,100,true,false,false)==2,"explicit normal overrides risk");
        check(PhotoPipeline.sharpeningStrength(3,true,20,true,true,false)==1,"manual detail single bounded pass");
        check(PhotoPipeline.sharpeningStrength(1,true,100,true,true,false)==1,"explicit detail overrides risk");
        check(PhotoPipeline.sharpeningStrength(0,true,100,true,true,false)==0,"off overrides detail");
        check(PhotoPipeline.sharpeningStrength(1,true,0,true,true,false)==0,"zero filter strength disables detail");
        check(VideoLimits.encodingBitrate(1280,720,30)==8_000_000,"720p bitrate");
        check(VideoLimits.encodingBitrate(1920,1080,30)==16_000_000,"1080p30 bitrate");
        check(VideoLimits.encodingBitrate(1080,1920,60)==24_000_000,"1080p60 bitrate");
        check(VideoLimits.encodingBitrate(7680,4320,60)==40_000_000,"high resolution bitrate capped");
        check(VideoLimits.fileLimit(VideoLimits.RESERVE)==0,"reject insufficient storage");
        check(VideoLimits.fileLimit(VideoLimits.RESERVE+VideoLimits.MIN_FILE)==VideoLimits.MIN_FILE,"reserve protected");
        check(VideoLimits.fileLimit(Long.MAX_VALUE)==VideoLimits.MAX_FILE,"recording file cap");
        check(VideoLimits.durationMs(0)==60_000&&VideoLimits.durationMs(99)==1_200_000,"duration bounds");
        check(VideoLimits.lowSpace(VideoLimits.RESERVE)&&!VideoLimits.lowSpace(VideoLimits.RESERVE+1),"low storage threshold");
        check(CaptureTiming.meterTimeout(CaptureTiming.Mode.FAST,true)<CaptureTiming.meterTimeout(CaptureTiming.Mode.BALANCED,true)
            &&CaptureTiming.meterTimeout(CaptureTiming.Mode.BALANCED,true)<CaptureTiming.meterTimeout(CaptureTiming.Mode.QUALITY,true),"three distinct capture budgets");
        check(!CaptureTiming.focusReady(CaptureTiming.Mode.BALANCED,true,false,300)&&CaptureTiming.focusReady(CaptureTiming.Mode.BALANCED,true,false,350),"balanced waits briefly for focus");
        check(CaptureTiming.meterTimeout(CaptureTiming.Mode.BALANCED,false)==CaptureTiming.METER_TIMEOUT_MS,"balanced preserves flash metering");
        check(PhotoPipeline.motionRisk(20_000_000,2)&&!PhotoPipeline.motionRisk(20_000_000,1),"motion warning accounts for zoom");
        int[] blackHist=new int[256];blackHist[4]=1000;check(!new FastTone(blackHist).active(),"near black noise not amplified");
        int[] balancedHist=new int[256];balancedHist[32]=300;balancedHist[140]=600;balancedHist[220]=100;
        check(!new FastTone(balancedHist).active(),"balanced median avoids global brightening");
        check(tone.apply(0xff080808)==0xff080808&&tone.apply(0xffe0e0e0)==0xffe0e0e0,"tone protects deepest shadows and highlights");
        int samplePixel=0xff805060,filtered=ImageProfile.VIVID.transform(samplePixel);
        check(PhotoPipeline.mix(samplePixel,filtered,0)==samplePixel&&PhotoPipeline.mix(samplePixel,filtered,100)==filtered,"filter intensity endpoints");
        int[] flatRow={0xff808080,0xff808080,0xff808080};
        check(PhotoPipeline.sharpen(flatRow,flatRow,flatRow,1,2)==flatRow[1],"2D sharpen preserves flat regions");
        int[] darkRow={0xff444444,0xff444444,0xff444444},gradRow={0xff666666,0xff777777,0xff888888},lightRow={0xff999999,0xff999999,0xff999999};
        check(PhotoPipeline.sharpen(darkRow,gradRow,lightRow,1,0)==gradRow[1],"sharpening off");
        int[] skinRow={0xffb08060,0xffb08060,0xffb08060};
        check(PhotoPipeline.sharpen(darkRow,skinRow,lightRow,1,2)==skinRow[1],"skin protection");
        int[] shadowRow={0xff202020,0xff303030,0xff202020};check(PhotoPipeline.sharpen(shadowRow,shadowRow,shadowRow,1,2)==shadowRow[1],"shadow noise protection");
        int[] lower={0xff707070,0xff707070,0xff707070},midRow={0xff707070,0xff909090,0xffa0a0a0},upper={0xffa0a0a0,0xffa0a0a0,0xffa0a0a0};
        int sharpened=PhotoPipeline.sharpen(lower,midRow,upper,1,2);
        check(FastTone.luma(sharpened)>=112&&FastTone.luma(sharpened)<=160&&Math.abs(FastTone.luma(sharpened)-144)<=6,"2D sharpening bounded local extrema");
        int[] vTop={0xff606060,0xff606060,0xff606060},vMid={0xff808080,0xff808080,0xff808080},vBottom={0xff909090,0xff909090,0xff909090};
        int vertical=PhotoPipeline.sharpen(vTop,vMid,vBottom,1,2);
        int[] rotated={0xff606060,0xff808080,0xff909090};
        check(vertical==PhotoPipeline.sharpen(rotated,rotated,rotated,1,2)&&vertical>vMid[1],"vertical and horizontal moderate edge treated equally");
        int[] maskA=new int[32*32],maskB=new int[32*32];java.util.Arrays.fill(maskA,0xff555555);java.util.Arrays.fill(maskB,0xff555555);
        for(int y=8;y<16;y++)for(int x=8;x<16;x++)maskB[y*32+x]=0xffdddddd;
        boolean[] mask=ColorFusion.motionMask(maskA,maskB,32,32,0,0);
        check(mask[0]&&!mask[10*32+10]&&mask[31*32+31],"patch motion rejection");
        float[] identity=ImageProfile.WARM.previewMatrix(0);
        check(identity[0]==1&&identity[6]==1&&identity[12]==1&&identity[4]==0&&identity[14]==0,"preview filter off equals identity");
        HdrFusion hdr=new HdrFusion(4);
        check(hdr.normalized(0xff808080)>0xff808080,"exposure normalization");
        check(hdr.merge(0xff505050,0xff303030)==0xff505050,"HDR preserves midtones");
        check(hdr.merge(0xffeeeeee,0xff101010)==0xffeeeeee,"HDR rejects gross motion");
        check(hdr.merge(0xffffffff,0xffababab)!=0xffffffff,"HDR highlight rolloff");
        try{new HdrFusion(Double.NaN);throw new AssertionError("invalid exposure ratio");}catch(IllegalArgumentException ex){check(true,"HDR validates exposure");}
        int[] flat=new int[16];java.util.Arrays.fill(flat,0xff808080);
        var stats=SceneAnalysis.analyze(flat,4,4,true);
        check(stats.histogram()[16]==16&&stats.sharpness()==0,"flat luminance histogram");
        check(java.util.Arrays.stream(stats.peaking()).allMatch(n->n==0),"no edges in flat image");
        flat[5]=0xffffffff;check(SceneAnalysis.analyze(flat,4,4,true).sharpness()>0,"local edge analysis");
        LatencyStats timings=new LatencyStats(3);
        check(timings.summary().count()==0,"no timing without samples");
        timings.add(100);timings.add(40);timings.add(80);timings.add(60);
        var summary=timings.summary();check(summary.count()==3&&summary.p50()==60&&summary.p95()==80&&summary.max()==80,"bounded rolling percentiles");
        int[] soft=new int[64],sharp=new int[64];java.util.Arrays.fill(soft,0xff808080);
        for(int i=0;i<64;i++){int v=(i%8<4)?65:191;sharp[i]=0xff000000|(v<<16)|(v<<8)|v;}
        check(SceneAnalysis.preferSecond(soft,sharp,8,8),"clearer comparable second frame");
        check(!SceneAnalysis.preferSecond(sharp,soft,8,8),"blurred second frame rejected");
        for(int sensor:new int[]{0,90,180,270})for(int display:new int[]{0,90,180,270}){
            int vw=display%180==0?360:800,vh=display%180==0?800:360;
            float[] scale=PreviewGeometry.scale(sensor,display,960,720,vw,vh);
            float nw=vw*scale[0],nh=vh*scale[1],ratio=sensor%180==0?960f/720:720f/960;
            float visibleW=display%180==0?nw:nh,visibleH=display%180==0?nh:nw;
            check(Math.abs(nw/nh-ratio)<.0001&&visibleW>=vw-.01&&visibleH>=vh-.01,"preview "+sensor+"/"+display);
        }
        check(java.util.Arrays.equals(PreviewGeometry.sensorPoint(90,false,0,0),new float[]{0,1}),"rear tap geometry");
        check(java.util.Arrays.equals(PreviewGeometry.sensorPoint(90,true,0,0),new float[]{0,0}),"front tap mirror");
        float[] center=PreviewGeometry.cropPoint(.5f,.5f,4000,3000,1920,1080);
        check(center[0]==.5f&&center[1]==.5f,"crop preserves center");
        check(PreviewGeometry.cropPoint(0,0,4000,3000,1920,1080)[1]>.1f,"wide stream maps inside sensor crop");
        long mib=1024L*1024;
        check(!ProcessingBudget.allows(13_000_000,80*mib,128*mib,1),"low heap skips full decode");
        check(ProcessingBudget.allows(8_000_000,128*mib,256*mib,1),"moderate heap allows single frame");
        check(!ProcessingBudget.allows(8_000_000,128*mib,256*mib,2),"moderate heap skips fusion");
        check(ProcessingBudget.allows(13_000_000,300*mib,512*mib,2),"large heap allows fusion");
        check(!ProcessingBudget.allows(16_000_000,400*mib,512*mib,1),"resolution cap enforced");
        check(!ProcessingBudget.allows(0,400*mib,512*mib,1),"invalid dimensions rejected");
        LatencyStats profileTimings=new LatencyStats(100);
        check(profileTimings.summary().count()==0,"empty performance samples");
        for(int i=1;i<=110;i++)profileTimings.add(i);
        check(profileTimings.summary().count()==100&&profileTimings.summary().p50()==60&&profileTimings.summary().p95()==105&&profileTimings.summary().max()==110,"bounded p50/p95 performance samples");
        check(java.util.Arrays.equals(AspectFrame.crop(4000,3000,1),new int[]{500,0,3000,3000}),"square crop centered");
        check(java.util.Arrays.equals(AspectFrame.crop(3000,4000,2),new int[]{375,0,2250,4000}),"portrait 9:16");
        check(java.util.Arrays.equals(AspectFrame.crop(4000,3000,3),new int[]{0,115,4000,2769}),"landscape 13:9 crop");
        check(java.util.Arrays.equals(AspectFrame.crop(4000,3000,0),new int[]{0,0,4000,3000}),"native 4:3 preserved");
        check(ColorLut.selectionStrength(ImageProfile.CINEMATIC,0)==80,"new filter recovers zero intensity");
        check(ColorLut.selectionStrength(ImageProfile.NONE,0)==0,"original stays off");
        check(ColorLut.selectionStrength(ImageProfile.WARM,34)==34,"nonzero intensity preserved");
        int[] lookChart={0xff606060,0xff808080,0xff476dab,0xffba956f,0xff315b3c,0xffb44538};
        for(ImageProfile look:new ImageProfile[]{ImageProfile.WARM,ImageProfile.COOL,ImageProfile.VIVID,ImageProfile.FILM,ImageProfile.CINEMATIC}){
            ColorLut lut=ColorLut.forProfile(look);int maximum=0;
            for(int pixel:lookChart){
                int mapped=lut.apply(pixel,70);
                for(int channel=0;channel<=16;channel+=8)maximum=Math.max(maximum,Math.abs((pixel>>>channel&255)-(mapped>>>channel&255)));
            }
            check(maximum>=10,"visible exact look at 70 percent "+look);
            if(look!=ImageProfile.FILM)check(lut.apply(0xffffffff,70)==0xffffffff,"white preserved "+look);
        }
        // Original 17³ table, five looks, fixed atlas orientation and interpolation parity.
        int[] chart={0xff000000,0xffffffff,0xff808080,0xff734c39,0xffc28f70,0xff627a9d,0xff576c43,0xffd7c6a9,0xff2671b2,0xffb83529};
        for(ImageProfile profile:ImageProfile.values()){
            ColorLut lut=ColorLut.forProfile(profile);
            check(lut.atlasPixels().length==17*17*17,"shared atlas size "+profile);
            for(int pixel:chart){
                check(lut.apply(pixel,0)==pixel,"LUT off "+profile);
                check(lut.apply(pixel,70)==PhotoPipeline.mix(pixel,lut.apply(pixel,100),70),"strength mix "+profile);
            }
            int[] atlas=lut.atlasPixels();java.util.Random random=new java.util.Random(0xAD45A);
            for(int i=0;i<256;i++){
                int pixel=0xff000000|random.nextInt(1<<24),actual=lut.apply(pixel,70);
                int[] base=new int[3];double[] frac=new double[3];
                for(int ch=0;ch<3;ch++){double v=(pixel>>>(16-8*ch)&255)*16/255.0;base[ch]=Math.min(15,(int)v);frac[ch]=v-base[ch];}
                for(int ch=0;ch<3;ch++){
                    double expected=0;
                    for(int r=0;r<=1;r++)for(int g=0;g<=1;g++)for(int blue=0;blue<=1;blue++){
                        int idx=(base[1]+g)*289+(base[2]+blue)*17+base[0]+r;
                        expected+=(atlas[idx]>>>(16-8*ch)&255)*(r==1?frac[0]:1-frac[0])*(g==1?frac[1]:1-frac[1])*(blue==1?frac[2]:1-frac[2]);
                    }
                    expected=.7*expected+.3*(pixel>>>(16-8*ch)&255);
                    check(Math.abs((actual>>>(16-8*ch)&255)-expected)<=2,"trilinear parity "+profile);
                }
            }
        }
        check(ColorLut.forProfile(ImageProfile.SOFT).apply(0xff000000,100)==0xff0e0a06,"soft lifted black endpoint");
        check(ColorLut.forProfile(ImageProfile.SOFT).apply(0xffffffff,100)==0xffffffff,"soft white endpoint");
        check(ColorLut.DEFAULT_STRENGTH==80,"default look strength");
        check(java.util.Arrays.stream(ImageProfile.selectableLooks()).allMatch(p->p.selectable()),"only true color looks in picker");
        for(ImageProfile mode:new ImageProfile[]{ImageProfile.ULTRA_HD,ImageProfile.SMART_HDR,ImageProfile.NIGHT_AI}){
            check(!ColorLut.active(mode,80),"capture mode is not a color filter "+mode);
            check(ColorLut.forProfile(mode).apply(0xff536c85,80)==0xff536c85,"capture preset leaves color unchanged "+mode);
        }
        for(ImageProfile look:ImageProfile.selectableLooks()){
            if(look==ImageProfile.NONE||!look.selectable())continue;
            int maximum=0;
            for(int pixel:chart){
                int mapped=ColorLut.forProfile(look).apply(pixel,80);
                for(int colorShift=0;colorShift<=16;colorShift+=8)maximum=Math.max(maximum,Math.abs((pixel>>>colorShift&255)-(mapped>>>colorShift&255)));
                check((mapped>>>24)==(pixel>>>24),"alpha preserved "+look);
            }
            check(maximum>=4,"visible look at 80 percent "+look);
        }
        check(ColorLut.forProfile(ImageProfile.WARM).apply(0xff253049,70)!=0xff253049,"warm shadows visibly colored");
        check(ColorLut.forProfile(ImageProfile.COOL).apply(0xffdbe5e8,70)!=0xffdbe5e8,"cool highlights visibly colored");
        check(ColorLut.forProfile(ImageProfile.FILM).apply(0xff000000,100)==0xff0c0c0c,"film lifted black");
        check(ColorLut.forProfile(ImageProfile.FILM).apply(0xffffffff,100)==0xfff2f2f2,"film highlight rolloff");
        int warm=ColorLut.forProfile(ImageProfile.WARM).apply(0xff808080,100);
        int cool=ColorLut.forProfile(ImageProfile.COOL).apply(0xff808080,100);
        check((warm>>>16&255)>140&&(warm&255)<120,"strong warm midtone");
        check((cool>>>16&255)<120&&(cool&255)>135,"strong cool midtone");
        check(!MultiFrameAverage.agrees(0xff808080,0xffa0a0a0),"moving pixel rejected");
        check(MultiFrameAverage.agrees(0xff808080,0xff858585),"small noise accepted");
        check(MultiFrameAverage.average(0xff808080,new int[]{0xff808080,0xff808080,0xff808080},3)==0xff808080,"identical frames preserved");
        check(MultiFrameAverage.average(0xff646464,new int[]{0xff686868,0xff6c6c6c,0xff707070},3)==0xff6a6a6a,"four-frame average");
        check(MultiFrameAverage.average(0xff123456,new int[3],0)==0xff123456,"reference only");
        check(ProcessingBudget.allows(12_000_000,400*mib,512*mib,4),"four frames with headroom");
        check(!ProcessingBudget.allows(12_000_000,160*mib,256*mib,4),"four frame memory gate");
        check(!ProcessingBudget.allows(12_000_000,400*mib,512*mib,5),"five frames prohibited");
        int[] zebras=SceneAnalysis.zebra(new int[]{0xffffffff,0xff808080,0xff000000,0xffffffff},2,2);
        check(zebras[0]!=0&&zebras[1]==0&&zebras[2]==0,"zebra only bright sampled pixels");
        check(VideoLimits.avcBitrate(1920,1080,30,2)==16_000_000&&VideoLimits.avcBitrate(1920,1080,30,0)==16_000_000,"fixed target independent of old compression tier");
        check(VideoLimits.avcBitrate(7680,4320,60,2)==40_000_000,"video bitrate hard cap");
        jpegPrivacyChecks();
        System.out.println("Passed "+checks+" checks");
    }
    private static void jpegPrivacyChecks() throws Exception {
        var image=new java.awt.image.BufferedImage(16,12,java.awt.image.BufferedImage.TYPE_INT_RGB);
        for(int y=0;y<12;y++)for(int x=0;x<16;x++)image.setRGB(x,y,0xff000000|x*15<<16|y*20<<8|100);
        var original=new java.io.ByteArrayOutputStream();
        javax.imageio.ImageIO.write(image,"jpeg",original);
        byte[] raw=original.toByteArray();
        var tagged=new java.io.ByteArrayOutputStream();tagged.write(raw,0,2);
        byte[] secret="GPS-SECRET".getBytes(java.nio.charset.StandardCharsets.US_ASCII);
        for(int marker:new int[]{225,237,254}){
            tagged.write(new byte[]{(byte)255,(byte)marker,0,(byte)(secret.length+2)});tagged.write(secret);
        }
        byte[] fake="ICC_PROFILE\0\u0001\u0001GPS-SECRET".getBytes(java.nio.charset.StandardCharsets.ISO_8859_1);
        tagged.write(new byte[]{(byte)255,(byte)226,0,(byte)(fake.length+2)});tagged.write(fake);
        tagged.write(raw,2,raw.length-2);tagged.write(secret);
        var sanitized=new java.io.ByteArrayOutputStream();
        JpegPrivacy.write(tagged.toByteArray(),sanitized,6);
        byte[] result=sanitized.toByteArray();
        check(!new String(result,java.nio.charset.StandardCharsets.ISO_8859_1).contains("GPS-SECRET"),"private metadata and trailing bytes removed");
        check((result[4]&255)==0&&(result[5]&255)==34&&(result[31]&255)==6,"orientation retained in new EXIF");
        var before=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(raw));
        var after=javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(result));
        check(java.util.Arrays.equals(before.getRGB(0,0,16,12,null,0,16),after.getRGB(0,0,16,12,null,0,16)),"JPEG pixels unchanged without recompress");
        byte[] icc=java.awt.color.ICC_Profile.getInstance(java.awt.color.ColorSpace.CS_sRGB).getData();
        var withIcc=new java.io.ByteArrayOutputStream();withIcc.write(raw,0,2);int len=icc.length+16;
        withIcc.write(new byte[]{(byte)255,(byte)226,(byte)(len>>>8),(byte)len});
        withIcc.write(new byte[]{'I','C','C','_','P','R','O','F','I','L','E',0,1,1});withIcc.write(icc);withIcc.write(raw,2,raw.length-2);
        var cleanIcc=new java.io.ByteArrayOutputStream();JpegPrivacy.write(withIcc.toByteArray(),cleanIcc,1);
        check(new String(cleanIcc.toByteArray(),java.nio.charset.StandardCharsets.ISO_8859_1).contains("ICC_PROFILE"),"valid ICC color profile retained");
        try{JpegPrivacy.write(java.util.Arrays.copyOf(raw,raw.length-1),new java.io.ByteArrayOutputStream(),1);throw new AssertionError("truncation accepted");}
        catch(java.io.IOException expected){check(true,"truncated JPEG rejected");}
    }
}
