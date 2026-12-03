package metro.sim;

/**
 * Combined power/brake handle, like a real metro cab:
 * EB (emergency), B7..B1 (service brake), N (neutral), P1..P4 (power).
 * Internally a notch number from -8 (EB) to +4 (P4).
 */
public final class MasterController {
    public static final int EMERGENCY = -8;
    public static final int FULL_SERVICE = -7;
    public static final int MAX_POWER = 4;

    private int notch = FULL_SERVICE;

    public int notch() { return notch; }
    public void set(int n) { notch = Math.max(EMERGENCY, Math.min(MAX_POWER, n)); }
    public void up() { set(notch + 1); }
    public void down() { set(notch - 1); }
    public void emergency() { notch = EMERGENCY; }

    public boolean isPower() { return notch > 0; }
    public boolean isBrake() { return notch < 0; }
    public boolean isEmergency() { return notch == EMERGENCY; }

    /** 0..1 share of maximum tractive effort. */
    public double powerFraction() { return notch > 0 ? notch / (double) MAX_POWER : 0; }
    /** 0..1 share of full service braking; emergency is reported separately. */
    public double brakeFraction() { return notch < 0 ? Math.min(7, -notch) / 7.0 : 0; }

    public static String label(int n) {
        if (n == EMERGENCY) return "EB";
        if (n < 0) return "B" + (-n);
        if (n == 0) return "N";
        return "P" + n;
    }

    public String label() { return label(notch); }
}
