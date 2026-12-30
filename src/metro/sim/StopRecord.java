package metro.sim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** The result of one station stop: where and when the train stopped, and the points earned. */
public final class StopRecord {
    public static final int MAX_POINTS = 300;

    private final String station;
    private final double scheduled;
    private final double actual;
    private final double stopError;
    private final int accuracy, punctuality, comfort;
    private final List<Penalty> penalties;

    public StopRecord(String station, double scheduled, double actual, double stopError,
                      int accuracy, int punctuality, int comfort, List<Penalty> penalties) {
        this.station = station;
        this.scheduled = scheduled;
        this.actual = actual;
        this.stopError = stopError;
        this.accuracy = accuracy;
        this.punctuality = punctuality;
        this.comfort = comfort;
        this.penalties = Collections.unmodifiableList(new ArrayList<>(penalties));
    }

    public String station() { return station; }
    public double scheduled() { return scheduled; }
    public double actual() { return actual; }
    /** Signed metres: positive means the train stopped past the marker. */
    public double stopError() { return stopError; }
    public double delay() { return actual - scheduled; }
    public int accuracy() { return accuracy; }
    public int punctuality() { return punctuality; }
    public int comfort() { return comfort; }
    public List<Penalty> penalties() { return penalties; }

    public int penaltyPoints() {
        int sum = 0;
        for (Penalty p : penalties) sum += p.points();
        return sum;
    }

    public int total() { return accuracy + punctuality + comfort - penaltyPoints(); }

    /** Points for stopping accuracy: full marks within 0.5 m. */
    public static int accuracyPoints(double error) {
        double e = Math.abs(error);
        if (e <= 0.5) return 100;
        return (int) Math.max(0, Math.round(100 - (e - 0.5) * 32));
    }

    /** Points for punctuality: full marks from 25 s early to 10 s late. */
    public static int punctualityPoints(double delaySeconds) {
        double d = delaySeconds >= 0 ? delaySeconds - 10 : -delaySeconds - 25;
        if (d <= 0) return 100;
        return (int) Math.max(0, Math.round(100 - d * 1.5));
    }

    public static int comfortPoints(double harshness) {
        return (int) Math.max(0, Math.round(100 - harshness));
    }
}
