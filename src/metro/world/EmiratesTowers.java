package metro.world;

import metro.render.MeshBuilder;
import metro.render.Poly;

/** Landmark: the twin triangular Emirates Towers (355 m and 309 m) with sloping tops. */
public final class EmiratesTowers extends Building {
    private final double x2, z2;

    public EmiratesTowers(double x, double z, double x2, double z2, double heading) {
        super(x, z, heading, 45, 45, 355, 0x9AA7AF, 355);
        this.x2 = x2; this.z2 = z2;
        maxDistance = 7000;
    }

    @Override
    protected void shape(MeshBuilder mb) {
        mb.flags(Poly.FAR);
        tower(mb, x, z, 355, 27);
        tower(mb, x2, z2, 309, 24);
        mb.reset();
    }

    private void tower(MeshBuilder mb, double cx, double cz, double h, double r) {
        int alu = 0xB8C0C6, glass = 0x6F8796;
        double rot = heading + Math.PI / 2;
        mb.prism(cx, cz, 0, 16, r * 1.25, r * 1.25, 3, rot, 0xC8BFAE, 0xC8BFAE, Poly.WINDOWS, true);
        java.util.List<double[]> footprint=new java.util.ArrayList<>();
        for(int i=0;i<3;i++) {
            double a=rot+2*Math.PI*i/3;
            footprint.add(new double[]{cx+r*Math.cos(a),cz+r*Math.sin(a)});
        }
        double tx=Math.cos(rot),tz=Math.sin(rot);
        mb.extrude(footprint,16,h*.80,glass,alu,Poly.GLASS|Poly.WINDOWS,tx,tz,h*.15);
        // Three ascending perimeter blades form the diagonal crown of the triangular tower.
        for(int i=0;i<3;i++) {
            double[] p=footprint.get(i),q=footprint.get((i+1)%3);
            double a=i==0 ? h : h*.82,b=(i+1)%3==0 ? h : h*.82;
            metro.math.Vec3 top=new metro.math.Vec3(p[0],a,p[1]);
            mb.tube(new metro.math.Vec3(p[0],16,p[1]),top,.66,.40,5,alu,Poly.METAL);
            mb.tube(top,new metro.math.Vec3(q[0],b,q[1]),.85,.85,5,0xE8DFCD,Poly.NIGHT_GLOW);
        }
    }
}
