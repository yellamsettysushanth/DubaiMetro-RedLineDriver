package metro.sim;

/** Difficulty settings. Each level changes how forgiving the stop window is and how much help the HUD gives. */
public enum Difficulty {
    TRAINEE("Trainee", 4.0, true, "Wide stop window, braking advice and stop ruler"),
    DRIVER("Driver", 2.5, true, "Standard stop window with stop ruler"),
    EXPERT("Expert", 1.2, false, "Tight stop window, no braking advice");

    private final String label;
    private final double stopTolerance;
    private final boolean brakeAdvice;
    private final String description;

    Difficulty(String label, double stopTolerance, boolean brakeAdvice, String description) {
        this.label = label;
        this.stopTolerance = stopTolerance;
        this.brakeAdvice = brakeAdvice;
        this.description = description;
    }

    public String label() { return label; }
    /** How far (metres) the train front may be from the stop marker for the doors to release. */
    public double stopTolerance() { return stopTolerance; }
    public boolean brakeAdvice() { return brakeAdvice; }
    public String description() { return description; }
}
