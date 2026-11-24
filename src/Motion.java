package local.track.speed;

import android.hardware.*;

final class Motion implements SensorEventListener {
    interface Listener {void sample(double t,double forward,double right);}
    final SensorManager sm;
    final Listener listener;
    final float[] gravity=new float[3];
    boolean oriented,ready;
    double f,r,prev;
    Motion(SensorManager sm,Listener l){this.sm=sm;listener=l;}
    boolean start(){
        stop();
        boolean g=sm.registerListener(this,sm.getDefaultSensor(Sensor.TYPE_GRAVITY),SensorManager.SENSOR_DELAY_GAME);
        boolean a=sm.registerListener(this,sm.getDefaultSensor(Sensor.TYPE_LINEAR_ACCELERATION),SensorManager.SENSOR_DELAY_GAME);
        if(!g||!a){stop();return false;}
        return true;
    }
    void stop(){sm.unregisterListener(this);oriented=ready=false;prev=0;}
    public void onAccuracyChanged(Sensor sensor,int accuracy){}
    public void onSensorChanged(SensorEvent e){
        if(e.sensor.getType()==Sensor.TYPE_GRAVITY){
            System.arraycopy(e.values,0,gravity,0,3);oriented=true;return;
        }
        if(!oriented)return;
        double x=gravity[0],y=gravity[1],z=gravity[2], norm=Math.sqrt(x*x+y*y+z*z);
        if(norm<1)return;
        x/=norm;y/=norm;z/=norm;
        // Project the back of the screen onto the horizontal plane.
        double h=Math.hypot(x,y);
        if(h<0.35){ready=false;prev=0;return;}
        double ax=e.values[0],ay=e.values[1],az=e.values[2];
        double forward=(ax*z*x+ay*z*y-az*h*h)/(h*SensorManager.GRAVITY_EARTH);
        double right=(ax*y-ay*x)/(h*SensorManager.GRAVITY_EARTH);
        double t=e.timestamp/1e9;
        double blend=prev==0?1:1-Math.exp(-Math.max(0,t-prev)/0.15);
        prev=t;f+=(forward-f)*blend;r+=(right-r)*blend;ready=true;
        listener.sample(t,f,r);
    }
}
