package com.adasa.camera;

import android.content.Context;
import android.graphics.*;
import android.media.ExifInterface;
import android.net.Uri;
import com.adasa.core.*;
import java.io.*;
import java.util.*;
import java.util.function.Consumer;

/** Two to four equal-exposure JPEGs, separate from exposure-bracket HDR and night mode. */
final class SmartBurstStore {
    record Frame(byte[] jpeg,CaptureMetadata metadata){}
    private record Aligned(Bitmap bitmap,int dx,int dy,boolean[] mask){}
    static PhotoStore.Result save(Context c,List<Frame> frames,ImageProfile profile,int strength,int sharp,float zoom,Consumer<Uri> originalReady)throws IOException{
        Frame reference=frames.get(0);
        double best=-1;boolean bestFocused=false;
        for(Frame f:frames){
            try{
                BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=16;
                Bitmap sample=BitmapFactory.decodeByteArray(f.jpeg(),0,f.jpeg().length,opts);
                if(sample==null)continue;
                double score;
                try{score=MultiFrameAverage.sharpness(PhotoStore.samplePixels(sample,128,128),128,128);}finally{sample.recycle();}
                boolean focused=f.metadata()!=null&&f.metadata().af()!=null&&(f.metadata().af()==2||f.metadata().af()==4);
                if((focused&&!bestFocused)||(focused==bestFocused&&score>best)){best=score;reference=f;bestFocused=focused;}
            }catch(RuntimeException|OutOfMemoryError ignored){}
        }
        byte[] jpeg=reference.jpeg();
        if((frames.size()<2||frames.size()>4)||!sameExposure(frames))return fallback(c,reference,profile,strength,sharp,zoom,frames.size(),"التعريض أو بيانات الإطارات غير متطابقة",originalReady);
        BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
        BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,bounds);
        long count=(long)bounds.outWidth*bounds.outHeight;
        if(!PhotoStore.thermalAllows(c)||!PhotoStore.hasBudget(c,count,frames.size()))return fallback(c,reference,profile,strength,sharp,zoom,frames.size(),"الذاكرة أو الحرارة لم تسمح بالدمج",originalReady);
        String name="ADASA_"+System.currentTimeMillis()+"_"+UUID.randomUUID().toString().substring(0,6);
        int orientation=orientation(jpeg);
        Uri original=PhotoStore.write(c,name+"_original.jpg",out->JpegPrivacy.write(jpeg,out,orientation));
        originalReady.accept(original);
        Bitmap ref=null;List<Aligned> aligned=new ArrayList<>(3);
        try{
            BitmapFactory.Options opts=new BitmapFactory.Options();opts.inMutable=true;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;opts.inPreferredColorSpace=ColorSpace.get(ColorSpace.Named.SRGB);
            ref=BitmapFactory.decodeByteArray(jpeg,0,jpeg.length,opts);
            if(ref==null)throw new IOException("reference decode");
            int w=ref.getWidth(),h=ref.getHeight(),aw=128,ah=128;
            int[] a=PhotoStore.samplePixels(ref,aw,ah);
            for(Frame f:frames){
                if(f==reference)continue;
                if(!PhotoStore.thermalAllows(c)||!PhotoStore.hasBudget(c,count,1))throw new IOException("budget");
                if(orientation(f.jpeg())!=orientation)continue;
                BitmapFactory.decodeByteArray(f.jpeg(),0,f.jpeg().length,bounds);
                if(bounds.outWidth!=w||bounds.outHeight!=h)continue;
                Bitmap other=BitmapFactory.decodeByteArray(f.jpeg(),0,f.jpeg().length,opts);
                if(other==null)continue;
                boolean retained=false;
                try{
                    int[] b=PhotoStore.samplePixels(other,aw,ah);
                    ColorFusion.Alignment al=ColorFusion.align(a,b,aw,ah,3);
                    if(!al.accepted())continue;
                    int dx=Math.round(al.dx()*w/(float)aw),dy=Math.round(al.dy()*h/(float)ah);
                    double error=PhotoStore.alignmentError(ref,other,dx,dy,null);
                    for(int step=Math.max(1,Math.max(w/aw,h/ah)/2);;step=Math.max(1,step/2)){
                        int nx=dx,ny=dy;
                        for(int oy=-1;oy<=1;oy++)for(int ox=-1;ox<=1;ox++){
                            int tx=dx+ox*step,ty=dy+oy*step;
                            double test=PhotoStore.alignmentError(ref,other,tx,ty,null);
                            if(test<error){error=test;nx=tx;ny=ty;}
                        }
                        dx=nx;dy=ny;if(step==1)break;
                    }
                    if(error>12)continue;
                    boolean[] mask=ColorFusion.motionMask(a,b,aw,ah,Math.round(dx*aw/(float)w),Math.round(dy*ah/(float)h));
                    int good=0;for(boolean keep:mask)if(keep)good++;
                    if(good<mask.length/2)continue;
                    aligned.add(new Aligned(other,dx,dy,mask));retained=true;
                }finally{if(!retained)other.recycle();}
            }
            boolean filter=ColorLut.active(profile,strength);
            FastTone tone=null;
            if(!filter){int[] hist=new int[256];for(int p:a)hist[FastTone.luma(p)]++;tone=new FastTone(hist);}
            ColorLut lut=ColorLut.forProfile(profile);
            int strip=24;int[] pixels=new int[w*strip],values=new int[3];int[][] others=new int[aligned.size()][w*strip];
            int[] start=new int[aligned.size()],end=new int[aligned.size()],accepted=new int[3];long[] contributions=new long[aligned.size()];
            long motionPixels=0;
            for(int y=0;y<h;y+=strip){
                if(y%(24*16)==0&&!PhotoStore.thermalAllows(c))throw new IOException("thermal");
                int rows=Math.min(strip,h-y);ref.getPixels(pixels,0,w,0,y,w,rows);
                for(int k=0;k<aligned.size();k++){
                    Aligned f=aligned.get(k);start[k]=Math.max(0,y+f.dy());end[k]=Math.min(h,y+f.dy()+rows);
                    if(end[k]>start[k])f.bitmap().getPixels(others[k],0,w,0,start[k],w,end[k]-start[k]);
                }
                for(int j=0;j<rows;j++)for(int x=0;x<w;x++){
                    int i=j*w+x,p=pixels[i],n=0;boolean movingPixel=false;
                    for(int k=0;k<aligned.size();k++){
                        Aligned f=aligned.get(k);int sx=x+f.dx(),sy=y+j+f.dy();
                        if(sx<0||sx>=w||sy<start[k]||sy>=end[k])continue;
                        int q=others[k][(sy-start[k])*w+sx];
                        if(!f.mask()[(y+j)*ah/h*aw+x*aw/w]||!MultiFrameAverage.agrees(p,q)){movingPixel=true;continue;}
                        accepted[n]=k;values[n++]=q;
                    }
                    if(movingPixel){motionPixels++;n=0;}
                    for(int k=0;k<n;k++)contributions[accepted[k]]++;
                    int merged=MultiFrameAverage.average(p,values,n);
                    // Preserve fine writing/texture when small registration errors would soften an edge.
                    if(n>0&&x>0&&x+1<w){
                        int gradient=Math.abs(FastTone.luma(p)-FastTone.luma(pixels[i+1]));
                        if(gradient>24)merged=PhotoPipeline.mix(p,merged,40);
                    }
                    pixels[i]=lut.apply(tone!=null&&tone.active()?tone.apply(merged):merged,strength);
                }
                ref.setPixels(pixels,0,w,0,y,w,rows);
            }
            int merged=1;for(long n:contributions)if(n>0)merged++;
            boolean motion=motionPixels>0;
            boolean risky=motion||merged<frames.size()||frames.stream().anyMatch(f->CaptureMetadata.sharpeningRisk(f.jpeg(),f.metadata(),zoom));
            int applied=filter?0:PhotoPipeline.sharpeningStrength(sharp,false,strength,risky,true,profile==ImageProfile.DOCUMENT);
            PhotoStore.sharpenRows(ref,applied);
            Uri edited=PhotoStore.writeEnhanced(c,name+(ColorLut.active(profile,strength)?"_filtered.jpg":"_enhanced.jpg"),ref,jpeg);
            return new PhotoStore.Result(original,edited,(merged==1?"حُفظ إطار واحد من "+frames.size()+"؛ ":"")+frames.size()+" إطارات، دُمج "+merged+"، رُفض "+(frames.size()-merged)+" (محاذاة/حركة)، "+(!filter?"بدون مظهر":profile.label+" "+strength+"%")+(motion?"؛ استُبقي المرجع في مناطق الحركة":""));
        }catch(Exception|OutOfMemoryError e){return new PhotoStore.Result(original,null,"حُفظ إطار واحد من "+frames.size()+"؛ تعذر الدمج أو تجاوزت المعالجة الميزانية");}
        finally{for(Aligned a:aligned)a.bitmap().recycle();if(ref!=null)ref.recycle();}
    }
    private static int orientation(byte[] jpeg)throws IOException{return new ExifInterface(new ByteArrayInputStream(jpeg)).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);}
    static boolean sameExposure(List<Frame> frames){
        CaptureMetadata first=frames.get(0).metadata();
        if(first==null||first.iso()==null||first.exposureNs()==null||first.iso()<=0||first.exposureNs()<=0)return false;
        for(Frame f:frames){CaptureMetadata m=f.metadata();if(m==null||!first.iso().equals(m.iso())||!first.exposureNs().equals(m.exposureNs()))return false;}
        return true;
    }
    private static PhotoStore.Result fallback(Context c,Frame ref,ImageProfile profile,int strength,int sharp,float zoom,int count,String reason,Consumer<Uri> ready)throws IOException{
        PhotoStore.Result result=PhotoStore.save(c,ref.jpeg(),null,null,true,profile,strength,sharp,true,0,ref.metadata(),zoom,true,true,ready);
        return new PhotoStore.Result(result.original(),result.improved(),"حُفظ إطار واحد من "+count+"؛ "+reason+" — "+result.status());
    }
}
