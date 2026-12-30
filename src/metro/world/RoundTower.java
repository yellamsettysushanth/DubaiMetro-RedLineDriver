package metro.world;

import metro.render.MeshBuilder;

/** Cylindrical (octagonal) glass tower. */
public final class RoundTower extends Building {
    public RoundTower(double x, double z, double heading, double w, double h, int color, int seed) {
        super(x, z, heading, w, w, h, color, seed);
    }

    @Override
    protected void shape(MeshBuilder mb) {
        double r = width / 2;
        mb.prism(x, z, 0, height, r, r, 10, heading, color, MeshBuilder.darker(color, 0.8), glassFlags(), true);
        mb.prism(x, z, height, height + 5, r * 0.9, r * 0.6, 10, heading, 0xC9CDD2, 0xB0B4B8, 0, true);
    }
}
