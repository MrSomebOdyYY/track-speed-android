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
            if(!validGap(dt))continue;
            distance[i]+=segmentDistance(a[1],b[1],dt,1);
            double accel=(b[1]-a[1])/(dt*3.6);
            positive=Math.max(positive,accel);
            negative=Math.min(negative,accel);
        }
    }
    double length(){return distance.length==0?0:distance[distance.length-1];}
    static double segmentDistance(double initial,double end,double dt,double fraction){
        return dt*fraction*(initial+(end-initial)*fraction/2)/3.6;
    }
    static boolean validGap(double dt) { return dt > 0 && dt <= 2.5; }

    // Shared by the live dashboard and the saved results page.
    static final class Interval {
        final double from, to;
        double begin = NA, startDistance;
        double[] best;

        Interval(double from, double to) { this.from = from; this.to = to; }

        void add(double[] a, double[] b, double previousDistance) {
            double dt = b[0] - a[0];
            if (!validGap(dt)) { begin = NA; return; }
            boolean accelerating = to > from;
            double dv = b[1] - a[1];
            if (from == 0 && a[1] <= 1 && b[1] > 1) {
                begin = a[0];
                startDistance = previousDistance;
            }
            if (from == 0 && b[1] <= 1) begin = NA;
            if (accelerating ? dv <= 0 : dv >= 0) {
                if (from != 0 && (accelerating ? b[1] < from : b[1] > from)) begin = NA;
                return;
            }
            if (from != 0 && crosses(a[1], b[1], from, accelerating)) {
                double fraction = (from - a[1]) / dv;
                begin = a[0] + dt * fraction;
                startDistance = previousDistance + segmentDistance(a[1], b[1], dt, fraction);
            }
            double target = to == 0 ? 1 : to;
            if (!Double.isFinite(begin) || !crosses(a[1], b[1], target, accelerating)) return;

            // For braking to zero use the first observed stopped sample.
            double fraction = to == 0 ? 1 : (target - a[1]) / dv;
            double duration = a[0] + dt * fraction - begin;
            if (best == null || duration < best[0]) {
                double meters = previousDistance + segmentDistance(a[1], b[1], dt, fraction) - startDistance;
                best = new double[]{duration, meters, to};
            }
            begin = NA;
        }

        private boolean crosses(double first, double last, double target, boolean up) {
            return up ? first <= target && last >= target : first >= target && last <= target;
        }
    }

    double[] interval(double from,double to){
        Interval interval = new Interval(from, to);
        for (int i = 1; i < gps.size(); i++) interval.add(gps.get(i-1), gps.get(i), distance[i-1]);
        return interval.best;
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
