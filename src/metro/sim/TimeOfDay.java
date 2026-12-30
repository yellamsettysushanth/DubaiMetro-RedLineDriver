package metro.sim;

/** Time of day for a run. Sets the starting clock; the renderer picks colours from it. */
public enum TimeOfDay {
    DAY("Day", 11 * 3600 + 20 * 60),
    SUNSET("Sunset", 17 * 3600 + 48 * 60),
    NIGHT("Night", 21 * 3600 + 15 * 60);

    private final String label;
    private final int startClock;

    TimeOfDay(String label, int startClock) { this.label = label; this.startClock = startClock; }

    public String label() { return label; }
    public int startClock() { return startClock; }
}
