package metro.world;

import metro.render.MeshBuilder;

/** Shared roof-top details: antennas, crown frames and helipads. */
final class Rooftop {
    private Rooftop() { }

    static void antenna(MeshBuilder mb, double x, double z, double y, double h) {
        mb.lod(1400).prism(x, z, y, y + h, 0.9, 0.25, 4, 0, 0xB9BEC2, 0xB9BEC2, 0, false);
        mb.lod(1e9);
    }

    /** A lit crown frame: four thin beams on top of the roof. */
    static void crown(MeshBuilder mb, Building b, double y, double w, double d) {
        double h = Math.max(6, Math.min(18, b.height() * 0.06));
        mb.lod(1200);
        double[][] beams = { { 0, -d / 2, w, 1.2 }, { 0, d / 2, w, 1.2 }, { -w / 2, 0, 1.2, d }, { w / 2, 0, 1.2, d } };
        for (double[] q : beams) {
            double[] p = b.local(q[0], q[1]);
            mb.block(p[0], p[1], b.heading, q[2], q[3], y, y + h, 0xC9CDD1, 0xD6DADD, 0);
        }
        mb.lod(1e9);
    }

    static void helipad(MeshBuilder mb, double x, double z, double y, double r) {
        mb.lod(900).prism(x, z, y, y + 1.2, r, r, 8, 0, 0x6E7276, 0x7D8286, 0, true);
        for(int side:new int[]{-1,1}) mb.block(x+side*r*.24,z,0,r*.09,r*.75,y+1.22,y+1.25,0xD9D5B2,0xDEDCC5,0);
        mb.block(x,z,0,r*.45,r*.095,y+1.22,y+1.25,0xD9D5B2,0xDEDCC5,0);
        mb.lod(1e9);
    }
}
