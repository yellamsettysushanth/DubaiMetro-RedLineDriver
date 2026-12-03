package metro.world;

import metro.render.MeshBuilder;
import metro.render.Poly;

/** Landmark: the 828 m Burj Khalifa, modelled as a Y-shaped tower with spiralling setbacks. */
public final class BurjKhalifa extends Building {
    private static final int GLASS = 0xA8BCCB;

    public BurjKhalifa(double x, double z, double heading) {
        super(x, z, heading, 90, 90, 828, GLASS, 828);
        maxDistance = 9000;
    }

    @Override
    protected void shape(MeshBuilder mb) {
        mb.flags(Poly.FAR);
        // Central core, tapering in steps.
        double[][] core = { { 0, 200, 22 }, { 200, 400, 19 }, { 400, 560, 16 }, { 560, 640, 12 }, { 640, 700, 9 } };
        for (double[] c : core) {
            mb.prism(x, z, c[0], c[1], c[2], c[2] * 0.96, 6, heading, GLASS, 0xC9D2DA, Poly.GLASS | Poly.WINDOWS, true);
        }
        // Three wings at 120 degrees; each wing steps back at a different height (the spiral).
        for (int wing = 0; wing < 3; wing++) {
            double a = heading + wing * 2 * Math.PI / 3;
            double[] tops = { 140 + wing * 45, 260 + wing * 45, 390 + wing * 40, 500 + wing * 30 };
            double reach = 46;
            double y0 = 0;
            for (double top : tops) {
                double len = reach, w = 17 * (reach / 46.0) + 4;
                double cxw = x + Math.sin(a) * len / 2, czw = z + Math.cos(a) * len / 2;
                mb.block(cxw, czw, a, w, len, y0, top, GLASS, 0xC9D2DA, Poly.GLASS | Poly.WINDOWS);
                mb.flags(Poly.FAR|Poly.NIGHT_GLOW);
                mb.block(cxw,czw,a,w+.28,len+.3,top-.85,top+.05,0xE1DCD0,0xB4B9BD,0);
                mb.flags(Poly.FAR);
                y0 = top;
                reach -= 9;
            }
        }
        // Spire.
        mb.flags(Poly.FAR|Poly.METAL);
        mb.prism(x, z, 700, 760, 6, 3.2, 6, heading, 0xC4CCD2, 0xC4CCD2, 0, false);
        mb.prism(x, z, 760, 828, 3.2, 0.4, 6, heading, 0xD2D8DC, 0xD2D8DC, 0, false);
        mb.reset();
    }
}
