package local.track.speed;

import android.content.*;
import android.location.Location;
import android.os.SystemClock;
import java.io.*;

/** Append-only recovery log. Only a short trailing incomplete row may be lost on process death. */
final class Journal {
    final File data;
    final SharedPreferences meta;
    RandomAccessFile file;
    Journal(Context c){data=new File(c.getFilesDir(),"current.track");meta=c.getSharedPreferences("recording",0);}
    long open(Session s,SharedPreferences prefs)throws IOException{
        file=new RandomAccessFile(data,"rw");
        long now=SystemClock.elapsedRealtimeNanos(), start=meta.getLong("start",-1);
        if(start>=0 && start<=now && meta.contains("date")){
            s.date=meta.getLong("date",s.date);s.from=meta.getFloat("from",60);s.to=meta.getFloat("to",120);s.customMeters=meta.getFloat("meters",1000);
            long good=0;
            while(file.getFilePointer()<file.length()){
                try{int type=file.readUnsignedByte();if(type!=1 && type!=2)break;
                    double[] p=new double[type==1?6:3];for(int k=0;k<p.length;k++)p[k]=file.readDouble();
                    if(type==1)s.gps.add(p);else s.motion(p[0],p[1],p[2]);good=file.getFilePointer();
                }catch(EOFException tail){break;}
            }file.setLength(good);file.seek(good);return start;
        }
        file.setLength(0);s.from=prefs.getFloat("from",60);s.to=prefs.getFloat("to",120);s.customMeters=prefs.getFloat("meters",1000);
        meta.edit().clear().putLong("start",now).putLong("date",s.date).putFloat("from",(float)s.from).putFloat("to",(float)s.to).putFloat("meters",(float)s.customMeters).commit();
        return now;
    }
    Location origin(Location first){
        Location l=new Location("gps");
        if(!meta.contains("lat"))meta.edit().putLong("lat",Double.doubleToLongBits(first.getLatitude())).putLong("lon",Double.doubleToLongBits(first.getLongitude())).commit();
        l.setLatitude(Double.longBitsToDouble(meta.getLong("lat",0)));l.setLongitude(Double.longBitsToDouble(meta.getLong("lon",0)));return l;
    }
    void append(int type,double[] p){
        if(file==null)return;
        try{java.nio.ByteBuffer b=java.nio.ByteBuffer.allocate(1+8*p.length);b.put((byte)type);for(double v:p)b.putDouble(v);file.write(b.array());}
        catch(IOException ex){android.util.Log.e("TrackRecorder","Journal write failed",ex);close();}
    }
    void close(){if(file!=null)try{file.close();}catch(IOException ignored){}file=null;}
    void clear(){close();meta.edit().clear().commit();data.delete();}
}
