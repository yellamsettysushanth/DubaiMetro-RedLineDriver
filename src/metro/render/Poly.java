package metro.render;

import metro.math.Vec3;

/** A flat polygon in world space with a colour and material flags. */
public final class Poly {
    public static final int CULL = 1;        // skip when seen from behind
    public static final int GLASS = 2;       // reflective vertical gradient
    public static final int WINDOWS = 4;     // draw floor lines (and lit windows at night)
    public static final int EMISSIVE = 8;    // not affected by lighting
    public static final int GROUND = 16;     // drawn first, before everything else
    public static final int NO_EDGE = 32;    // no seam-hiding outline
    public static final int FAR = 64;        // landmarks: much lighter fog
    public static final int TRANSLUCENT = 128;
    public static final int NIGHT_GLOW = 256; // emissive only at night (e.g. lit signs)
    public static final int LIT = 512;        // inside a lit area (stations): brighter at night

    public static final int METAL=1024, CONCRETE=2048, ASPHALT=4096, STONE_TILE=8192, TACTILE=16384, FROND=32768;
    final float[] x, y, z;
    final int n;
    final float nx, ny, nz;
    final float cxw, cyw, czw;
    final int color;
    final int flags;
    final float bias;
    final float lod;     // maximum distance at which this polygon is drawn
    final int seed;
    final float alpha;

    public Poly(double[][] pts, Vec3 normal, int color, int flags, double bias, double lod, int seed, double alpha) {
        n = pts.length;
        x = new float[n]; y = new float[n]; z = new float[n];
        double sx = 0, sy = 0, sz = 0;
        for (int i = 0; i < n; i++) {
            x[i] = (float) pts[i][0]; y[i] = (float) pts[i][1]; z[i] = (float) pts[i][2];
            sx += pts[i][0]; sy += pts[i][1]; sz += pts[i][2];
        }
        cxw = (float) (sx / n); cyw = (float) (sy / n); czw = (float) (sz / n);
        nx = (float) normal.x; ny = (float) normal.y; nz = (float) normal.z;
        this.color = color; this.flags = flags; this.bias = (float) bias; this.lod = (float) lod;
        this.seed = seed; this.alpha = (float) alpha;
    }

    public boolean has(int flag) { return (flags & flag) != 0; }
    public double centre(int axis) { return axis==0 ? cxw : axis==1 ? cyw : czw; }
    public double visibilityRange() { return Math.min(lod,has(FAR) ? 9000 : 2600); }
    public int vertexCount() { return n; }
    public double vx(int i) { return x[i]; }
    public double vy(int i) { return y[i]; }
    public double vz(int i) { return z[i]; }
}
