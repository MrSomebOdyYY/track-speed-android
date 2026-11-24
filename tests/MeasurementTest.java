package local.track.speed;

import java.util.ArrayList;

public class MeasurementTest {
    static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError(what);
    }

    static void checkRepeatedStarts() {
        Analysis.Interval live = new Analysis.Interval(0, 100);
        ArrayList<double[]> rows = new ArrayList<>();
        double meters = 0;
        rows.add(new double[]{0, 0});
        int[] attempts = {8, 10, 6};
        int[] expected = {8, 8, 6};
        for (int run = 0; run < attempts.length; run++) {
            for (int second = 0; second <= attempts[run]; second++) {
                double[] prev = rows.get(rows.size() - 1);
                double[] row = {prev[0] + 1, 100.0 * second / attempts[run]};
                rows.add(row);
                live.add(prev, row, meters);
                meters += Analysis.segmentDistance(prev[1], row[1], 1, 1);
                if (second < attempts[run]) {
                    check(run == 0 ? live.best == null : live.best[0] == expected[run-1],
                          "incomplete attempts must leave the best unchanged");
                }
            }
            check(live.best[0] == expected[run], "fastest completed standing start");
            check(new Analysis(rows).interval(0, 100)[0] == live.best[0], "history matches dashboard");
        }
        double[] stopped = {40, 0}, launch = {41, 30}, stale = {46, 105};
        Analysis.Interval interrupted = new Analysis.Interval(0, 100);
        interrupted.add(stopped, launch, 0);
        interrupted.add(launch, stale, 0);
        check(interrupted.best == null, "lost GPS invalidates the current attempt");
        check(new Analysis.Interval(0, 100).best == null, "new session starts empty");
    }

    public static void main(String[] args) {
        checkRepeatedStarts();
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
