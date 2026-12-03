package metro.world;

import metro.math.Vec3;
import metro.render.MeshBuilder;
import metro.render.Poly;
import metro.render.Renderer3D;
import metro.sim.TrackGeometry;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/** Cars on Sheikh Zayed Road beside the viaduct. They live in a window around the camera. */
public final class Traffic {
    /** Lane centres (metres left of the viaduct centre line). Negative = left side. */
    static final double[] LANES_OUT = { -13.0, -16.5, -20.0, -23.5, -27.0, -30.5 };
    static final double[] LANES_IN = { -40.0, -43.5, -47.0, -50.5, -54.0, -57.5 };
    private static final int[] PAINT = { 0xF2F2F0, 0xF2F2F0, 0xE9E9E6, 0x1E1F22, 0x9EA4AA, 0xC9CED2, 0x7A1E24,
            0x23324A, 0xF5C93A /* taxi roof */, 0x3A3D42, 0xE8E2D4 };
    private static final double WINDOW = 900;

    private static final class Car {
        double s, lane, speed;
        int dir, paint, kind; // kind 0 sedan, 1 SUV, 2 bus, 3 grand tourer
    }

    private final List<Car> cars = new ArrayList<>();
    private final Random rnd = new Random(77);
    private final TrackGeometry track;
    private boolean positioned;

    public Traffic(TrackGeometry track, int count) {
        this.track = track;
        for (int i = 0; i < count; i++) cars.add(spawn(new Car(), rnd.nextDouble() * 2 * WINDOW - WINDOW));
    }

    private Car spawn(Car c, double s) {
        c.dir = rnd.nextBoolean() ? 1 : -1;
        double[] lanes = c.dir > 0 ? LANES_OUT : LANES_IN;
        c.lane = lanes[rnd.nextInt(lanes.length)];
        c.kind = rnd.nextInt(14) == 0 ? 2 : (rnd.nextInt(3) == 0 ? 1 : 0);
        c.paint = c.kind == 2 ? 0xE8E4DA : PAINT[rnd.nextInt(PAINT.length)];
        double laneSpeed = 1 - Math.abs(Math.abs(c.lane) - (c.dir > 0 ? 13 : 40)) / 40.0;
        c.speed = (c.kind == 2 ? 15 : 20 + rnd.nextDouble() * 11) * (0.85 + 0.25 * laneSpeed);
        if(c.kind==0 && c.paint==0x23324A) c.kind=3;
        c.s = s;
        return c;
    }

    public void update(double dt, double focusS) {
        for (Car c : cars) {
            if(!positioned) c.s+=focusS;
            c.s += c.dir * c.speed * dt;
            double rel = c.s - focusS;
            if (rel > WINDOW) spawn(c, focusS - WINDOW + rnd.nextDouble() * 60);
            else if (rel < -WINDOW) spawn(c, focusS + WINDOW - rnd.nextDouble() * 60);
        }
        positioned=true;
    }

    public void draw(Renderer3D r, boolean night) {
        List<Poly> polys = new ArrayList<>();
        MeshBuilder mb = new MeshBuilder(polys);
        Color head = new Color(255, 245, 215), tail = new Color(255, 40, 40);
        for (Car c : cars) {
            Vec3 p = track.groundPoint(c.s, c.lane, 0);
            if (!r.visible(p.x, 1, p.z, 8, 700)) continue;
            double h = track.heading(c.s) + (c.dir < 0 ? Math.PI : 0);
            double len = c.kind == 2 ? 12 : (c.kind == 1 ? 4.9 : 4.6);
            double w = c.kind == 2 ? 2.5 : 1.85;
            double bodyTop = c.kind == 2 ? 1.38 : (c.kind == 1 ? 1.15 : 0.95);
            boolean close=r.distanceTo(p.x,1,p.z)<180;
            if(c.kind==3) { len=5.1; w=1.98; bodyTop=.81; }
            mb.flags(Poly.METAL);
            mb.extrude(MeshBuilder.chamferedRect(p.x,p.z,h,w,len,w*.14),.28,bodyTop,c.paint,c.paint,0,0,0,0);
            mb.reset();
            double upper=c.kind==2 ? 2.82 : c.kind==1 ? 1.84 : c.kind==3 ? 1.24 : 1.48;
            double lower=c.kind==2 ? 1.35 : bodyTop;
            double topLength=c.kind==2 ? len*.91 : c.kind==1 ? len*.55 : len*.33;
            Vec3[] bottom=new Vec3[4],roof=new Vec3[4];
            for(int j=0;j<4;j++) {
                int sx=j==0 || j==3 ? -1 : 1, sz=j<2 ? -1 : 1;
                double baseOffset=c.kind==2 ? len*.48 : len*.34;
                bottom[j]=point(p,h,sx*w*.485,lower,sz*baseOffset-.12);
                roof[j]=point(p,h,sx*w*.421,upper,sz*topLength*.5-.24);
            }
            mb.box(bottom,roof,0x263B49,c.paint,c.paint,Poly.GLASS,true);
            if(close) {
                mb.contact(new Vec3(p.x,.105,p.z),h,w*.60,len*.52,.44);
                for(int side:new int[]{-1,1}) {
                    for(int end:new int[]{-1,1}) {
                        double axle=end*len*.31,radius=c.kind==2 ? .46 : .33;
                        Vec3 a=point(p,h,side*w*.42,radius+.04,axle),b=point(p,h,side*w*.505,radius+.04,axle);
                        mb.tube(a,b,radius,radius,10,0x25282A,0);
                        mb.tube(b,point(p,h,side*w*.51,radius+.04,axle),radius*.56,radius*.56,8,0x859197,Poly.METAL);
                    }
                    int panes=c.kind==2 ? 7 : 2;
                    for(int j=1;j<panes;j++) {
                        double z=(j/(double)panes-.5)*topLength;
                        mb.tube(point(p,h,side*w*.486,lower,z),point(p,h,side*w*.422,upper,z-.03),
                                .044,.038,4,0x303A40,0);
                    }
                }
            }
            if (r.distanceTo(p.x, 1, p.z) < 500) {
                double fx = Math.sin(h) * len / 2, fz = Math.cos(h) * len / 2;
                double rx = Math.cos(h) * 0.65, rz = -Math.sin(h) * 0.65;
                double k = night ? 1 : 0.35;
                r.glow(p.x + fx + rx, 0.7, p.z + fz + rz, 0.35 * k + 0.08, head, night ? 0.9 : 0.5);
                r.glow(p.x + fx - rx, 0.7, p.z + fz - rz, 0.35 * k + 0.08, head, night ? 0.9 : 0.5);
                r.glow(p.x - fx + rx, 0.75, p.z - fz + rz, 0.25 * k + 0.06, tail, night ? 0.85 : 0.45);
                r.glow(p.x - fx - rx, 0.75, p.z - fz - rz, 0.25 * k + 0.06, tail, night ? 0.85 : 0.45);
            }
        }
        r.submitAll(polys);
    }
    private static Vec3 point(Vec3 centre,double heading,double side,double up,double forward) {
        return new Vec3(centre.x+side*Math.cos(heading)+forward*Math.sin(heading),up,
                centre.z-side*Math.sin(heading)+forward*Math.cos(heading));
    }

}
