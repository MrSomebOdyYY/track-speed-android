package local.track.speed;

import java.util.ArrayList;

public class MeasurementTest {
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    public static void main(String[] args) {
        Alerts alerts = new Alerts();
        double[] speeds = {38, 50, 51, 49, 50, 45, 50, 98, 101, 200, 199, 201, 190, 200};
        int[] expected = {0, 1, 0, 0, 0, 0, 1, 0, 2, 4, 0, 0, 0, 4};
        for (int i = 0; i < speeds.length; i++) {
            check(alerts.sample(speeds[i]) == expected[i], "threshold at sample " + i);
        }
        Alerts moving = new Alerts();
        check(moving.sample(110) == 0, "no retroactive announcements");
        check(moving.sample(90) == 0 && moving.sample(105) == 2, "rolling 100");
        Alerts jump = new Alerts();
        check(jump.sample(0) == 0 && jump.sample(201) == 7, "all crossings are queued");

        ArrayList<double[]> gps = new ArrayList<>();
        for (int t = 0; t <= 120; t++) {
            gps.add(new double[]{t, Math.min(t * 10, 220)});
        }
        Analysis result = new Analysis(gps);
        check(result.interval(0, 100)[0] == 10, "zero to 100");
        check(result.atDistance(402.336) != null && result.length() > 5000, "pass split distances");
        check(result.peak == 220, "peak");
        gps.add(new double[]{140, 0});
        Analysis gap = new Analysis(gps);
        check(gap.length() == result.length(), "GPS outage must not invent distance");
        ArrayList<double[]> rolling = new ArrayList<>();
        rolling.add(new double[]{0, 44});
        rolling.add(new double[]{1, 105});
        check(new Analysis(rolling).interval(0, 100) == null, "no invented standing start");
        System.out.println("Measurement tests passed");
    }
}
