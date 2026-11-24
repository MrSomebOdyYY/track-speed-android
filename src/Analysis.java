package local.track.speed;

import java.util.ArrayList;

// GPS rows: elapsed seconds, km/h, relative east/north m, altitude m, accuracy m.
final class Analysis {
    static final double NA = Double.NaN;
    final ArrayList<double[]> gps;
    final double[] distance;
    double peak, positive, negative;
    Analysis(ArrayList<double[]> gps) {
        this.gps = gps;
        distance = new double[gps.size()];
        for (int i=0; i<gps.size(); i++) {
            double[] b=gps.get(i);
            peak=Math.max(peak,b[1]);
            if(i==0) continue;
            double[] a=gps.get(i-1);
            double dt=b[0]-a[0];
            distance[i]=distance[i-1];
            if(dt<=0 || dt>2.5)continue;
            distance[i]+=dt*(a[1]+b[1])/7.2;
            double accel=(b[1]-a[1])/(dt*3.6);
            positive=Math.max(positive,accel);
            negative=Math.min(negative,accel);
        }
    }
    double length(){return distance.length==0?0:distance[distance.length-1];}
    static double segmentDistance(double initial,double end,double dt,double fraction){
        return dt*fraction*(initial+(end-initial)*fraction/2)/3.6;
    }
    // Returns best completed interval: duration, total meters, terminal km/h.
    // Standing finish uses the first <=1 km/h sample (GPS stop threshold).
    double[] interval(double from,double to){
        boolean accel=to>from;
        double begin=NA;
        double startDistance=0;
        double[] best=null;
        for(int i=1;i<gps.size();i++){
            double[] a=gps.get(i-1), b=gps.get(i);
            double dt=b[0]-a[0], dv=b[1]-a[1];
            if(dt<=0||dt>2.5){begin=NA;continue;}
            if(from==0 && a[1]<=1 && b[1]>1){begin=a[0];startDistance=distance[i-1];}
            if(from==0 && b[1]<=1)begin=NA;
            if((accel && dv<=0)||(!accel && dv>=0)) {
                if(from!=0 && (accel?b[1]<from:b[1]>from)) begin=NA;
                continue;
            }
            if(from!=0 && (accel?a[1]<=from && b[1]>=from:a[1]>=from && b[1]<=from)){
                double f=(from-a[1])/dv;
                begin=a[0]+dt*f;
                startDistance=distance[i-1]+segmentDistance(a[1],b[1],dt,f);
            }
            double target=to==0?1:to;
            if(Double.isFinite(begin) && (accel?a[1]<=target && b[1]>=target:a[1]>=target && b[1]<=target)){
                double f=to==0?1:(target-a[1])/dv;
                double duration=a[0]+dt*f-begin;
                if(best==null || duration<best[0])
                    best=new double[]{duration,distance[i-1]+segmentDistance(a[1],b[1],dt,f)-startDistance,to};
                begin=NA;
            }
        }
        return best;
    }
    double[] atDistance(double meters){
        double startTime=NA,startDistance=0;
        double[] best=null;
        for(int i=1;i<distance.length;i++){
            double[] a=gps.get(i-1), b=gps.get(i);
            double dt=b[0]-a[0];
            if(dt<=0||dt>2.5||b[1]<=1){startTime=NA;continue;}
            if(a[1]<=1){startTime=a[0];startDistance=distance[i-1];}
            if(!Double.isFinite(startTime)||distance[i]-startDistance<meters)continue;
            double s=startDistance+meters-distance[i-1];
            double u=a[1]/3.6, acc=(b[1]-a[1])/3.6/dt;
            double v=Math.sqrt(Math.max(0,u*u+2*acc*s));
            double elapsed=a[0]-startTime+2*s/(u+v);
            if(best==null||elapsed<best[0])best=new double[]{elapsed,meters,v*3.6};
            startTime=NA;
        }
        return best;
    }
}
