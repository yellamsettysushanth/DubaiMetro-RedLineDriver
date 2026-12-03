package metro.world;

import metro.render.MeshBuilder;
import metro.render.Poly;

/** A stone podium with a slimmer glass tower rising from it. */
public final class PodiumTower extends Building {
    private final int stone;

    public PodiumTower(double x, double z, double heading, double w, double d, double h, int glass, int stone, int seed) {
        super(x, z, heading, w, d, h, glass, seed);
        this.stone = stone;
    }

    @Override
    protected void shape(MeshBuilder mb) {
        double podium = Math.min(24, height * 0.2);
        mb.block(x, z, heading, width, depth, 0, podium, stone, MeshBuilder.darker(stone, 0.85), Poly.WINDOWS);
        double tw = width * 0.62, td = depth * 0.62;
        mb.block(x, z, heading, tw, td, podium, height, color, MeshBuilder.darker(color, 0.8), glassFlags());
        // A band of contrasting cladding near the top.
        mb.block(x, z, heading, tw + 0.6, td + 0.6, height - 6, height + 2, stone, stone, 0);
        roofBox(mb, height + 2, tw, td);
        nightAccents(mb, height, tw, td);
    }
}
