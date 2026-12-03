package metro.world;

import metro.render.MeshBuilder;

/** Tower that steps in at two heights. */
public final class SteppedTower extends Building {
    public SteppedTower(double x, double z, double heading, double w, double d, double h, int color, int seed) {
        super(x, z, heading, w, d, h, color, seed);
    }

    @Override
    protected void shape(MeshBuilder mb) {
        double h1 = height * 0.55, h2 = height * 0.82;
        mb.block(x, z, heading, width, depth, 0, h1, color, MeshBuilder.darker(color, 0.8), glassFlags());
        mb.block(x, z, heading, width * 0.78, depth * 0.78, h1, h2, color, MeshBuilder.darker(color, 0.8), glassFlags());
        mb.block(x, z, heading, width * 0.55, depth * 0.55, h2, height, MeshBuilder.mix(color, 0xFFFFFF, 0.15), MeshBuilder.darker(color, 0.8), glassFlags());
        roofBox(mb, height, width * 0.55, depth * 0.55);
        nightAccents(mb, height, width * 0.55, depth * 0.55);
        if (Math.floorMod(seed, 3) == 0) Rooftop.antenna(mb, x, z, height, height * 0.15);
    }
}
