package metro.world;

import metro.render.MeshBuilder;

/** Simple rectangular glass tower. */
public final class GlassTower extends Building {
    public GlassTower(double x, double z, double heading, double w, double d, double h, int color, int seed) {
        super(x, z, heading, w, d, h, color, seed);
    }

    @Override
    protected void shape(MeshBuilder mb) {
        mb.block(x, z, heading, width, depth, 0, height, color, MeshBuilder.darker(color, 0.8), glassFlags());
        roofBox(mb, height, width, depth);
        nightAccents(mb, height, width, depth);
        int pick = Math.floorMod(seed, 5);
        if (height > 120 && pick == 0) Rooftop.antenna(mb, x, z, height, height * 0.12);
        else if (height > 90 && pick == 1) Rooftop.crown(mb, this, height, width * 0.9, depth * 0.9);
        else if (height > 140 && pick == 2) Rooftop.helipad(mb, x, z, height + 4, Math.min(width, depth) * 0.3);
    }
}
