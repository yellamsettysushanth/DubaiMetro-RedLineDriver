package metro.world;

import metro.render.MeshBuilder;
import metro.render.Poly;

/** Landmark: the 1979 Dubai World Trade Centre tower with its honeycomb facade. */
public final class TradeCentreTower extends Building {
    public TradeCentreTower(double x, double z, double heading) {
        super(x, z, heading, 38, 38, 149, 0xE7E0D0, 1979);
        maxDistance = 6000;
    }

    @Override
    protected void shape(MeshBuilder mb) {
        mb.flags(Poly.FAR);
        mb.block(x, z, heading, 60, 50, 0, 18, 0xD6CCB8, 0xBDB4A2, Poly.WINDOWS);
        mb.block(x, z, heading, width, depth, 18, height, color, 0xCFC6B4, Poly.WINDOWS);
        mb.block(x, z, heading, width - 6, depth - 6, height, height + 8, 0xC9C0AE, 0xB3AA98, 0);
        mb.prism(x, z, height + 8, height + 28, 1.0, 0.3, 4, heading, 0xD0D0D0, 0xD0D0D0, 0, false);
        mb.reset();
    }
}
