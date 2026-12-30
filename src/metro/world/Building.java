package metro.world;

import metro.render.MeshBuilder;
import metro.render.Poly;

/**
 * A building beside the line. Subclasses decide the shape (template method):
 * the base class handles placement, bounds and the shared roof details.
 */
public abstract class Building extends StaticMesh {
    protected final double x, z, heading, width, depth, height;
    protected final int color;
    protected final int seed;

    protected Building(double x, double z, double heading, double width, double depth, double height, int color, int seed) {
        this.x = x; this.z = z; this.heading = heading;
        this.width = width; this.depth = depth; this.height = height;
        this.color = color; this.seed = seed;
    }

    /** Each style shapes its own mesh. */
    protected abstract void shape(MeshBuilder mb);

    public final Building build() {
        MeshBuilder mb = builder().seed(seed);
        shape(mb);
        finish();
        return this;
    }

    /** Small plant room on the roof, common to most towers. */
    protected void roofBox(MeshBuilder mb, double y, double w, double d) {
        mb.flags(0).lod(900).block(x, z, heading, w * 0.45, d * 0.45, y, y + Math.min(6, 2 + height * 0.02), 0xB9BCC0, 0x9EA2A6, 0);
        double top=y+Math.min(6,2+height*.02);
        mb.flags(Poly.METAL).lod(500);
        for(int i=-1;i<=1;i++) {
            double[] centre=local(i*w*.125,0);
            double radius=Math.min(w,d)*.047;
            mb.prism(centre[0],centre[1],top,top+.3,radius,radius,10,heading,0x7B8384,0x4E5B61,0,true);
        }
        mb.reset().seed(seed);
    }

    /**
     * Night-time feature lighting seen on Dubai towers: a glowing crown band at the top and,
     * on some towers, blue LED strips running up the corners. By day they read as cladding.
     */
    protected void nightAccents(MeshBuilder mb, double top, double w, double d) {
        if (height < 110) return;
        int pick = Math.floorMod(seed * 31 + 7, 6);
        if (pick <= 1) {
            int crown = pick == 0 ? 0xFFD27A : 0xFFFFFF;
            mb.reset().flags(Poly.NIGHT_GLOW).lod(4000);
            mb.block(x, z, heading, w + 0.5, d + 0.5, top - 4, top - 1.5, crown, crown, 0);
            mb.reset();
        }
        if (pick == 2 || pick == 3) {
            int led = pick == 2 ? 0x3FA9FF : 0x50E3FF;
            mb.reset().flags(Poly.NIGHT_GLOW).lod(3000);
            for (int cx = -1; cx <= 1; cx += 2) {
                for (int cz = -1; cz <= 1; cz += 2) {
                    double[] p = local(cx * w / 2, cz * d / 2);
                    mb.block(p[0], p[1], heading, 0.7, 0.7, 4, top - 2, led, led, 0);
                }
            }
            mb.reset();
        }
    }

    /** The point at local (lx, lz) of this building's footprint, rotated into the world. */
    protected double[] local(double lx, double lz) {
        double cs = Math.cos(heading), sn = Math.sin(heading);
        return new double[] { x + lx * cs + lz * sn, z - lx * sn + lz * cs };
    }

    public double x() { return x; }
    public double z() { return z; }
    public double height() { return height; }

    static int glassFlags() { return Poly.GLASS | Poly.WINDOWS; }
}
