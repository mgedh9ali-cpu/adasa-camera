package com.adasa.core;
import java.io.IOException;
import java.io.OutputStream;
/** Preserve compressed pixels and color profile; remove private application metadata. */
public final class JpegPrivacy {
    private JpegPrivacy(){}
    public static void write(byte[] jpeg,OutputStream out,int orientation)throws IOException{
        if(jpeg.length<4||u(jpeg[0])!=255||u(jpeg[1])!=216)throw new IOException("invalid JPEG");
        out.write(jpeg,0,2);
        // fresh EXIF, only orientation
        out.write(new byte[]{(byte)255,(byte)225,0,34,'E','x','i','f',0,0,'M','M',0,42,0,0,0,8,0,1,1,18,0,3,0,0,0,1,0,(byte)(orientation>=1&&orientation<=8?orientation:1),0,0,0,0,0,0});
        int p=2;boolean scan=false,sawScan=false;
        while(p<jpeg.length){
            if(scan){
                int start=p;
                while(p<jpeg.length){
                    if(u(jpeg[p++])!=255)continue;
                    int markerStart=p-1;
                    while(p<jpeg.length&&u(jpeg[p])==255)p++;
                    if(p==jpeg.length)throw new IOException("truncated scan");
                    int marker=u(jpeg[p]);
                    if(marker==0||(marker>=208&&marker<=215)){p++;continue;}
                    p=markerStart;break;
                }
                out.write(jpeg,start,p-start);scan=false;
            }
            if(p>=jpeg.length||u(jpeg[p])!=255)throw new IOException("invalid marker");
            int start=p++;while(p<jpeg.length&&u(jpeg[p])==255)p++;
            if(p>=jpeg.length)throw new IOException("truncated marker");
            int marker=u(jpeg[p++]);
            if(marker==217){if(!sawScan)throw new IOException("missing scan");out.write(jpeg,start,p-start);return;}
            if(marker==0||marker==216||(marker>=208&&marker<=215))throw new IOException("unexpected marker");
            if(marker==1){out.write(jpeg,start,p-start);continue;}
            if(p+2>jpeg.length)throw new IOException("truncated segment");
            int length=(u(jpeg[p])<<8)|u(jpeg[p+1]);
            if(length<2||length>jpeg.length-p)throw new IOException("invalid segment length");
            int payload=p+2,end=p+length;
            boolean application=marker>=224&&marker<=239;
            boolean keep=(marker==224&&length==16&&prefix(jpeg,payload,end,"JFIF\0"))||
                    (marker==226&&prefix(jpeg,payload,end,"ICC_PROFILE\0"))||
                    (marker==238&&length==14&&prefix(jpeg,payload,end,"Adobe"));
            if((!application&&marker!=254)||keep)out.write(jpeg,start,end-start);
            p=end;if(marker==218){scan=true;sawScan=true;}
        }
        throw new IOException("missing JPEG end");
    }
    private static int u(byte b){return b&255;}
    private static boolean prefix(byte[] b,int start,int end,String s){
        if(end-start<s.length())return false;
        for(int i=0;i<s.length();i++)if(u(b[start+i])!=s.charAt(i))return false;
        return true;
    }
}
