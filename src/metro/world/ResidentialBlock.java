package metro.world;

import metro.render.MeshBuilder;
import metro.render.Poly;

/** Sand-coloured mid-rise block with punched windows. */
public final class ResidentialBlock extends Building {
    public ResidentialBlock(double x, double z, double heading, double w, double d, double h, int color, int seed) {
        super(x, z, heading, w, d, h, color, seed);
    }

    @Override
    protected void shape(MeshBuilder mb) {
        mb.block(x, z, heading, width, depth, 0, height, color, MeshBuilder.darker(color, 0.88), Poly.WINDOWS);
        mb.block(x, z, heading, width + 1.2, depth + 1.2, height, height + 1.5, MeshBuilder.darker(color, 0.92), MeshBuilder.darker(color, 0.8), 0);
        roofBox(mb, height + 1.5, width, depth);
    }
}
