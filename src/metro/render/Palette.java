package metro.render;

import metro.math.Vec3;
import metro.sim.TimeOfDay;

import java.awt.Color;

/** Lighting and colour settings for a time of day. */
public final class Palette {
    public final TimeOfDay time;
    public final Color skyTop, skyMid, skyHorizon, haze, ground, groundFar;
    public final Vec3 sunDir;
    public final Color sun;
    public final double ambient, diffuse, skyLight;
    public final double fogDensity;
    public final boolean night;
    public final Color reflectTop, reflectLow, windowLit, lamp;
    public final float[] tint; // multiplier for the skyline photo

    private Palette(TimeOfDay time, int skyTop, int skyMid, int skyHorizon, int haze, int ground, int groundFar,
                    Vec3 sunDir, int sun, double ambient, double diffuse, double skyLight, double fog, boolean night,
                    int reflectTop, int reflectLow, int windowLit, int lamp, float[] tint) {
        this.time = time;
        this.skyTop = new Color(skyTop); this.skyMid = new Color(skyMid); this.skyHorizon = new Color(skyHorizon);
        this.haze = new Color(haze); this.ground = new Color(ground); this.groundFar = new Color(groundFar);
        this.sunDir = sunDir.normalize(); this.sun = new Color(sun);
        this.ambient = ambient; this.diffuse = diffuse; this.skyLight = skyLight; this.fogDensity = fog; this.night = night;
        this.reflectTop = new Color(reflectTop); this.reflectLow = new Color(reflectLow);
        this.windowLit = new Color(windowLit, true); this.lamp = new Color(lamp);
        this.tint = tint;
    }

    private double blueHour;
    public void setElapsed(double seconds) {
        blueHour=time==TimeOfDay.SUNSET ? metro.math.MathUtil.smoothstep(180,2100,seconds) : 0;
    }
    public double twilight() { return blueHour; }

    public static Palette of(TimeOfDay t) {
        switch (t) {
            case SUNSET:
                return new Palette(t, 0x263F70, 0x8795B2, 0xF5BD8C, 0xD1AE97, 0x9C8070, 0xC79A8A,
                        new Vec3(-0.7, 0.14, 0.7), 0xFFA860, 0.30, 1.05, 0.16, 1 / 2600.0, false,
                        0xEBC4A7, 0x627080, 0xC0FFD79A, 0xFFD9A0, new float[] { 1.02f, 0.80f, 0.70f });
            case NIGHT:
                return new Palette(t, 0x050914, 0x0D1A30, 0x26324E, 0x1E2638, 0x22252C, 0x2A2F3C,
                        new Vec3(0.3, 0.8, 0.4), 0x8090B0, 0.24, 0.16, 0.10, 1 / 1500.0, true,
                        0x2B3A58, 0x101622, 0xE6FFC97A, 0xFFAE52, new float[] { 0.22f, 0.24f, 0.34f });
            default:
                return new Palette(t, 0x286595, 0x76ACC7, 0xE0D6BE, 0xCBD2CF, 0xD8C4A2, 0xD9D3C6,
                        new Vec3(0.45, 0.78, 0.35), 0xFFF6E2, 0.42, 0.56, 0.14, 1 / 2300.0, false,
                        0xABC9DC, 0x617F8F, 0x00000000, 0xFFF1C8, new float[] { 1f, 1f, 1f });
        }
    }
}
