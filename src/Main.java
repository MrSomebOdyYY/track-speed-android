package local.track.speed;

import android.Manifest;
import android.app.*;
import android.os.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.graphics.Typeface;
import android.location.*;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.text.SimpleDateFormat;
import org.json.*;

public class Main extends Activity {
    Session session=new Session(),reference;
    int channel,seen=-1;
    boolean active,pending,reviewing;
    double liveForward,liveRight;
    Motion motion;
    Voice preview;
    Handler handler=new Handler();
    FrameLayout root,drawer;
    LinearLayout panel,tabs;
    float downX,downY;
    int mint=Chart.MINT, muted=Chart.SLATE;
    TextView speed,status,gforce,quality,figures,legend;
    Button action,history,options,details;
    Chart chart;
    File dir;
    static String num(double x,int dec){return Double.isFinite(x)?String.format(Locale.US,"%."+dec+"f",x):"—";}
    int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    TextView label(LinearLayout parent,String s,int size,int color){
        TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);parent.addView(v);return v;
    }
    Button button(LinearLayout row,String name,Runnable click){
        Button b=new Button(this);b.setText(name);b.setTextSize(14);b.setAllCaps(false);
        row.addView(b,new LinearLayout.LayoutParams(0,-2,1));b.setOnClickListener(v->click.run());return b;
    }
    @Override protected void attachBaseContext(Context base){
        super.attachBaseContext(Lang.context(base));
    }

    // Keep the current chart, demo or history comparison when the localized UI is rebuilt.
    static final class Dashboard {
        final Session current, reference;
        final int channel;
        final boolean reviewing, active;
        Dashboard(Main ui){
            current=ui.session;reference=ui.reference;channel=ui.channel;
            reviewing=ui.reviewing;active=ui.active;
        }
    }
    @Override public Object onRetainNonConfigurationInstance(){return new Dashboard(this);}

    private void switchLanguage(){
        if(pending)return;
        Lang.toggle(this);
        if(Recorder.running!=null)Recorder.running.refreshLanguage();
        recreate();
    }

    public void onCreate(Bundle b){
        super.onCreate(b);dir=new File(getFilesDir(),"runs");dir.mkdirs();
        setVolumeControlStream(android.media.AudioManager.STREAM_MUSIC);
        preview=new Voice(this,msg->{quality.setText(msg);toast(msg);});
        root=new FrameLayout(this);setContentView(root);
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setBackgroundColor(0xff101a24);
        box.setPadding(dp(14),dp(6),dp(14),dp(8));root.addView(box);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);box.addView(header);
        Button hamburger=new Button(this);hamburger.setText("☰");hamburger.setTextSize(22);hamburger.setContentDescription(getString(R.string.open_menu));
        header.addView(hamburger,new LinearLayout.LayoutParams(dp(60),dp(48)));hamburger.setOnClickListener(v->openDrawer());
        TextView title=label(header,getString(R.string.app_name),24,-1);
        title.setPadding(dp(8),0,0,0);
        title.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
        Button language=new Button(this, null, android.R.attr.borderlessButtonStyle);
        language.setText(R.string.other_language);
        language.setContentDescription(getString(R.string.switch_language));
        language.setTextLocale(Lang.chinese(this)?Locale.ENGLISH:Locale.SIMPLIFIED_CHINESE);
        language.setAllCaps(false);language.setTextColor(mint);language.setTextSize(15);
        language.setMinWidth(dp(72));language.setOnClickListener(v->switchLanguage());
        header.addView(language,new LinearLayout.LayoutParams(-2,dp(48)));
        status=label(box,getString(R.string.mount_hint),15,muted);
        LinearLayout dash=new LinearLayout(this);dash.setGravity(Gravity.CENTER_VERTICAL);box.addView(dash);
        speed=label(dash,"—",58,mint);speed.setTypeface(Typeface.DEFAULT_BOLD);label(dash,"  km/h",18,muted);
        gforce=label(box,getString(R.string.g_wait),20,-1);
        quality=label(box,getString(R.string.gps_wait),13,muted);figures=label(box,"",17,-1);
        tabs=new LinearLayout(this);box.addView(tabs);
        button(tabs,getString(R.string.speed_tab),()->select(0));button(tabs,getString(R.string.g_tab),()->select(1));button(tabs,getString(R.string.route_tab),()->select(2));
        legend=label(box,"",13,muted);chart=new Chart(this);box.addView(chart,new LinearLayout.LayoutParams(-1,0,1));
        action=new Button(this);box.addView(action,new LinearLayout.LayoutParams(-1,dp(100)));action.setTextSize(30);action.setAllCaps(false);
        action.setTypeface(Typeface.DEFAULT_BOLD);action.setOnClickListener(v->{if(active)finishRun();else begin();});
        setupDrawer();
        Dashboard previous=(Dashboard)getLastNonConfigurationInstance();
        if(previous==null || previous.active && Recorder.running==null){
            restore();
        }else{
            channel=previous.channel;
            if(!previous.current.gps.isEmpty() || !previous.current.imu.isEmpty()){
                showSession(previous.current);
                reviewing=previous.reviewing;
                if(previous.reference!=null)compare(previous.reference);
            }
        }
        refresh();
    }
    void setupDrawer(){
        drawer=new FrameLayout(this);drawer.setBackgroundColor(0x99000000);root.addView(drawer);drawer.setOnClickListener(v->closeDrawer());
        panel=new LinearLayout(this);panel.setClickable(true);panel.setOrientation(1);panel.setPadding(dp(16),dp(24),dp(16),dp(8));
        panel.setBackgroundColor(0xff192b39);drawer.addView(panel,new FrameLayout.LayoutParams(dp(260),-1,Gravity.LEFT));
        label(panel,getString(R.string.app_name),24,-1);history=menuItem(getString(R.string.history_menu),()->history(false));
        details=menuItem(getString(R.string.results_menu),()->{if(session.gps.isEmpty())toast(getString(R.string.empty_export));else results();});
        options=menuItem(getString(R.string.test_settings),this::settings);drawer.setVisibility(View.GONE);
    }
    Button menuItem(String text,Runnable task){Button b=new Button(this);b.setText(text);b.setGravity(Gravity.LEFT|Gravity.CENTER_VERTICAL);
        b.setAllCaps(false);b.setTextSize(18);panel.addView(b,new LinearLayout.LayoutParams(-1,dp(64)));b.setOnClickListener(v->{closeDrawer();task.run();});return b;}
    void openDrawer(){drawer.setVisibility(View.VISIBLE);drawer.bringToFront();}
    void closeDrawer(){drawer.setVisibility(View.GONE);}
    public boolean dispatchTouchEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){downX=e.getX();downY=e.getY();}
        if(e.getActionMasked()==MotionEvent.ACTION_UP && Math.abs(e.getY()-downY)<dp(64)){
            float dx=e.getX()-downX;if((downX<dp(44)&&dx>dp(50))||(drawer.getVisibility()==View.VISIBLE&&dx< -dp(50))){
                MotionEvent cancel=MotionEvent.obtain(e);cancel.setAction(MotionEvent.ACTION_CANCEL);super.dispatchTouchEvent(cancel);cancel.recycle();
                if(dx>0)openDrawer();else closeDrawer();return true;}}
        return super.dispatchTouchEvent(e);
    }
    public void onBackPressed(){if(drawer.getVisibility()==View.VISIBLE)closeDrawer();else if(reviewing && active){reviewing=false;seen=-1;sync();}else super.onBackPressed();}
    void select(int c){
        if(c!=channel || !tabs.getChildAt(c).isSelected()){
            for(int i=0;i<tabs.getChildCount();i++){
                Button tab=(Button)tabs.getChildAt(i);
                boolean selected=i==c;
                tab.setSelected(selected);
                tab.setTextColor(selected?mint:0xffdae4ec);
                tab.setBackgroundTintList(android.content.res.ColorStateList.valueOf(selected?0xff1b4847:0xff213240));
            }
        }
        channel=c;
        legend.setText(c==2?R.string.route_label:c==1?R.string.g_label:
                reference==null?R.string.speed_label:R.string.compare_label);
        chart.invalidate();
    }
    void refresh(){
        session.updateDashboard();
        figures.setText(getString(R.string.stats,duration(session.zeroToHundred.best),
                duration(session.zeroToTwoHundred.best),num(session.meters,0),num(session.peak,1)));
        action.setText(active?getString(R.string.stop_test):getString(R.string.start_test));action.setEnabled(!pending);action.setTextColor(0xff102421);
        action.setBackgroundTintList(android.content.res.ColorStateList.valueOf(active?0xffffb280:mint));select(channel);
    }
    String duration(double[] v){return v==null?"—":num(v[0],1)+" s";}
    void begin(){
        if(checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION},1);return;}
        if(!((LocationManager)getSystemService(LOCATION_SERVICE)).isProviderEnabled(LocationManager.GPS_PROVIDER)){
            status.setText(getString(R.string.enable_gps));return;}
        pending=true;reviewing=false;reference=null;seen=-1;action.setEnabled(false);
        startForegroundService(new Intent(this,Recorder.class));
        handler.postDelayed(()->{pending=false;sync();action.setEnabled(true);},800);
    }
    void finishRun(){Recorder r=Recorder.running;if(r!=null){reviewing=false;r.finish();session=r.session;}sync();}
    public void onRequestPermissionsResult(int q,String[] p,int[] grant){super.onRequestPermissionsResult(q,p,grant);
        if(q==1 && checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==0)begin();else status.setText(getString(R.string.precise_gps));}
    final Runnable tick=new Runnable(){public void run(){sync();handler.postDelayed(this,450);}};
    void sync(){
        Recorder r=Recorder.running;
        if(r==null||!r.recording){
            if(active){active=false;getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);restore();refresh();}
            return;
        }
        boolean fresh=!active;active=true;
        if(fresh)getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        if(reviewing)return;
        session=r.session;motion=r.motion;liveForward=r.forward;liveRight=r.right;
        boolean gap=SystemClock.elapsedRealtime()-r.lastFix>3000;
        status.setText(getString(R.string.recording_status,num((SystemClock.elapsedRealtimeNanos()-r.startNs)/1e9,0))
                +(gap?" · "+getString(R.string.await_fix):""));
        speed.setText(gap?"—":num(r.velocity,1));quality.setText(gap?getString(R.string.gap):r.quality);
        if(!r.lastCue.isEmpty())quality.append("\n"+r.lastCue);
        gforce.setText(r.hasMotion&&motion.ready?getString(R.string.g_status,num(liveForward,2),num(liveRight,2)):getString(R.string.motion_wait));
        if(fresh||seen!=session.gps.size()){seen=session.gps.size();refresh();}else if(channel==1)chart.invalidate();
    }
    protected void onStart(){super.onStart();handler.post(tick);}
    protected void onStop(){handler.removeCallbacks(tick);super.onStop();}
    protected void onDestroy(){handler.removeCallbacksAndMessages(null);preview.close();super.onDestroy();}
    void restore(){
        File[] files=files();
        try{if(files.length>0){showSession(Session.read(files[0]));return;}
            String old=getPreferences(0).getString("last","");if(old.isEmpty())return;
            JSONArray a=new JSONArray(old);Session s=new Session();s.gps.addAll(Session.decode(a.getJSONArray(3)));
            s.note="从 1.0 导入";s.save(dir);showSession(s);
        }catch(Exception e){status.setText(getString(R.string.load_error));}
    }
    File[] files(){File[] list=dir.listFiles((folder,name)->name.endsWith(".json"));if(list==null)return new File[0];
        Arrays.sort(list,(a,b)->b.getName().compareTo(a.getName()));return list;}
    String stamp(long date){return new SimpleDateFormat("yyyy-MM-dd HH:mm:ss",Locale.getDefault()).format(new Date(date));}
    // Old files use Chinese note keys. Translate only for display and export.
    String noteText(String note){
        switch(note){
            case "模拟示例":return getString(R.string.note_demo);
            case "从 1.0 导入":return getString(R.string.note_import);
            case "手动结束":return getString(R.string.note_end);
            default:return note;
        }
    }
    void compare(Session other){
        reference=other;
        select(0);
        status.setText(getString(R.string.orange_time,stamp(other.date)));
    }
    void showSession(Session s){
        reviewing=active;session=s;reference=null;
        boolean demo="模拟示例".equals(s.note);
        status.setText(demo?getString(R.string.demo_notice):stamp(s.date)+" · "+noteText(s.note));
        speed.setText("—");
        quality.setText(demo?getString(R.string.demo_quality):s.audio.isEmpty()?getString(R.string.history_title)
                :getString(R.string.previous_call,Voice.localized(this,s.audio)));
        gforce.setText(s.imu.isEmpty()?getString(R.string.no_g)
                :getString(R.string.g_peaks,num(s.maxForward,2),num(s.maxSide,2)));
        refresh();
    }
    void history(boolean comparison){
        File[] list=files();if(list.length==0){new AlertDialog.Builder(this).setTitle(getString(R.string.empty_runs)).setMessage(getString(R.string.demo_hint)).setPositiveButton(getString(R.string.demo_open),(d,w)->demo()).setNegativeButton(getString(R.string.close),null).show();return;}
        ArrayList<File> items=new ArrayList<>();ArrayList<String> labels=new ArrayList<>();
        for(File f:list){long date=Long.parseLong(f.getName().replace(".json",""));if(comparison && date==session.date)continue;
            items.add(f);labels.add(stamp(date));}
        if(items.isEmpty()){toast(getString(R.string.compare_min));return;}
        AlertDialog.Builder dlg=new AlertDialog.Builder(this).setTitle(comparison?getString(R.string.compare_pick):getString(R.string.history_title));
        dlg.setItems(labels.toArray(new String[0]),(d,i)->{try{Session s=Session.read(items.get(i));if(comparison)compare(s);else showSession(s);}catch(Exception e){toast(getString(R.string.read_error));}});
        if(!comparison && !session.gps.isEmpty())dlg.setNeutralButton(getString(R.string.compare_current),(d,w)->history(true));
        if(!comparison)dlg.setPositiveButton(getString(R.string.demo_open),(d,w)->demo());
        dlg.setNegativeButton(getString(R.string.close),null).show();
    }
    void demo(){
        Session s=new Session();s.note="模拟示例";double distance=0,last=0;
        for(int i=0;i<=80;i++){
            double t=i*0.25,v=t<=10?12*t:Math.max(0,120-(t-10)*16);
            distance+=(last+v)*0.25/7.2;
            s.gps.add(new double[]{t,v,0,distance,10+distance*0.01,3});
            s.motion(t,t==0?0:(v-last)/0.25/3.6/9.80665,0.06*Math.sin(t));
            last=v;
        }
        showSession(s);select(1);
    }
    double pref(String key,double def){return getPreferences(0).getFloat(key,(float)def);}
    void settings(){
        LinearLayout box=new LinearLayout(this);box.setOrientation(1);box.setPadding(dp(18),0,dp(18),0);
        label(box,getString(R.string.phone_position),15,-1);
        EditText lo=input(box,getString(R.string.speed_from),pref("from",60)),hi=input(box,getString(R.string.speed_to),pref("to",120)),dist=input(box,getString(R.string.distance_set),pref("meters",1000));
        CheckBox speaker=new CheckBox(this);box.addView(speaker);speaker.setText(getString(R.string.speaker_pref));speaker.setChecked(getPreferences(0).getBoolean("speaker",false));
        CheckBox voice=new CheckBox(this);box.addView(voice);voice.setText(getString(R.string.voice_pref));voice.setChecked(getPreferences(0).getBoolean("voice",true));
        label(box,getString(R.string.voice_try),14,muted);
        LinearLayout tests=new LinearLayout(this);box.addView(tests);
        TextView route=label(box,getString(R.string.output_help),14,muted);
        for(int target:Alerts.TARGETS){
            button(tests,String.valueOf(target),()->{
                preview.close();
                preview=new Voice(this,msg->{route.setText(msg);quality.setText(msg);});
                preview.preferSpeaker=speaker.isChecked();preview.say(target);
            });
        }
        ScrollView sc=new ScrollView(this);sc.addView(box);
        AlertDialog dlg=new AlertDialog.Builder(this).setTitle(getString(R.string.test_settings)).setView(sc).setPositiveButton(getString(R.string.save),null).setNegativeButton(getString(R.string.cancel),null).create();
        dlg.show();dlg.getButton(-1).setOnClickListener(v->{try{
            float f=Float.parseFloat(lo.getText().toString()),t=Float.parseFloat(hi.getText().toString()),m=Float.parseFloat(dist.getText().toString());
            if(!(f>=0&&t>=0&&f!=t&&f<=600&&t<=600&&m>0&&m<=100000))throw new NumberFormatException();
            getPreferences(0).edit().putFloat("from",f).putFloat("to",t).putFloat("meters",m).putBoolean("speaker",speaker.isChecked()).putBoolean("voice",voice.isChecked()).apply();if(Recorder.running!=null)Recorder.running.sound.preferSpeaker=speaker.isChecked();dlg.dismiss();
        }catch(NumberFormatException ex){toast(getString(R.string.inputs_invalid));}});
    }
    EditText input(LinearLayout box,String name,double value){label(box,name,13,muted);EditText e=new EditText(this);e.setSingleLine(true);
        e.setInputType(8194);e.setText(num(value,value%1==0?0:1));box.addView(e);return e;}
    void results(){
        Analysis a=new Analysis(session.gps);StringBuilder s=new StringBuilder();
        for(double[] k:new double[][]{{0,60},{0,100},{0,96.56064},{80,120},{100,200},{0,200},{100,0},{60,0},{session.from,session.to}}){
            double[] v=a.interval(k[0],k[1]);String name=k[1]==96.56064?"0–60 mph":num(k[0],0)+"–"+num(k[1],0)+" km/h";
            s.append(name+"     "+duration(v)+(v!=null&&k[0]>k[1]?"   "+num(v[1],1)+" m":"")+"\n");
        }
        s.append("\n"+getString(R.string.total_distance,num(a.length(),0))+"\n");
        s.append("\n"+getString(R.string.split_heading)+"\n");for(double m:new double[]{18.288,100,200,201.168,400,402.336,session.customMeters}){
            double[] v=a.atDistance(m);s.append(num(m,2)+" m     "+duration(v)+(v==null?"":"   "+num(v[2],1)+" km/h")+"\n");}
        s.append("\n"+getString(R.string.gps_heading)+"\n"+num(a.positive,2)+" / "+num(a.negative,2)+" m/s²\n");
        if(!session.imu.isEmpty())s.append(getString(R.string.long_peak)+" "+num(session.maxForward,2)+" / "+num(session.minForward,2)+" g\n"+getString(R.string.lateral_peak)+" "+num(session.maxSide,2)+" g\n");
        double[] first=session.gps.get(0),last=session.gps.get(session.gps.size()-1);
        if(first.length>4&&last.length>4&&a.length()>=100&&Double.isFinite(last[4]-first[4]))
            s.append(getString(R.string.slope_avg)+" "+num(100*(last[4]-first[4])/a.length(),1)+" %\n");
        s.append("\n"+getString(R.string.stop_explain));
        new AlertDialog.Builder(this).setTitle(getString(R.string.test_results)).setMessage(s).setPositiveButton(getString(R.string.close),null)
            .setNeutralButton(getString(R.string.export_csv),(d,w)->export()).show();
    }
    void export(){Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/csv");
        i.putExtra(Intent.EXTRA_TITLE,getString(R.string.app_name)+"-"+noteText(session.note)+"-"+session.date+".csv");startActivityForResult(i,8);}
    protected void onActivityResult(int q,int result,Intent data){super.onActivityResult(q,result,data);
        if(q!=8||result!=RESULT_OK||data==null||data.getData()==null)return;
        try(Writer out=new OutputStreamWriter(getContentResolver().openOutputStream(data.getData()),"UTF-8")){
            if("模拟示例".equals(session.note))out.write("# simulated example\n");
            out.write("source,time_s,speed_kmh,distance_m,east_m,north_m,altitude_m,accuracy_m,longitudinal_g,lateral_g\n");
            Analysis a=new Analysis(session.gps);for(int i=0;i<session.gps.size();i++){double[] p=session.gps.get(i);
                out.write("GPS,"+p[0]+","+p[1]+","+a.distance[i]);for(int k=2;k<=5;k++)out.write(","+(p.length>k&&Double.isFinite(p[k])?Double.toString(p[k]):""));out.write(",,\n");}
            for(double[] p:session.imu)out.write("IMU,"+p[0]+",,,,,,,"+p[1]+","+p[2]+"\n");
            toast(getString(R.string.export_ok));}catch(Exception e){toast(getString(R.string.export_error));}
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
}
