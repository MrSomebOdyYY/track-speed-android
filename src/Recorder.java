package local.track.speed;

import android.app.*;
import android.content.*;
import android.content.pm.ServiceInfo;
import android.hardware.SensorManager;
import android.location.*;
import android.os.*;
import android.util.Log;
import java.io.File;

public class Recorder extends Service implements LocationListener {
    static Recorder running;
    static final String END="local.track.speed.END";
    static final String CHANNEL="recording";
    static final int ID=37;
    final Alerts alerts=new Alerts();
    final Session session=new Session();
    LocationManager gps; Motion motion; Voice sound; Location origin,previous;
    long startNs,lastFix; double lastImu=-1,forward,right,velocity=Double.NaN;
    boolean recording,hasMotion;
    Context ui;
    int qualityMessage=R.string.rec_wait;
    String quality="",lastCue="";
    PowerManager.WakeLock wake;
    Journal journal;
    SharedPreferences prefs;
    public IBinder onBind(Intent i){return null;}
    public void onCreate(){super.onCreate();
        prefs=getSharedPreferences("Main",MODE_PRIVATE);
        gps=(LocationManager)getSystemService(LOCATION_SERVICE);motion=new Motion((SensorManager)getSystemService(SENSOR_SERVICE),this::imu);
        refreshLanguage();
        sound=new Voice(ui,msg->{lastCue=msg;session.audio=msg;Log.i("TrackVoice",msg);});
    }
    void refreshLanguage(){
        ui=Lang.context(this);
        if(qualityMessage!=0)quality=ui.getString(qualityMessage);
        if(sound!=null)sound.context=ui;
        lastCue=Voice.localized(ui,lastCue);
        NotificationManager notifications=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        notifications.createNotificationChannel(new NotificationChannel(CHANNEL,ui.getString(R.string.rec_channel),NotificationManager.IMPORTANCE_LOW));
        if(recording)notifications.notify(ID,notification());
    }
    Notification notification(){
        PendingIntent open=PendingIntent.getActivity(this,1,new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent stop=PendingIntent.getService(this,2,new Intent(this,Recorder.class).setAction(END),PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Builder(ui,CHANNEL).setSmallIcon(android.R.drawable.ic_menu_mylocation).setContentTitle(ui.getString(R.string.rec_title))
                .setContentText(ui.getString(R.string.rec_body)).setOngoing(true).setOnlyAlertOnce(true).setContentIntent(open)
                .addAction(android.R.drawable.ic_media_pause,ui.getString(R.string.rec_stop),stop).build();
    }
    public int onStartCommand(Intent i,int flags,int id){
        if(i!=null && END.equals(i.getAction())){finish();return START_NOT_STICKY;}
        if(recording)return START_STICKY;
        if(Build.VERSION.SDK_INT>=29)startForeground(ID,notification(),ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION);
        else startForeground(ID,notification());
        try{
            wake=((PowerManager)getSystemService(POWER_SERVICE)).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK,"TrackSpeed:Recording");wake.acquire();
            journal=new Journal(this);startNs=journal.open(session,prefs);
            if(!session.gps.isEmpty()){double[] p=session.gps.get(session.gps.size()-1);alerts.sample(p[1]);}
            sound.preferSpeaker=prefs.getBoolean("speaker",false);
            recording=true;running=this;lastFix=SystemClock.elapsedRealtime();
            gps.requestLocationUpdates(LocationManager.GPS_PROVIDER,0,0,this);hasMotion=motion.start();
            return START_STICKY;
        }catch(Exception e){Log.e("TrackRecorder","Start failed",e);stopSelf();return START_NOT_STICKY;}
    }
    void imu(double t,double f,double r){
        double elapsed=t-startNs/1e9;if(!recording||elapsed<0||t-lastImu<0.095)return;
        lastImu=t;forward=f;right=r;session.motion(elapsed,f,r);
        journal.append(2,session.imu.get(session.imu.size()-1));
    }
    public void onLocationChanged(Location l){
        if(!recording||!l.hasSpeed()||l.isFromMockProvider()||!l.hasAccuracy()||l.getAccuracy()>30||
                (l.hasSpeedAccuracy()&&l.getSpeedAccuracyMetersPerSecond()>2)||SystemClock.elapsedRealtime()-l.getElapsedRealtimeNanos()/1000000>2500)return;
        double t=(l.getElapsedRealtimeNanos()-startNs)/1e9,v=l.getSpeed()*3.6;
        if(!Double.isFinite(v)||v<0||t<0||(!session.gps.isEmpty()&&t<=session.gps.get(session.gps.size()-1)[0]))return;
        if(origin==null){origin=journal.origin(l);}
        double d=origin.distanceTo(l),bearing=Math.toRadians(origin.bearingTo(l));
        double[] row={t,v,d*Math.sin(bearing),d*Math.cos(bearing),l.hasAltitude()?l.getAltitude():Double.NaN,l.getAccuracy()};
        session.gps.add(row);journal.append(1,row);
        double dt=previous==null?0:(l.getElapsedRealtimeNanos()-previous.getElapsedRealtimeNanos())/1e9;
        qualityMessage=0;
        quality="GPS ±"+Main.num(l.getAccuracy(),0)+" m"+(dt>0&&dt<=2.5?"    "+Main.num(1/dt,1)+" Hz    "+Main.num((v/3.6-previous.getSpeed())/dt,2)+" m/s²":"");
        velocity=v;lastFix=SystemClock.elapsedRealtime();previous=l;
        int cues=alerts.sample(v);
        if(prefs.getBoolean("voice",true))for(int k=0;k<Alerts.TARGETS.length;k++)if((cues&(1<<k))!=0){
            sound.say(Alerts.TARGETS[k]);}
    }
    void finish(){
        if(recording){
            recording=false;session.note="手动结束";
            try{File dir=new File(getFilesDir(),"runs");dir.mkdirs();
                if(!session.gps.isEmpty()||!session.imu.isEmpty())session.save(dir);
                journal.clear();
            }catch(Exception ex){Log.e("TrackRecorder","Save failed; journal retained",ex);}
        }
        stopForeground(true);stopSelf();
    }
    public void onDestroy(){
        recording=false;if(running==this)running=null;
        if(wake!=null&&wake.isHeld())wake.release();gps.removeUpdates(this);motion.stop();sound.close();if(journal!=null)journal.close();super.onDestroy();
    }
    public void onProviderDisabled(String p){qualityMessage=R.string.rec_disabled;quality=ui.getString(qualityMessage);velocity=Double.NaN;}
    public void onProviderEnabled(String p){}public void onStatusChanged(String p,int s,Bundle b){}
}
