package metro.sim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Collects stop records and penalties over a run and works out the total and grade. */
public final class ScoreCard {
    private final List<StopRecord> records = new ArrayList<>();
    private final List<Penalty> pending = new ArrayList<>();
    private final List<Penalty> all = new ArrayList<>();
    private double harshness;

    public void penalize(String reason, int points, double clock) {
        Penalty p = new Penalty(reason, points, clock);
        pending.add(p);
        all.add(p);
    }

    /** Adds ride-comfort harshness for the current section (0 = perfectly smooth). */
    public void addHarshness(double amount) { harshness += amount; }
    public double harshness() { return harshness; }

    /** Closes the current section with a stop and starts a fresh one. */
    public StopRecord recordStop(String station, double scheduled, double actual, double stopError) {
        StopRecord r = new StopRecord(station, scheduled, actual, stopError,
                StopRecord.accuracyPoints(stopError),
                StopRecord.punctualityPoints(actual - scheduled),
                StopRecord.comfortPoints(harshness), pending);
        records.add(r);
        pending.clear();
        harshness = 0;
        return r;
    }

    public List<StopRecord> records() { return Collections.unmodifiableList(records); }
    public List<Penalty> allPenalties() { return Collections.unmodifiableList(all); }

    public int total() {
        int sum = 0;
        for (StopRecord r : records) sum += r.total();
        for (Penalty p : pending) sum -= p.points(); // penalties after the last stop still count
        return sum;
    }

    public int maximum() { return Math.max(1, records.size()) * StopRecord.MAX_POINTS; }

    public double fraction() { return Math.max(0, total()) / (double) maximum(); }

    public Grade grade() { return Grade.of(fraction()); }
}
