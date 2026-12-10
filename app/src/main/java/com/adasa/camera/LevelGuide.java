package com.adasa.camera;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.view.Surface;
import android.view.View;

/** Optional local gravity-based roll guide. The camera never records sensor readings. */
final class LevelGuide extends View implements SensorEventListener {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final SensorManager sensors;
    private final Sensor sensor;
    private boolean running,valid,filtered;
    private float x,y,z,angle;
    private long last;
    LevelGuide(Context c){
        super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        sensors=c.getSystemService(SensorManager.class);
        Sensor gravity=sensors==null?null:sensors.getDefaultSensor(Sensor.TYPE_GRAVITY);
        sensor=gravity!=null?gravity:sensors==null?null:sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER);
    }
    boolean supported(){return sensor!=null;}
    void start(boolean enabled){
        stop();if(!enabled||sensor==null){setVisibility(GONE);return;}
        running=sensors.registerListener(this,sensor,SensorManager.SENSOR_DELAY_UI);
        setVisibility(running?VISIBLE:GONE);
    }
    void stop(){if(running)sensors.unregisterListener(this);running=false;valid=false;filtered=false;invalidate();}
    public void onAccuracyChanged(Sensor s,int accuracy){}
    public void onSensorChanged(SensorEvent event){
        if(!running)return;
        float k=filtered?.2f:1f;x+=(event.values[0]-x)*k;y+=(event.values[1]-y)*k;z+=(event.values[2]-z)*k;filtered=true;
        if(event.timestamp-last<50_000_000L)return;last=event.timestamp;
        float sx=x,sy=y;int rotation=getDisplay()==null?Surface.ROTATION_0:getDisplay().getRotation();
        switch(rotation){case Surface.ROTATION_90:sx=-y;sy=x;break;case Surface.ROTATION_180:sx=-x;sy=-y;break;case Surface.ROTATION_270:sx=y;sy=-x;break;}
        valid=Math.hypot(sx,sy)>3&&Math.abs(z)<9.2;
        angle=(float)Math.toDegrees(Math.atan2(sx,sy));while(angle>90)angle-=180;while(angle<-90)angle+=180;
        invalidate();
    }
    @Override protected void onDraw(Canvas c){
        if(!valid||!running)return;
        float center=getWidth()/2f,y=getHeight()*.32f,span=Math.min(getWidth()*.15f,80*getResources().getDisplayMetrics().density);
        paint.setStrokeWidth(3*getResources().getDisplayMetrics().density);paint.setColor(0x99ffffff);
        c.drawLine(center-span-12,y,center-span-2,y,paint);c.drawLine(center+span+2,y,center+span+12,y,paint);
        paint.setColor(Math.abs(angle)<=2?0xffa4efcf:0xffffcf76);
        c.save();c.rotate(angle,center,y);c.drawLine(center-span,y,center+span,y,paint);c.restore();
    }
}
