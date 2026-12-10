package com.adasa.camera;

import android.graphics.*;
import android.media.Image;
import android.media.ImageReader;
import android.view.View;
import com.adasa.core.ColorLut;
import com.adasa.core.ImageProfile;

/** GPU preview is enabled only after a real offscreen 256-color parity check. */
final class LutPreview {
    private LutPreview(){}
    private static final String SHADER="""
        uniform shader content;
        uniform shader lut;
        uniform float intensity;
        half3 at(float3 v) {
            return lut.eval(float2(v.b*17.0+v.r+0.5,v.g+0.5)).rgb;
        }
        half4 main(float2 xy) {
            half4 src=content.eval(xy);
            if(src.a<=0.0) return src;
            float3 color=clamp(float3(src.rgb/src.a),0.0,1.0);
            float3 q=color*16.0, base=min(floor(q),float3(15.0)), f=q-base;
            float3 u=float3(1,0,0),v=float3(0,1,0),w=float3(0,0,1);
            half3 a=mix(at(base),at(base+u),half(f.r));
            half3 b=mix(at(base+v),at(base+v+u),half(f.r));
            half3 c=mix(at(base+w),at(base+w+u),half(f.r));
            half3 d=mix(at(base+w+v),at(base+w+v+u),half(f.r));
            half3 mapped=mix(mix(a,b,half(f.g)),mix(c,d,half(f.g)),half(f.b));
            return half4(mix(half3(color),mapped,half(intensity))*src.a,src.a);
        }
        """;
    private static RenderEffect effect(ImageProfile profile,int intensity){
        int n=ColorLut.SIZE;
        Bitmap bitmap=Bitmap.createBitmap(ColorLut.forProfile(profile).atlasPixels(),n*n,n,Bitmap.Config.ARGB_8888);
        BitmapShader atlas=new BitmapShader(bitmap,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP);
        atlas.setFilterMode(BitmapShader.FILTER_MODE_NEAREST);
        RuntimeShader shader=new RuntimeShader(SHADER);
        shader.setInputBuffer("lut",atlas);shader.setFloatUniform("intensity",intensity/100f);
        return RenderEffect.createRuntimeShaderEffect(shader,"content");
    }
    static boolean apply(View target,ImageProfile profile,int intensity){
        if(android.os.Build.VERSION.SDK_INT<33)return false;
        try{target.setRenderEffect(effect(profile,intensity));return true;}
        catch(RuntimeException|LinkageError|OutOfMemoryError error){clear(target);return false;}
    }
    static boolean verify(ImageProfile profile,int intensity){
        if(android.os.Build.VERSION.SDK_INT<33)return false;
        HardwareRenderer renderer=null;Bitmap bitmap=null;ImageReader reader=null;
        try{
            reader=ImageReader.newInstance(16,16,PixelFormat.RGBA_8888,2);
            int[] colors=new int[256];java.util.Random random=new java.util.Random(0xAD45A);
            for(int i=0;i<colors.length;i++)colors[i]=0xff000000|random.nextInt(1<<24);
            bitmap=Bitmap.createBitmap(colors,16,16,Bitmap.Config.ARGB_8888);
            RenderNode node=new RenderNode("Adasa LUT parity");node.setPosition(0,0,16,16);
            RecordingCanvas canvas=node.beginRecording();canvas.drawBitmap(bitmap,0f,0f,null);node.endRecording();
            node.setRenderEffect(effect(profile,intensity));
            renderer=new HardwareRenderer();renderer.setSurface(reader.getSurface());renderer.setContentRoot(node);
            renderer.createRenderRequest().setWaitForPresent(true).syncAndDraw();
            for(int attempt=0;attempt<10;attempt++){
                try(Image image=reader.acquireLatestImage()){
                    if(image!=null){
                        Image.Plane plane=image.getPlanes()[0];java.nio.ByteBuffer buf=plane.getBuffer();
                        ColorLut lut=ColorLut.forProfile(profile);
                        for(int i=0;i<256;i++){
                            int pos=(i/16)*plane.getRowStride()+(i%16)*plane.getPixelStride(),expected=lut.apply(colors[i],intensity);
                            for(int ch=0;ch<3;ch++)if(Math.abs((buf.get(pos+ch)&255)-(expected>>>(16-8*ch)&255))>2)return false;
                        }
                        return true;
                    }
                }
                Thread.sleep(10);
            }
        }catch(InterruptedException e){Thread.currentThread().interrupt();}
        catch(RuntimeException|LinkageError|OutOfMemoryError ignored){}
        finally{if(renderer!=null)renderer.destroy();if(reader!=null)reader.close();if(bitmap!=null)bitmap.recycle();}
        return false;
    }
    static void clear(View target){if(android.os.Build.VERSION.SDK_INT>=31)target.setRenderEffect(null);}
}
