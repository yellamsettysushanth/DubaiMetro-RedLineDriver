package metro.sim;

/** A station on the line. Positions are distances (metres) along the track. */
public final class Station {
    /** Platform length in metres. A 5-car Dubai Metro train is about 86 m long. */
    public static final double PLATFORM_LENGTH = 100.0;
    /** Distance the platform extends past the stop marker. */
    public static final double PLATFORM_OVERHANG = 4.0;

    private final String name;
    private final double stopPosition;
    private final double popularity;
    private final boolean interchange;

    public Station(String name, double stopPosition, double popularity, boolean interchange) {
        this.name = name;
        this.stopPosition = stopPosition;
        this.popularity = popularity;
        this.interchange = interchange;
    }

    public String name() { return name; }
    /** Where the front of the train should stop (the stop marker). */
    public double stopPosition() { return stopPosition; }
    public double platformStart() { return stopPosition + PLATFORM_OVERHANG - PLATFORM_LENGTH; }
    public double platformEnd() { return stopPosition + PLATFORM_OVERHANG; }
    /** 0..1, how busy the station is. Drives passenger numbers. */
    public double popularity() { return popularity; }
    public boolean interchange() { return interchange; }

    @Override public String toString() { return name; }
}
