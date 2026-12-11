package com.adasa.camera;

import android.content.*;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import com.adasa.core.FastTone;
import com.adasa.core.ImageProfile;
import com.adasa.core.HdrFusion;
import com.adasa.core.SceneAnalysis;
import com.adasa.core.ColorFusion;
import com.adasa.core.JpegPrivacy;
import com.adasa.core.ProcessingBudget;
import com.adasa.core.PhotoPipeline;
import com.adasa.core.ColorLut;
import java.util.function.Consumer;
import java.io.*;
import java.util.UUID;

final class PhotoStore {
    record Result(Uri original,Uri improved,String status){}
    static void cleanCache(Context c){
        // Only our enhancement temporary files; never user media.
        File[] files=c.getCacheDir().listFiles((dir,name)->name.startsWith("adasa-enhanced-")&&name.endsWith(".jpg"));
        long old=System.currentTimeMillis()-24L*60*60*1000;
        if(files!=null)for(File f:files)if(f.lastModified()<old)f.delete();
    }
    static Result save(Context c,byte[] jpeg,byte[] second,boolean enhance,ImageProfile profile,boolean keepOriginal,double hdrRatio,Consumer<Uri> originalReady) throws IOException {
        return save(c,jpeg,second,null,enhance,profile,100,1,keepOriginal,hdrRatio,originalReady);
    }
    static Result save(Context c,byte[] jpeg,byte[] second,byte[] third,boolean enhance,ImageProfile profile,int strength,int sharpening,boolean keepOriginal,double hdrRatio,Consumer<Uri> originalReady) throws IOException {
        return save(c,jpeg,second,third,enhance,profile,strength,sharpening,keepOriginal,hdrRatio,null,1f,false,false,originalReady);
    }
    static Result save(Context c,byte[] jpeg,byte[] second,byte[] third,boolean enhance,ImageProfile profile,int strength,int sharpening,boolean keepOriginal,double hdrRatio,CaptureMetadata actual,float zoom,boolean burstRisk,boolean useLut,Consumer<Uri> originalReady) throws IOException {
        int captured=1+(second==null?0:1)+(third==null?0:1);
        String name="ADASA_"+System.currentTimeMillis()+"_"+UUID.randomUUID().toString().substring(0,6);
        int orientation=new ExifInterface(new ByteArrayInputStream(jpeg)).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
        Uri original=write(c,name+"_original.jpg",out->JpegPrivacy.write(jpeg,out,orientation));
        originalReady.accept(original);
        final boolean applyProfile=ColorLut.active(profile,strength);
        if(applyProfile){enhance=false;sharpening=0;}
        else if(profile!=ImageProfile.DETAIL||strength<=0)profile=ImageProfile.NONE;
        if(!enhance&&profile==ImageProfile.NONE&&second==null&&third==null&&sharpening<2)return new Result(original,null,"تم حفظ إطار واحد، بدون معالجة");
        Bitmap bitmap=null,extra=null;
        try{
            boolean risky=burstRisk||CaptureMetadata.sharpeningRisk(jpeg,actual,zoom)
                ||(second!=null&&CaptureMetadata.sharpeningRisk(second,null,zoom))
                ||(third!=null&&CaptureMetadata.sharpeningRisk(third,null,zoom));
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,bounds);
            long pixelCount=(long)bounds.outWidth*bounds.outHeight;
            if(bounds.outWidth<=0||bounds.outHeight<=0||pixelCount>ProcessingBudget.MAX_PIXELS)return new Result(original,null,"حُفظ الأصل؛ الدقة تتجاوز حد المعالجة");
            FastTone tone=null;
            if(enhance){
                if(!hasBudget(c,pixelCount/64+1,1))return new Result(original,null,"حُفظ الأصل؛ ذاكرة التحليل محدودة");
                // Analyze a small decode first; normal well-exposed images never need a full decode.
                BitmapFactory.Options sample=new BitmapFactory.Options();sample.inSampleSize=8;
                Bitmap small=BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,sample);
                if(small==null)return new Result(original,null,"حُفظ الأصل؛ تعذر التحليل");
                int[] hist=new int[256];try{
                    int[] row=new int[small.getWidth()];
                    for(int y=small.getHeight()/20;y<small.getHeight()-small.getHeight()/20;y+=2){
                        small.getPixels(row,0,row.length,0,y,row.length,1);
                        for(int x=row.length/20;x<row.length-row.length/20;x+=2)hist[FastTone.luma(row[x])]++;
                    }
                }finally{small.recycle();}
                tone=new FastTone(hist);
            }
            // A third compressed candidate is considered only when it is safe to decode a tiny preview.
            // Select the better aligned candidate without allocating three full-resolution bitmaps.
            if(third!=null&&hdrRatio==0&&thermalAllows(c)&&hasBudget(c,pixelCount/64+1,1)){
                try{second=chooseCandidate(jpeg,second,third);}catch(Exception|OutOfMemoryError ignored){}
            }
            boolean wantsFusion=second!=null;
            boolean canFuse=wantsFusion&&hasBudget(c,pixelCount,2)&&thermalAllows(c);
            if((!enhance||!tone.active())&&!canFuse&&profile==ImageProfile.NONE&&sharpening<2&&!(enhance&&sharpening==1&&!risky))return new Result(original,null,wantsFusion?"حُفظ الأصل؛ تخطي الدمج بسبب الذاكرة أو الحرارة":"حُفظت الصورة؛ الإضاءة متوازنة");
            if(!hasBudget(c,pixelCount,1))return new Result(original,null,"حُفظ الأصل؛ ذاكرة المعالجة محدودة");
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inMutable=true;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;opts.inPreferredColorSpace=ColorSpace.get(ColorSpace.Named.SRGB);
            bitmap=BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,opts);
            if(bitmap==null)return new Result(original,null,"حُفظ الأصل؛ تعذر التحسين");
            int w=bitmap.getWidth(),h=bitmap.getHeight();
            int dx=0,dy=0,maskW=0,maskH=0;boolean[] motionMask=null;boolean fused=false,selectedSecond=false;byte[] metadataSource=jpeg;HdrFusion hdr=hdrRatio>=1.4&&hdrRatio<=8?new HdrFusion(hdrRatio):null;
            if(canFuse&&hasBudget(c,pixelCount,1)&&thermalAllows(c)){
                BitmapFactory.Options extraBounds=new BitmapFactory.Options();extraBounds.inJustDecodeBounds=true;
                BitmapFactory.decodeByteArray(second,0,second.length,extraBounds);
                if(extraBounds.outWidth!=w||extraBounds.outHeight!=h)canFuse=false;
            }else canFuse=false;
            if(canFuse){
                try{
                    extra=BitmapFactory.decodeByteArray(second,0,second.length,opts);
                    if(extra!=null&&extra.getWidth()==w&&extra.getHeight()==h){
                        int aw=Math.max(16,Math.min(128,w)),ah=Math.max(16,Math.min(128,h));
                        int[] a=samplePixels(bitmap,aw,ah),b=samplePixels(extra,aw,ah);
                        if(hdr!=null)for(int i=0;i<b.length;i++)b[i]=hdr.normalized(b[i]);
                        ColorFusion.Alignment al=ColorFusion.align(a,b,aw,ah,3);
                        if(al.accepted()){
                            dx=Math.round(al.dx()*w/(float)aw);dy=Math.round(al.dy()*h/(float)ah);
                            // Refine sub-thumbnail offsets cheaply using sparse full-resolution samples.
                            int step=Math.max(1,Math.max(w/aw,h/ah)/2);
                            double best=alignmentError(bitmap,extra,dx,dy,hdr);
                            while(step>=1){
                                int nx=dx,ny=dy;
                                for(int oy=-1;oy<=1;oy++)for(int ox=-1;ox<=1;ox++){
                                    int tx=dx+ox*step,ty=dy+oy*step;
                                    double err=alignmentError(bitmap,extra,tx,ty,hdr);
                                    if(err<best){best=err;nx=tx;ny=ty;}
                                }
                                dx=nx;dy=ny;if(step==1)break;step=Math.max(1,step/2);
                            }
                            fused=best<=12;
                            if(fused){
                                maskW=aw;maskH=ah;
                                motionMask=ColorFusion.motionMask(a,b,aw,ah,Math.round(dx*aw/(float)w),Math.round(dy*ah/(float)h));
                            }
                        }
                        if(!fused&&hdr==null&&al.error()<=20&&SceneAnalysis.preferSecond(a,b,aw,ah)){Bitmap previous=bitmap;bitmap=extra;extra=previous;selectedSecond=true;metadataSource=second;}
                    }
                }catch(Exception|OutOfMemoryError ignored){fused=false;}
                if(!fused&&extra!=null){extra.recycle();extra=null;}
            }
            if((!enhance||!tone.active())&&!fused&&!selectedSecond&&profile==ImageProfile.NONE&&sharpening<2&&!(enhance&&sharpening==1&&!risky))return new Result(original,null,canFuse?"حُفظ الأصل؛ لم يتطابق الإطار الإضافي":"حُفظ الأصل؛ تخطي الدمج بسبب الذاكرة أو الحرارة أو اختلاف الدقة");
            // Bulk strip IO and integer LUT replace per-pixel Bitmap.getPixel/double operations.
            long changedFusion=0,changedColor=0;boolean applyTone=enhance&&tone.active();
            ColorLut lut=applyProfile?ColorLut.forProfile(profile):null;
            final int strip=24;int[] pixels=new int[w*strip],other=fused?new int[w*strip]:null;
            for(int y=0;y<h;y+=strip){
                int rows=Math.min(strip,h-y);bitmap.getPixels(pixels,0,w,0,y,w,rows);
                if(fused){
                    int first=Math.max(0,y+dy),last=Math.min(h,y+dy+rows);
                    if(last>first){
                        extra.getPixels(other,0,w,0,first,w,last-first);
                        for(int j=0;j<rows;j++){
                            int sy=y+j+dy;if(sy<first||sy>=last)continue;
                            for(int x=Math.max(0,-dx);x<Math.min(w,w-dx);x++){
                                if(motionMask!=null&&!motionMask[Math.min(maskH-1,(y+j)*maskH/h)*maskW+Math.min(maskW-1,x*maskW/w)])continue;
                                int i=j*w+x;int value=other[(sy-first)*w+x+dx],before=pixels[i];pixels[i]=hdr==null?ColorFusion.mergePixel(before,value):hdr.merge(before,value);if(before!=pixels[i])changedFusion++;
                            }
                        }
                    }
                }
                if(applyTone||applyProfile)for(int i=0;i<w*rows;i++){
                    int before=pixels[i],after=applyTone?tone.apply(before):before;
                    if(lut!=null)after=lut.apply(after,strength);
                    if(after!=before)changedColor++;pixels[i]=after;
                }
                bitmap.setPixels(pixels,0,w,0,y,w,rows);
            }
            if(extra!=null){extra.recycle();extra=null;}
            int effectiveSharpening=PhotoPipeline.sharpeningStrength(sharpening,profile==ImageProfile.DETAIL,strength,risky,
                enhance,profile==ImageProfile.DOCUMENT);
            long sharpened=sharpenRows(bitmap,effectiveSharpening);
            if(fused&&changedFusion==0)fused=false;
            if(changedColor==0&&changedFusion==0&&sharpened==0&&!selectedSecond)
                return new Result(original,null,"حُفظ الأصل؛ لم يلزم تحسين");
            // Encode straight into a pending MediaStore item; avoid a second full JPEG copy.
            Uri improved=writeEnhanced(c,name+(ColorLut.active(profile,strength)?"_filtered.jpg":"_enhanced.jpg"),bitmap,metadataSource);
            return new Result(original,improved,(fused?(hdr!=null?"حُفظت نتيجة حماية الإضاءة والأصل":"حُفظت نتيجة الدمج والأصل"):selectedSecond?"حُفظ الأصل واللقطة الأوضح":wantsFusion?"حُفظ الأصل والتحسين الفردي دون دمج":"حُفظ الأصل والنسخة المحسّنة")
                +"؛ "+captured+" إطارات، دُمج "+(fused?2:1)+"، "+(!applyProfile?"بدون مظهر":profile.label+" "+strength+"%"));
        }catch(Exception|OutOfMemoryError e){return new Result(original,null,"حُفظ الأصل؛ تعذر التحسين");}
        finally{if(bitmap!=null)bitmap.recycle();if(extra!=null)extra.recycle();}
    }
    /** Retry only the requested color look, independently of burst/analysis/sharpening. Never overwrite the original. */
    static Result saveOriginal(Context c,byte[] jpeg,ImageProfile profile,int intensity,Consumer<Uri> originalReady)throws IOException{
        int orientation=new ExifInterface(new ByteArrayInputStream(jpeg)).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
        String name="ADASA_"+System.currentTimeMillis()+"_"+UUID.randomUUID().toString().substring(0,6);
        Uri original=write(c,name+"_original.jpg",out->JpegPrivacy.write(jpeg,out,orientation));
        originalReady.accept(original);
        return ensureFilter(c,new Result(original,null,"حُفظ JPEG الأصلي دون إعادة ضغط"),profile,intensity);
    }
    static Result ensureFilter(Context c,Result saved,ImageProfile profile,int strength){
        if(!ColorLut.active(profile,strength)||saved.improved()!=null)return saved;
        Bitmap image=null;
        try{
            image=ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(),saved.original()),(decoder,info,source)->{
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                if(!hasBudget(c,(long)w*h,1))throw new IllegalArgumentException("full-resolution filter budget");
                decoder.setTargetSize(w,h);decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);decoder.setMutableRequired(true);
                decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
            });
            int w=image.getWidth(),h=image.getHeight(),strip=Math.min(24,h);int[] pixels=new int[w*strip];ColorLut lut=ColorLut.forProfile(profile);
            for(int y=0;y<h;y+=strip){
                int rows=Math.min(strip,h-y),count=w*rows;
                image.getPixels(pixels,0,w,0,y,w,rows);
                for(int i=0;i<count;i++)pixels[i]=lut.apply(pixels[i],strength);
                image.setPixels(pixels,0,w,0,y,w,rows);
            }
            Bitmap output=image;
            Uri edited=write(c,"ADASA_"+UUID.randomUUID()+"_filtered.jpg",stream->{if(!output.compress(Bitmap.CompressFormat.JPEG,96,stream))throw new IOException("encode");});
            return new Result(saved.original(),edited,saved.status()+"؛ تم تطبيق الفلتر بالدقة الأصلية");
        }catch(Exception|OutOfMemoryError error){return new Result(saved.original(),null,saved.status()+"؛ تعذر تطبيق الفلتر بالدقة الأصلية — الأصل محفوظ");}
        finally{if(image!=null)image.recycle();}
    }
    static long sharpenRows(Bitmap image,int strength){
        int w=image.getWidth(),h=image.getHeight();if(strength<=0||w<3||h<3)return 0;
        int[] top=new int[w],row=new int[w],bottom=new int[w],out=new int[w];long changed=0;
        image.getPixels(top,0,w,0,0,w,1);image.getPixels(row,0,w,0,1,w,1);
        for(int y=1;y<h-1;y++){
            image.getPixels(bottom,0,w,0,y+1,w,1);out[0]=row[0];out[w-1]=row[w-1];
            for(int x=1;x<w-1;x++){out[x]=PhotoPipeline.sharpen(top,row,bottom,x,strength);if(out[x]!=row[x])changed++;}
            image.setPixels(out,0,w,0,y,w,1);int[] old=top;top=row;row=bottom;bottom=old;
        }
        return changed;
    }
    private static int[] thumbnail(byte[] jpeg){
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=16;
        Bitmap image=BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,opts);if(image==null)throw new IllegalArgumentException("jpeg");
        try{return samplePixels(image,96,96);}finally{image.recycle();}
    }
    private static byte[] chooseCandidate(byte[] base,byte[] second,byte[] third){
        if(second==null)return third;
        int[] a=thumbnail(base),b=thumbnail(second),c=thumbnail(third);
        var ab=ColorFusion.align(a,b,96,96,3);var ac=ColorFusion.align(a,c,96,96,3);
        if(ac.accepted()&&(!ab.accepted()||ac.error()+1<ab.error()||ac.error()<=ab.error()+1&&SceneAnalysis.preferSecond(b,c,96,96)))return third;
        return second;
    }
    static boolean hasBudget(Context c,long pixels,int bitmaps){
        android.app.ActivityManager am=c.getSystemService(android.app.ActivityManager.class);
        if(am!=null){android.app.ActivityManager.MemoryInfo info=new android.app.ActivityManager.MemoryInfo();am.getMemoryInfo(info);if(info.lowMemory)return false;}
        Runtime rt=Runtime.getRuntime();return ProcessingBudget.allows(pixels,rt.maxMemory()-(rt.totalMemory()-rt.freeMemory()),rt.maxMemory(),bitmaps);
    }
    static boolean thermalAllows(Context c){
        android.os.PowerManager pm=c.getSystemService(android.os.PowerManager.class);
        return pm!=null&&pm.getCurrentThermalStatus()<android.os.PowerManager.THERMAL_STATUS_SEVERE;
    }
    static int[] samplePixels(Bitmap image,int w,int h){
        Bitmap small=Bitmap.createScaledBitmap(image,w,h,true);
        int[] pixels=new int[w*h];small.getPixels(pixels,0,w,0,0,w,h);if(small!=image)small.recycle();return pixels;
    }
    static double alignmentError(Bitmap a,Bitmap b,int dx,int dy,HdrFusion hdr){
        int w=a.getWidth(),h=a.getHeight(),n=0;long sum=0;
        for(int y=h/10;y<h*9/10;y+=Math.max(1,h/22))for(int x=w/10;x<w*9/10;x+=Math.max(1,w/22)){
            int xx=x+dx,yy=y+dy;if(xx<0||xx>=w||yy<0||yy>=h)continue;
            int v=b.getPixel(xx,yy);sum+=Math.abs(FastTone.luma(a.getPixel(x,y))-FastTone.luma(hdr==null?v:hdr.normalized(v)));n++;
        }
        return n==0?Double.POSITIVE_INFINITY:sum/(double)n;
    }
    static Uri writeEnhanced(Context c,String name,Bitmap bitmap,byte[] source)throws IOException{
        ContentResolver r=c.getContentResolver();ContentValues v=new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME,name);v.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
        v.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_DCIM+"/Adasa");
        v.put(MediaStore.Images.Media.IS_PENDING,1);
        Uri uri=r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);if(uri==null)throw new IOException("insert");
        try{
            try(OutputStream out=r.openOutputStream(uri)){if(out==null||!bitmap.compress(Bitmap.CompressFormat.JPEG,95,out))throw new IOException("encode");}
            try(android.os.ParcelFileDescriptor fd=r.openFileDescriptor(uri,"rw")){
                if(fd==null)throw new IOException("metadata");
                ExifInterface src=new ExifInterface(new ByteArrayInputStream(source)),dst=new ExifInterface(fd.getFileDescriptor());
                for(String tag:new String[]{ExifInterface.TAG_ORIENTATION,ExifInterface.TAG_EXPOSURE_TIME,ExifInterface.TAG_ISO_SPEED_RATINGS,ExifInterface.TAG_F_NUMBER,ExifInterface.TAG_FOCAL_LENGTH}){
                    String value=src.getAttribute(tag);if(value!=null)dst.setAttribute(tag,value);
                }
                dst.saveAttributes();
            }
            ContentValues done=new ContentValues();done.put(MediaStore.Images.Media.IS_PENDING,0);
            if(r.update(uri,done,null,null)!=1)throw new IOException("publish");return uri;
        }catch(Exception e){try{r.delete(uri,null,null);}catch(Exception ignored){}throw e instanceof IOException io?io:new IOException(e);}
        catch(OutOfMemoryError e){try{r.delete(uri,null,null);}catch(Exception ignored){}throw e;}
    }
    interface Writer{void write(OutputStream stream)throws IOException;}
    static Uri write(Context c,String name,Writer action)throws IOException{return writeMedia(c,name,"image/jpeg",action);}
    interface Validator{void validate(java.io.FileDescriptor file)throws IOException;}
    static Uri writeMedia(Context c,String name,String mime,Writer action)throws IOException{return writeMedia(c,name,mime,action,null);}
    static Uri writeMedia(Context c,String name,String mime,Writer action,Validator validator)throws IOException{
        ContentResolver r=c.getContentResolver();ContentValues v=new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME,name);v.put(MediaStore.Images.Media.MIME_TYPE,mime);
        v.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_DCIM+"/Adasa");
        v.put(MediaStore.Images.Media.IS_PENDING,1);
        Uri uri=r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);
        if(uri==null)throw new IOException("insert");
        try{
            try(OutputStream out=r.openOutputStream(uri)){if(out==null)throw new IOException("stream");action.write(out);}
            if(validator!=null)try(android.os.ParcelFileDescriptor fd=r.openFileDescriptor(uri,"r")){
                if(fd==null)throw new IOException("validation file");
                validator.validate(fd.getFileDescriptor());
            }
            ContentValues done=new ContentValues();done.put(MediaStore.Images.Media.IS_PENDING,0);
            if(r.update(uri,done,null,null)!=1)throw new IOException("publish");
            return uri;
        }catch(Exception e){try{r.delete(uri,null,null);}catch(Exception ignored){}throw e instanceof IOException io?io:new IOException(e);}
        catch(OutOfMemoryError e){try{r.delete(uri,null,null);}catch(Exception ignored){}throw e;}
    }
}
