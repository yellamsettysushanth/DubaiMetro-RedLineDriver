package metro.world;

import metro.render.MeshBuilder;

/** Glass tower with cut corners and an optional sloping, blade-like roof. */
public final class ChamferTower extends Building {
    private final boolean slopedRoof;

    public ChamferTower(double x, double z, double heading, double w, double d, double h, int color, boolean slopedRoof, int seed) {
        super(x, z, heading, w, d, h, color, seed);
        this.slopedRoof = slopedRoof;
    }

    @Override
    protected void shape(MeshBuilder mb) {
        double cut = Math.min(width, depth) * 0.18;
        double podium = Math.min(14, height * 0.12);
        mb.extrude(MeshBuilder.chamferedRect(x, z, heading, width * 1.25, depth * 1.25, cut * 1.2), 0, podium,
                MeshBuilder.mix(color, 0xD8D2C4, 0.6), 0x9EA4A8, glassFlags(), 0, 0, 0);
        if (slopedRoof) {
            double tx = Math.sin(heading + 0.6), tz = Math.cos(heading + 0.6);
            mb.extrude(MeshBuilder.chamferedRect(x, z, heading, width, depth, cut), podium, height * 0.9,
                    color, MeshBuilder.mix(color, 0xFFFFFF, 0.3), glassFlags(), tx, tz, height * 0.14);
        } else {
            mb.extrude(MeshBuilder.chamferedRect(x, z, heading, width, depth, cut), podium, height,
                    color, MeshBuilder.darker(color, 0.8), glassFlags(), 0, 0, 0);
            Rooftop.crown(mb, this, height, width * 0.8, depth * 0.8);
        }
    }
}
