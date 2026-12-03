package metro.sim;

/** A deduction recorded during a run, e.g. overspeed or passing a red signal. */
public final class Penalty {
    private final String reason;
    private final int points;
    private final double clock;

    public Penalty(String reason, int points, double clock) {
        this.reason = reason; this.points = points; this.clock = clock;
    }

    public String reason() { return reason; }
    public int points() { return points; }
    public double clock() { return clock; }
}
