package com.adasa.camera;

import android.content.Context;
import android.graphics.*;
import android.net.Uri;
import com.adasa.core.*;
import java.io.IOException;
import java.util.UUID;

/** Non-destructive, local editor. ImageDecoder normalizes EXIF orientation; output contains no location metadata. */
final class PhotoEditor {
    private PhotoEditor(){}
    static Bitmap decode(Context c,Uri uri,boolean preview)throws IOException{
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(c.getContentResolver(),uri),(decoder,info,source)->{
            int w=info.getSize().getWidth(),h=info.getSize().getHeight();
            if(preview){float scale=Math.min(1,1000f/Math.max(w,h));decoder.setTargetSize(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));}
            else if(!PhotoStore.hasBudget(c,(long)w*h,2))throw new IllegalArgumentException("image budget");
            decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);decoder.setMutableRequired(true);
            decoder.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB));
        });
    }
    static Bitmap render(Bitmap image,boolean auto,ImageProfile look,int strength,int exposure,int contrast,int saturation,int aspect){
        auto=QualityPolicy.enhance(auto)&&!ColorLut.active(look,strength);
        int w=image.getWidth(),h=image.getHeight();int[] row=new int[w];
        FastTone tone=null;
        if(auto){int[] hist=new int[256];for(int y=0;y<h;y+=Math.max(1,h/128)){image.getPixels(row,0,w,0,y,w,1);for(int x=0;x<w;x+=Math.max(1,w/128))hist[FastTone.luma(row[x])]++;}tone=new FastTone(hist);}
        boolean color=ColorLut.active(look,strength),manual=exposure!=0||contrast!=0||saturation!=0;
        ColorLut lut=color?ColorLut.forProfile(look):null;
        if(auto||color||manual)for(int y=0;y<h;y++){
            image.getPixels(row,0,w,0,y,w,1);
            for(int x=0;x<w;x++){
                int p=row[x];if(tone!=null)p=tone.apply(p);
                if(lut!=null)p=lut.apply(p,strength);
                if(manual)p=adjust(p,exposure,contrast,saturation);
                row[x]=p;
            }
            image.setPixels(row,0,w,0,y,w,1);
        }
        if(auto)PhotoStore.sharpenRows(image,1);
        if(aspect>=0){int[] r=AspectFrame.crop(w,h,aspect);if(r[2]!=w||r[3]!=h){Bitmap cropped=Bitmap.createBitmap(image,r[0],r[1],r[2],r[3]);if(cropped!=image){image.recycle();return cropped;}}}
        return image;
    }
    private static int adjust(int p,int exposure,int contrast,int saturation){
        int l=FastTone.luma(p);float c=1+contrast/150f,s=1+saturation/100f;int out=p&0xff000000;
        for(int shift=0;shift<=16;shift+=8){float v=l+((p>>>shift&255)-l)*s;int value=Math.max(0,Math.min(255,Math.round((v-128)*c+128+exposure*.65f)));out|=value<<shift;}
        return out;
    }
    static Uri export(Context c,Uri source,boolean auto,ImageProfile look,int strength,int exposure,int contrast,int saturation,int aspect)throws IOException{
        Bitmap image=decode(c,source,false);
        try{
            image=render(image,auto,look,strength,exposure,contrast,saturation,aspect);
            final Bitmap output=image;
            return PhotoStore.write(c,"ADASA_edit_"+UUID.randomUUID()+".jpg",stream->{if(!output.compress(Bitmap.CompressFormat.JPEG,96,stream))throw new IOException("encode");});
        }finally{if(!image.isRecycled())image.recycle();}
    }
}
