package metro.world;

import metro.math.Vec3;
import metro.render.MeshBuilder;
import metro.render.Poly;

/** Landmark: Mall of the Emirates with the long sloping indoor ski hall. */
public final class SkiMall extends Building {
    public SkiMall(double x, double z, double heading) {
        super(x, z, heading, 260, 140, 85, 0xD9C9AC, 2005);
        maxDistance = 6000;
    }

    @Override
    protected void shape(MeshBuilder mb) {
        mb.flags(Poly.FAR);
        mb.block(x, z, heading, width, depth, 0, 24, color, 0xC4B597, Poly.WINDOWS);
        mb.block(x, z, heading, width * 0.5, depth * 0.6, 24, 30, 0xCFC0A2, 0x9FB4BF, 0);
        // Ski hall: a long box whose roof rises from 30 m to 85 m.
        double len = 380, w = 70;
        double[] a = local(-len / 2, depth / 2 + 10), b = local(len / 2, depth / 2 + 10);
        double[] c = local(len / 2, depth / 2 + 10 + w), d = local(-len / 2, depth / 2 + 10 + w);
        Vec3[] bot = { new Vec3(a[0], 0, a[1]), new Vec3(b[0], 0, b[1]), new Vec3(c[0], 0, c[1]), new Vec3(d[0], 0, d[1]) };
        Vec3[] top = { new Vec3(a[0], 32, a[1]), new Vec3(b[0], 85, b[1]), new Vec3(c[0], 85, c[1]), new Vec3(d[0], 32, d[1]) };
        mb.box(bot, top, 0xC7CED4, 0xDDE3E8, 0xC7CED4, Poly.GLASS, false);
        mb.reset();
    }
}
