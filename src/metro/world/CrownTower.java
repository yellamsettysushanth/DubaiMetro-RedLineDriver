package metro.world;

import metro.render.MeshBuilder;

/** Tower with a pointed pyramid crown and a spire, typical of the Sheikh Zayed Road skyline. */
public final class CrownTower extends Building {
    private final int sides;

    public CrownTower(double x, double z, double heading, double w, double d, double h, int color, int sides, int seed) {
        super(x, z, heading, w, d, h, color, seed);
        this.sides = sides;
    }

    @Override
    protected void shape(MeshBuilder mb) {
        double r = Math.min(width, depth) * 0.6;
        double body = height * 0.84;
        double rot = heading + Math.PI / sides;
        mb.prism(x, z, 0, body, r, r * 0.92, sides, rot, color, color, glassFlags(), false);
        mb.prism(x, z, body, height, r * 0.92, 0.6, sides, rot, MeshBuilder.mix(color, 0xE9E2D2, 0.45), color, 0, false);
        mb.prism(x, z, height - 2, height + height * 0.08, 0.5, 0.1, 4, rot, 0xD8D8D8, 0xD8D8D8, 0, false);
    }
}
