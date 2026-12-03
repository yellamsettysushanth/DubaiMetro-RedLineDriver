package metro.sim;

/** Final grade for a run, from the share of the maximum score that was achieved. */
public enum Grade {
    S(0.92, "Outstanding - textbook driving"),
    A(0.80, "Excellent - passengers barely noticed you"),
    B(0.65, "Good - a solid service"),
    C(0.50, "Fair - work on smooth, accurate stops"),
    D(0.00, "Needs practice - keep at it");

    private final double threshold;
    private final String comment;

    Grade(double threshold, String comment) { this.threshold = threshold; this.comment = comment; }

    public String comment() { return comment; }

    public static Grade of(double fraction) {
        for (Grade g : values()) if (fraction >= g.threshold) return g;
        return D;
    }
}
