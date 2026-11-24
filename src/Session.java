package local.track.speed;
import java.util.*;
import java.io.*;
import android.util.AtomicFile;
import org.json.*;

final class Session {
    long date=System.currentTimeMillis();
    String note="",audio="";
    double from=60,to=120,customMeters=1000;
    final ArrayList<double[]> gps=new ArrayList<>(), imu=new ArrayList<>();
    double maxForward,minForward,maxSide;
    final Analysis.Interval zeroToHundred = new Analysis.Interval(0, 100);
    final Analysis.Interval zeroToTwoHundred = new Analysis.Interval(0, 200);
    private int counted;
    double peak = Double.NaN, meters;

    void updateDashboard() {
        while (counted < gps.size()) {
            double[] current = gps.get(counted);
            if (counted > 0) {
                double[] previous = gps.get(counted - 1);
                zeroToHundred.add(previous, current, meters);
                zeroToTwoHundred.add(previous, current, meters);
                double dt = current[0] - previous[0];
                if (Analysis.validGap(dt)) meters += Analysis.segmentDistance(previous[1], current[1], dt, 1);
            }
            if (Double.isFinite(current[1]) && (!Double.isFinite(peak) || current[1] > peak)) peak = current[1];
            counted++;
        }
    }
    void motion(double t,double f,double r){
        imu.add(new double[]{t,f,r});
        maxForward=Math.max(maxForward,f); minForward=Math.min(minForward,f);maxSide=Math.max(maxSide,Math.abs(r));
    }
    private static void writeRows(android.util.JsonWriter writer,List<double[]> rows)throws IOException{
        writer.beginArray();
        for(double[] row:rows){
            writer.beginArray();
            for(double value:row){
                if(Double.isFinite(value))writer.value(value);else writer.nullValue();
            }
            writer.endArray();
        }
        writer.endArray();
    }
    static List<double[]> decode(JSONArray rows)throws JSONException{
        List<double[]> pts=new ArrayList<>();
        for(int i=0;i<rows.length();i++){JSONArray a=rows.getJSONArray(i);double[] p=new double[a.length()];
            for(int k=0;k<p.length;k++)p[k]=a.optDouble(k,Double.NaN);pts.add(p);}
        return pts;
    }
    void save(File dir)throws Exception{
        AtomicFile file=new AtomicFile(new File(dir,date+".json"));
        FileOutputStream out=file.startWrite();
        try{
            android.util.JsonWriter writer=new android.util.JsonWriter(
                    new BufferedWriter(new OutputStreamWriter(out,"UTF-8")));
            writer.beginObject();
            writer.name("date").value(date);writer.name("note").value(note);writer.name("audio").value(audio);
            writer.name("from").value(from);writer.name("to").value(to);writer.name("meters").value(customMeters);
            writer.name("gps");writeRows(writer,gps);
            writer.name("imu");writeRows(writer,imu);
            writer.endObject();writer.flush();
            file.finishWrite(out);
        }
        catch(Exception ex){file.failWrite(out);throw ex;}
    }
    static Session read(File f)throws Exception{
        JSONObject j=new JSONObject(new String(new AtomicFile(f).readFully(),"UTF-8"));Session s=new Session();
        s.date=j.getLong("date");s.note=j.getString("note");s.audio=j.optString("audio","");s.from=j.getDouble("from");s.to=j.getDouble("to");s.customMeters=j.getDouble("meters");
        s.gps.addAll(decode(j.getJSONArray("gps")));
        for(double[] p:decode(j.getJSONArray("imu")))s.motion(p[0],p[1],p[2]);
        return s;
    }
}
