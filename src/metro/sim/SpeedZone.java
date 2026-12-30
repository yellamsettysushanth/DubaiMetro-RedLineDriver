package metro.sim;

/** A stretch of track with a lower speed limit than the line speed. */
public final class SpeedZone {
    private final double from, to, limitKmh;
    private final String reason;

    public SpeedZone(double from, double to, double limitKmh, String reason) {
        this.from = from; this.to = to; this.limitKmh = limitKmh; this.reason = reason;
    }

    public double from() { return from; }
    public double to() { return to; }
    public double limitKmh() { return limitKmh; }
    public String reason() { return reason; }
    public boolean contains(double s) { return s >= from && s <= to; }
}
