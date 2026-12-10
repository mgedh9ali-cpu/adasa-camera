package com.adasa.camera;

import android.content.*;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import com.adasa.core.FastTone;
import com.adasa.core.ColorFusion;
import java.util.function.Consumer;
import java.io.*;
import java.util.UUID;

final class PhotoStore {
    record Result(Uri original,Uri improved,String status){}
    static Result save(Context c,byte[] jpeg,byte[] second,boolean enhance,Consumer<Uri> originalReady) throws IOException {
        String name="ADASA_"+System.currentTimeMillis()+"_"+UUID.randomUUID().toString().substring(0,6);
        Uri original=write(c,name+"_original.jpg",out->out.write(jpeg));
        originalReady.accept(original);
        if(!enhance)return new Result(original,null,"تم حفظ الصورة");
        Bitmap bitmap=null,extra=null;
        try{
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,bounds);
            long pixelCount=(long)bounds.outWidth*bounds.outHeight;
            if(bounds.outWidth<=0||bounds.outHeight<=0||pixelCount>15_000_000L)return new Result(original,null,"حُفظ الأصل؛ الدقة تتجاوز حد المعالجة");
            // Analyze a small decode first; normal well-exposed images never need a full decode.
            BitmapFactory.Options sample=new BitmapFactory.Options();sample.inSampleSize=8;
            Bitmap small=BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,sample);
            if(small==null)return new Result(original,null,"حُفظ الأصل؛ تعذر التحليل");
            int[] hist=new int[256];try{
                int[] row=new int[small.getWidth()];
                for(int y=0;y<small.getHeight();y+=2){
                    small.getPixels(row,0,row.length,0,y,row.length,1);
                    for(int x=0;x<row.length;x+=2)hist[FastTone.luma(row[x])]++;
                }
            }finally{small.recycle();}
            FastTone tone=new FastTone(hist);
            Runtime rt=Runtime.getRuntime();long headroom=rt.maxMemory()-(rt.totalMemory()-rt.freeMemory());
            boolean canFuse=second!=null&&headroom>pixelCount*8+32_000_000L&&c.getSystemService(android.os.PowerManager.class).getCurrentThermalStatus()<android.os.PowerManager.THERMAL_STATUS_SEVERE;
            if(!tone.active()&&!canFuse)return new Result(original,null,"حُفظت الصورة؛ الإضاءة متوازنة");
            if(headroom<pixelCount*4+16_000_000L)return new Result(original,null,"حُفظ الأصل؛ ذاكرة المعالجة محدودة");
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inMutable=true;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
            bitmap=BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,opts);
            if(bitmap==null)return new Result(original,null,"حُفظ الأصل؛ تعذر التحسين");
            int w=bitmap.getWidth(),h=bitmap.getHeight();
            int dx=0,dy=0;boolean fused=false;
            if(canFuse){
                try{
                    extra=BitmapFactory.decodeByteArray(second,0,second.length,opts);
                    if(extra!=null&&extra.getWidth()==w&&extra.getHeight()==h){
                        int aw=Math.max(16,Math.min(128,w)),ah=Math.max(16,Math.min(128,h));
                        int[] a=samplePixels(bitmap,aw,ah),b=samplePixels(extra,aw,ah);
                        ColorFusion.Alignment al=ColorFusion.align(a,b,aw,ah,3);
                        if(al.accepted()){
                            dx=Math.round(al.dx()*w/(float)aw);dy=Math.round(al.dy()*h/(float)ah);
                            // Refine sub-thumbnail offsets cheaply using sparse full-resolution samples.
                            int step=Math.max(1,Math.max(w/aw,h/ah)/2);
                            double best=alignmentError(bitmap,extra,dx,dy);
                            while(step>=1){
                                int nx=dx,ny=dy;
                                for(int oy=-1;oy<=1;oy++)for(int ox=-1;ox<=1;ox++){
                                    int tx=dx+ox*step,ty=dy+oy*step;
                                    double err=alignmentError(bitmap,extra,tx,ty);
                                    if(err<best){best=err;nx=tx;ny=ty;}
                                }
                                dx=nx;dy=ny;if(step==1)break;step=Math.max(1,step/2);
                            }
                            fused=best<=12;
                        }
                    }
                }catch(Exception|OutOfMemoryError ignored){fused=false;}
                if(!fused&&extra!=null){extra.recycle();extra=null;}
            }
            if(!tone.active()&&!fused)return new Result(original,null,"حُفظ الأصل؛ لم يتطابق الإطار الإضافي");
            // Bulk strip IO and integer LUT replace per-pixel Bitmap.getPixel/double operations.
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
                                int i=j*w+x;pixels[i]=ColorFusion.mergePixel(pixels[i],other[(sy-first)*w+x+dx]);
                            }
                        }
                    }
                }
                if(tone.active())tone.apply(pixels,w*rows);
                bitmap.setPixels(pixels,0,w,0,y,w,rows);
            }
            if(extra!=null){extra.recycle();extra=null;}
            File temp=File.createTempFile("adasa-enhanced-",".jpg",c.getCacheDir());
            try{
                try(OutputStream stream=new FileOutputStream(temp)){if(!bitmap.compress(Bitmap.CompressFormat.JPEG,94,stream))throw new IOException("encode");}
                ExifInterface src=new ExifInterface(new ByteArrayInputStream(jpeg)),dst=new ExifInterface(temp.getAbsolutePath());
                for(String tag:new String[]{ExifInterface.TAG_ORIENTATION,ExifInterface.TAG_DATETIME_ORIGINAL,ExifInterface.TAG_EXPOSURE_TIME,ExifInterface.TAG_ISO_SPEED_RATINGS,ExifInterface.TAG_F_NUMBER,ExifInterface.TAG_FOCAL_LENGTH}){
                    String value=src.getAttribute(tag);if(value!=null)dst.setAttribute(tag,value);
                }
                dst.saveAttributes();
                Uri improved=write(c,name+".jpg",out->{try(InputStream in=new FileInputStream(temp)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}});
                return new Result(original,improved,fused?"حُفظت نتيجة الدمج والأصل":"حُفظ الأصل والنسخة المحسّنة");
            }finally{temp.delete();}
        }catch(Exception|OutOfMemoryError e){return new Result(original,null,"حُفظ الأصل؛ تعذر التحسين");}
        finally{if(bitmap!=null)bitmap.recycle();if(extra!=null)extra.recycle();}
    }
    private static int[] samplePixels(Bitmap image,int w,int h){
        Bitmap small=Bitmap.createScaledBitmap(image,w,h,true);
        int[] pixels=new int[w*h];small.getPixels(pixels,0,w,0,0,w,h);if(small!=image)small.recycle();return pixels;
    }
    private static double alignmentError(Bitmap a,Bitmap b,int dx,int dy){
        int w=a.getWidth(),h=a.getHeight(),n=0;long sum=0;
        for(int y=h/10;y<h*9/10;y+=Math.max(1,h/22))for(int x=w/10;x<w*9/10;x+=Math.max(1,w/22)){
            int xx=x+dx,yy=y+dy;if(xx<0||xx>=w||yy<0||yy>=h)continue;
            sum+=Math.abs(FastTone.luma(a.getPixel(x,y))-FastTone.luma(b.getPixel(xx,yy)));n++;
        }
        return n==0?Double.POSITIVE_INFINITY:sum/(double)n;
    }
    interface Writer{void write(OutputStream stream)throws IOException;}
    private static Uri write(Context c,String name,Writer action)throws IOException{
        ContentResolver r=c.getContentResolver();ContentValues v=new ContentValues();
        v.put(MediaStore.Images.Media.DISPLAY_NAME,name);v.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");
        v.put(MediaStore.Images.Media.RELATIVE_PATH,Environment.DIRECTORY_DCIM+"/Adasa");
        v.put(MediaStore.Images.Media.IS_PENDING,1);
        Uri uri=r.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,v);
        if(uri==null)throw new IOException("insert");
        try{
            try(OutputStream out=r.openOutputStream(uri)){if(out==null)throw new IOException("stream");action.write(out);}
            ContentValues done=new ContentValues();done.put(MediaStore.Images.Media.IS_PENDING,0);
            if(r.update(uri,done,null,null)!=1)throw new IOException("publish");
            return uri;
        }catch(Exception e){try{r.delete(uri,null,null);}catch(Exception ignored){}throw new IOException(e);}
        catch(OutOfMemoryError e){try{r.delete(uri,null,null);}catch(Exception ignored){}throw e;}
    }
}
