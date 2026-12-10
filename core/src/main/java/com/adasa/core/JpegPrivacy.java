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
        int p=2;boolean scan=false,sawScan=false;IccChunks icc=new IccChunks();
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
            boolean keep=(marker==224&&length==16&&prefix(jpeg,payload,end,"JFIF\0")&&jpeg[end-2]==0&&jpeg[end-1]==0)||
                    (marker==238&&length==14&&prefix(jpeg,payload,end,"Adobe"));
            if(marker==226&&!sawScan&&prefix(jpeg,payload,end,"ICC_PROFILE\0"))icc.accept(jpeg,payload,end);
            if(marker==218&&!sawScan)icc.write(out);
            if((!application&&marker!=254)||keep)out.write(jpeg,start,end-start);
            p=end;if(marker==218){scan=true;sawScan=true;}
        }
        throw new IOException("missing JPEG end");
    }
    /** Only complete, structurally valid ICC color profiles. No arbitrary APP2 payloads. */
    private static final class IccChunks{
        private byte[][] parts;
        private int total;private boolean invalid;
        void accept(byte[] jpeg,int start,int end){
            if(invalid)return;
            if(end-start<15){invalid=true;return;}
            int seq=u(jpeg[start+12]),count=u(jpeg[start+13]),size=end-start-14;
            if(count<1||count>32||seq<1||seq>count||size<=0||total+size>1024*1024){invalid=true;return;}
            if(parts==null)parts=new byte[count][];
            if(parts.length!=count||parts[seq-1]!=null){invalid=true;return;}
            parts[seq-1]=java.util.Arrays.copyOfRange(jpeg,start+14,end);total+=size;
        }
        void write(OutputStream out)throws IOException{
            if(invalid||parts==null||total<132)return;
            byte[] data=new byte[total];int offset=0;
            for(byte[] part:parts){if(part==null)return;System.arraycopy(part,0,data,offset,part.length);offset+=part.length;}
            if(uint(data,0)!=total||!prefix(data,36,total,"acsp"))return;
            long tags=uint(data,128);if(tags>(total-132)/12)return;
            for(int i=0;i<tags;i++){int p=132+i*12;long pos=uint(data,p+4),size=uint(data,p+8);
                if(pos<128||pos>total||size>total-pos)return;}
            for(int i=0;i<parts.length;i++){
                byte[] part=parts[i];int length=part.length+16;
                out.write(255);out.write(226);out.write(length>>>8);out.write(length&255);
                out.write(new byte[]{'I','C','C','_','P','R','O','F','I','L','E',0,(byte)(i+1),(byte)parts.length});
                out.write(part);
            }
        }
        private long uint(byte[] b,int p){return (long)u(b[p])<<24|(long)u(b[p+1])<<16|(long)u(b[p+2])<<8|u(b[p+3]);}
    }
    private static int u(byte b){return b&255;}
    private static boolean prefix(byte[] b,int start,int end,String s){
        if(end-start<s.length())return false;
        for(int i=0;i<s.length();i++)if(u(b[start+i])!=s.charAt(i))return false;
        return true;
    }
}
