package metro.world;

import metro.render.MeshBuilder;
import metro.render.Poly;

/** A tower whose floor plates rotate as it rises, like the twisting towers of Dubai Marina. */
public final class TwistedTower extends Building {
    public TwistedTower(double x, double z, double heading, double w, double h, int color, int seed) {
        super(x, z, heading, w, w, h, color, seed);
    }

    @Override
    protected void shape(MeshBuilder mb) {
        int slabs = 14;
        double total = Math.PI / 2;
        double r = width / 2;
        for (int i = 0; i < slabs; i++) {
            double y0 = height * i / slabs, y1 = height * (i + 1) / slabs;
            double a0 = heading + total * i / slabs, a1 = heading + total * (i + 1) / slabs;
            // Each slab is a square whose top is rotated a little more than its bottom.
            mb.prismTwisted(x, z, y0, y1, r, a0, a1, 4, color, MeshBuilder.darker(color, 0.85), Poly.GLASS | Poly.WINDOWS);
        }
        Rooftop.antenna(mb, x, z, height, height * 0.1);
    }
}
