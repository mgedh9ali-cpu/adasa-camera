package com.adasa.camera;

import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.RenderEffect;
import android.graphics.RuntimeShader;
import android.graphics.Shader;
import android.view.View;
import com.adasa.core.ColorLut;
import com.adasa.core.ImageProfile;

/** Android 13+ HWUI preview only; the atlas and tetrahedron ordering match ColorLut. */
final class LutPreview {
    private LutPreview(){}
    // Pixel coordinates on the atlas, nearest sampling and texel centers.
    private static final String SHADER="""
        uniform shader content;
        uniform shader lut;
        uniform float intensity;
        half3 at(float3 v) {
            return lut.eval(float2(v.b*33.0+v.r+0.5,v.g+0.5)).rgb;
        }
        half4 main(float2 xy) {
            half4 src=content.eval(xy);
            if(src.a<=0.0) return src;
            float3 color=clamp(float3(src.rgb/src.a),0.0,1.0);
            float3 q=color*32.0, base=min(floor(q),float3(31.0)), f=q-base;
            float3 a,b; float hi,mid,lo;
            if(f.r>=f.g){
                if(f.g>=f.b){a=float3(1,0,0);b=float3(1,1,0);hi=f.r;mid=f.g;lo=f.b;}
                else if(f.r>=f.b){a=float3(1,0,0);b=float3(1,0,1);hi=f.r;mid=f.b;lo=f.g;}
                else{a=float3(0,0,1);b=float3(1,0,1);hi=f.b;mid=f.r;lo=f.g;}
            }else{
                if(f.r>=f.b){a=float3(0,1,0);b=float3(1,1,0);hi=f.g;mid=f.r;lo=f.b;}
                else if(f.g>=f.b){a=float3(0,1,0);b=float3(0,1,1);hi=f.g;mid=f.b;lo=f.r;}
                else{a=float3(0,0,1);b=float3(0,1,1);hi=f.b;mid=f.g;lo=f.r;}
            }
            half3 mapped=at(base)*half(1.0-hi)+at(base+a)*half(hi-mid)+at(base+b)*half(mid-lo)+at(base+float3(1))*half(lo);
            return half4(mix(half3(color),mapped,half(intensity))*src.a,src.a);
        }
        """;
    static boolean apply(View target,ImageProfile profile,int intensity){
        if(android.os.Build.VERSION.SDK_INT<33)return false;
        try{
            int n=ColorLut.SIZE;
            Bitmap bitmap=Bitmap.createBitmap(ColorLut.forProfile(profile).atlasPixels(),n*n,n,Bitmap.Config.ARGB_8888);
            BitmapShader atlas=new BitmapShader(bitmap,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
            atlas.setFilterMode(BitmapShader.FILTER_MODE_NEAREST);
            RuntimeShader shader=new RuntimeShader(SHADER);
            shader.setInputBuffer("lut",atlas);shader.setFloatUniform("intensity",intensity/100f);
            target.setRenderEffect(RenderEffect.createRuntimeShaderEffect(shader,"content"));
            return true;
        }catch(RuntimeException|LinkageError|OutOfMemoryError error){target.setRenderEffect(null);return false;}
    }
    static void clear(View target){if(android.os.Build.VERSION.SDK_INT>=31)target.setRenderEffect(null);}
}
