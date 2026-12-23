package local.track.speed;

import android.content.Context;
import android.content.res.Configuration;
import java.util.Locale;
import android.content.res.AssetFileDescriptor;
import android.media.*;
import android.os.Build;
import android.os.Handler;
import java.util.ArrayDeque;

/** One shared playback path for live cues and the stationary sound check. */
final class Voice {
    interface Listener { void event(String message); }
    Context context;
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
                    if(change==AudioManager.AUDIOFOCUS_LOSS){listener.event(context.getString(R.string.cue_interrupted));close();}
                }).build();
    }
    static boolean chinese(Context c){
        return "zh".equals(c.getResources().getConfiguration().getLocales().get(0).getLanguage());
    }
    int clip(int target){
        if(chinese(context))return target==50?R.raw.s50:target==100?R.raw.s100:R.raw.s200;
        return target==50?R.raw.en50:target==100?R.raw.en100:R.raw.en200;
    }
    // Session files from previous builds store a rendered cue, not resource IDs.
    static String localized(Context ui,String cue){
        if(cue==null||cue.isEmpty())return "";
        boolean sourceIsChinese=false;
        for(int i=0;i<cue.length();i++)if(cue.charAt(i)>='一'&&cue.charAt(i)<='鿿'){sourceIsChinese=true;break;}
        if(sourceIsChinese==chinese(ui))return cue;
        Configuration cfg=new Configuration(ui.getResources().getConfiguration());
        cfg.setLocale(sourceIsChinese?Locale.SIMPLIFIED_CHINESE:Locale.ENGLISH);
        Context original=ui.createConfigurationContext(cfg);
        for(int id:new int[]{R.string.cue_interrupted,R.string.cue_failed,R.string.cue_system,R.string.cue_volume,
                R.string.cue_no_focus,R.string.cue_speaker,R.string.cue_bluetooth,R.string.cue_wired,
                R.string.cue_usb,R.string.cue_device})
            cue=cue.replace(original.getString(id),ui.getString(id));
        return cue;
    }
    void say(int target){queue.add(target);if(player==null)next();}
    void next(){
        if(queue.isEmpty()){close();return;}
        current=queue.remove();
        if(!hasFocus)hasFocus=audio.requestAudioFocus(focus)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        player=new MediaPlayer();MediaPlayer p=player;
        try(AssetFileDescriptor fd=context.getResources().openRawResourceFd(clip(current))){
            p.setAudioAttributes(attrs);p.setDataSource(fd.getFileDescriptor(),fd.getStartOffset(),fd.getLength());
            if(preferSpeaker)for(AudioDeviceInfo device:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)){
                if(device.getType()==AudioDeviceInfo.TYPE_BUILTIN_SPEAKER){p.setPreferredDevice(device);break;}}
            p.setOnErrorListener((mp,w,e)->{listener.event(context.getString(R.string.cue_failed)+" ("+w+"/"+e+")");finish(p);return true;});
            p.setOnCompletionListener(mp->finish(p));
            p.setOnPreparedListener(mp->{if(player!=mp)return;mp.start();
                handler.postDelayed(()->{if(player==mp){
                    AudioDeviceInfo route=mp.getRoutedDevice();String label=route==null?context.getString(R.string.cue_system):routeName(route.getType());
                    listener.event(current+" km/h · "+label+" · "+context.getString(R.string.cue_volume)+" "+audio.getStreamVolume(AudioManager.STREAM_MUSIC)+"/"+audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)+(hasFocus?"":" · "+context.getString(R.string.cue_no_focus)));
                }},250);
            });
            p.prepareAsync();
        }catch(Exception e){listener.event(context.getString(R.string.cue_failed)+" · "+e.getClass().getSimpleName());finish(p);}
    }
    String routeName(int type){
        switch(type){
            case AudioDeviceInfo.TYPE_BUILTIN_SPEAKER:return context.getString(R.string.cue_speaker);
            case AudioDeviceInfo.TYPE_BLUETOOTH_A2DP:case AudioDeviceInfo.TYPE_BLUETOOTH_SCO:return context.getString(R.string.cue_bluetooth);
            case AudioDeviceInfo.TYPE_WIRED_HEADSET:case AudioDeviceInfo.TYPE_WIRED_HEADPHONES:return context.getString(R.string.cue_wired);
            case AudioDeviceInfo.TYPE_USB_DEVICE:case AudioDeviceInfo.TYPE_USB_HEADSET:return context.getString(R.string.cue_usb);
            default:return context.getString(R.string.cue_device)+" "+type;
        }
    }
    void finish(MediaPlayer p){if(player!=p)return;p.release();player=null;next();}
    void close(){handler.removeCallbacksAndMessages(null);queue.clear();if(player!=null){player.release();player=null;}
        if(hasFocus){audio.abandonAudioFocusRequest(focus);hasFocus=false;}}
}
