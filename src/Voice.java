package local.track.speed;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.*;
import android.os.Build;
import android.os.Handler;
import java.util.ArrayDeque;

/** One shared playback path for live cues and the stationary sound check. */
final class Voice {
    interface Listener { void event(String message); }
    final Context context;
    final AudioManager audio;
    final AudioAttributes attrs;
    final Handler handler=new Handler();
    final ArrayDeque<Integer> queue=new ArrayDeque<>();
    final Listener listener;
    final AudioFocusRequest focus;
    MediaPlayer player;
    boolean preferSpeaker,hasFocus;
    int current;
    Voice(Context c,Listener listener){
        context=c;this.listener=listener;audio=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
        AudioAttributes.Builder b=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH);
        if(Build.VERSION.SDK_INT>=29)b.setAllowedCapturePolicy(AudioAttributes.ALLOW_CAPTURE_BY_ALL);
        attrs=b.build();
        focus=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(attrs).setOnAudioFocusChangeListener(change->{
                    if(change==AudioManager.AUDIOFOCUS_LOSS){listener.event("音频焦点已被其他应用接管");close();}
                }).build();
    }
    void say(int target){queue.add(target);if(player==null)next();}
    void next(){
        if(queue.isEmpty()){close();return;}
        current=queue.remove();
        if(!hasFocus)hasFocus=audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        player=new MediaPlayer();MediaPlayer p=player;
        try(AssetFileDescriptor fd=context.getResources().openRawResourceFd(current==50?R.raw.s50:current==100?R.raw.s100:R.raw.s200)){
            p.setAudioAttributes(attrs);p.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            if(preferSpeaker)for(AudioDeviceInfo device:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
                if(device.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER){p.setPreferredDevice(device);break;}}
            p.setOnErrorListener((mp,w,e)->{listener.event("播报失败 ("+w+"/"+e+")");finish(p);return true;});
            p.setOnCompletionListener(mp->finish(p));
            p.setOnPreparedListener(mp->{if(player!=mp)return;mp.start();
                handler.postDelayed(()->{if(player==mp){
                    AudioDeviceInfo route=mp.getRoutedDevice();String label=route==null?"系统输出":routeName(route.getType());
                    listener.event(current+" km/h · "+label+" · 媒体音量 "+audio.getStreamVolume(AudioManager.STREAM_MUSIC)+"/"+audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)+(hasFocus?"":" · 未获音频焦点"));
                }},250);
            });
            p.prepareAsync();
        }catch(Exception e){listener.event("播报失败 · "+e.getClass().getSimpleName());finish(p);}
    }
    static String routeName(int type){
        switch(type){
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:return "手机扬声器";
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:return "蓝牙";
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:return "有线耳机";
            case AudioDeviceInfo.TYPE_USB_DEVICE:case AudioDeviceInfo.TYPE_USB_HEADSET:return "USB 音频";
            default:return "音频设备 "+type;
        }
    }
    void finish(MediaPlayer p){if(player!=p)return;p.release();player=null;next();}
    void close(){handler.removeCallbacksAndMessages(null);queue.clear();if(player!=null){player.release();player=null;}
        if(hasFocus){audio.abandonAudioFocusRequest(focus);hasFocus=false;}}
}
