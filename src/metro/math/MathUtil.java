package metro.math;

/** Helper functions shared by simulation and rendering code. */
public final class MathUtil {
    private MathUtil() { }

    public static double clamp(double v, double lo, double hi) { return v < lo ? lo : (v > hi ? hi : v); }
    public static int clamp(int v, int lo, int hi) { return v < lo ? lo : (v > hi ? hi : v); }
    public static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    public static double smoothstep(double e0, double e1, double x) {
        double t = clamp((x - e0) / (e1 - e0), 0, 1);
        return t * t * (3 - 2 * t);
    }
    public static double kmh(double metresPerSecond) { return metresPerSecond * 3.6; }
    public static double ms(double kmh) { return kmh / 3.6; }

    /** Formats seconds-since-midnight as HH:MM:SS. */
    public static String clock(double seconds) {
        long s = Math.round(Math.floor(seconds)) % 86400;
        if (s < 0) s += 86400;
        return String.format("%02d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60);
    }

    /** Formats a signed difference in seconds as +m:ss / -m:ss. */
    public static String delta(double seconds) {
        long s = Math.round(Math.abs(seconds));
        return (seconds < -0.5 ? "-" : "+") + (s / 60) + ":" + String.format("%02d", s % 60);
    }
}
