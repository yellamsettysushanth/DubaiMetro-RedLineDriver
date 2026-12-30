package metro.world;

import metro.math.Vec3;
import metro.render.MeshBuilder;
import metro.render.Poly;
import metro.render.Renderer3D;
import metro.sim.TrackGeometry;
import metro.sim.Vehicle;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;

/**
 * 3D model of a 5-car driverless metro train: a rounded body cross-section extruded along
 * each car, a raked nose with a wrap-around windscreen at both ends, continuous dark window
 * band, sliding doors, bogies, under-floor equipment, roof air-conditioning units and gangways.
 */
public final class TrainModel {
    // Dubai Metro livery: brushed alloy body, cobalt roof, cyan waist stripe and smoked glass.
    private static final int BODY = 0xCED7DB, SKIRT = 0x335575, ROOF = 0x213E60, CAP = 0x3A4652, SHOULDER = 0xDCE2E6;
    private static final int GLASS = 0x17364C, STRIPE = 0x159AC5, ACCENT = 0x88D3E3, DOOR = 0xABC0CA, SEAM = 0x0E2A4A;
    private static final int BOGIE = 0x24282C, UNDER = 0x363B41, GANGWAY = 0x1C2024, AC = 0xC3C9CD;

    /** Right half of the body cross-section (lateral, height above deck), bottom to roof centre. */
    private static final double[][] HALF = {
        { 1.20, 0.95 }, { 1.44, 1.25 }, { 1.455, 1.52 }, { 1.46, 1.70 }, { 1.48, 2.10 }, { 1.47, 3.12 },
        { 1.38, 3.60 }, { 1.10, 3.86 }, { 0.45, 3.96 } };
    /** Strip indices (right side) that are split at the doors: lower body, stripe, upper body, window band. */
    private static final int SIDE_FIRST = 1, SIDE_LAST = 4, STRIPE_STRIP = 2, BAND_STRIP = 4;
    /** Full closed profile, going round from bottom-right over the roof to bottom-left. */
    private static final double[][] PROFILE;
    static {
        PROFILE = new double[HALF.length * 2][];
        for (int i = 0; i < HALF.length; i++) PROFILE[i] = HALF[i];
        for (int i = 0; i < HALF.length; i++) {
            double[] h = HALF[HALF.length - 1 - i];
            PROFILE[HALF.length + i] = new double[] { -h[0], h[1] };
        }
    }
    private static final double NOSE = 2.5;
    private static final double[] SLICES = { 0.0, 0.35, 0.85, 1.55, NOSE }; // distance back from the tip

    private TrainModel() { }

    public static void draw(Renderer3D r, TrackGeometry tr, Vehicle v, double doorProgress, int doorSide, boolean night) {
        draw(r,tr,v,doorProgress,doorSide,night,"RED LINE");
    }

    public static void draw(Renderer3D r,TrackGeometry tr,Vehicle v,double doorProgress,int doorSide,boolean night,String destination) {
        double lat = v.trackOffset();
        int dir = v.direction();
        double f = v.front();
        Vec3 c = tr.point(f - dir * Vehicle.TRAIN_LENGTH / 2, lat, 2);
        if (!r.visible(c.x, c.y, c.z, Vehicle.TRAIN_LENGTH / 2 + 5, 2600)) return;
        double dist = r.distanceTo(c.x, c.y, c.z);
        boolean detail = dist < 380;

        double L = Vehicle.CAR_LENGTH;
        int n = PROFILE.length;
        for (int i = 0; i < Vehicle.CARS; i++) {
            List<Poly> polys = new ArrayList<>(120);
            MeshBuilder mb = new MeshBuilder(polys);
            double sA = f - dir * (i * L + 0.35);
            double sB = f - dir * ((i + 1) * L - 0.35);
            Vec3 carCentre=tr.point((sA+sB)*.5,lat,2.3);
            if(!r.visible(carCentre.x,carCentre.y,carCentre.z,L*.58,2600)) continue;
            double carDistance=r.distanceTo(carCentre.x,carCentre.y,carCentre.z);
            boolean close=carDistance<120;
            if(carDistance>410) {
                double low=Math.min(sA,sB),high=Math.max(sA,sB);
                mb.flags(Poly.LIT);
                mb.trackBox(tr,low,high,lat-1.43,lat+1.43,1.02,2.08,BODY,BODY,0,true);
                mb.trackBox(tr,low,high,lat-1.46,lat+1.46,2.08,3.12,night?0xBAC1A7:GLASS,GLASS,Poly.GLASS,false);
                mb.trackBox(tr,low,high,lat-1.38,lat+1.38,3.12,3.95,ROOF,ROOF,0,false);
                r.submitAll(polys);
                continue;
            }
            boolean leadCab = i == 0, tailCab = i == Vehicle.CARS - 1;
            double bodyA = leadCab ? sA - dir * NOSE : sA;
            double bodyB = tailCab ? sB + dir * NOSE : sB;
            double lo = Math.min(bodyA, bodyB), hi = Math.max(bodyA, bodyB);
            Vec3 inside = tr.point((sA + sB) / 2, lat, 2.4);

            // Door positions along this car.
            double[][] doors = new double[3][];
            for (int d = 0; d < 3; d++) {
                double c0 = sA - dir * L * (0.2 + d * 0.3);
                doors[d] = new double[] { c0 - 0.68, c0 + 0.68 };
            }
            java.util.Arrays.sort(doors, (p, q) -> Double.compare(p[0], q[0]));
            // Sections between and at the doors: {from, to, isDoor}.
            List<double[]> sections = new ArrayList<>();
            double cur = lo;
            for (double[] d : doors) {
                if (d[0] > cur) sections.add(new double[] { cur, d[0], 0 });
                sections.add(new double[] { d[0], d[1], 1 });
                cur = d[1];
            }
            if (hi > cur) sections.add(new double[] { cur, hi, 0 });

            int lit = Poly.LIT | Poly.METAL;
            for (int k = 0; k < n - 1; k++) {
                double[] p0 = PROFILE[k], p1 = PROFILE[k + 1];
                double mu = (p0[1] + p1[1]) / 2;
                int right = k <= HALF.length - 2 ? k : (n - 2 - k); // matching strip on the right side
                boolean sideStrip = right >= SIDE_FIRST && right <= SIDE_LAST && k != HALF.length - 1;
                int side = p0[0] + p1[0] >= 0 ? 1 : -1;
                if (!sideStrip) {
                    int col = mu < 1.2 ? SKIRT : (mu > 3.3 ? (mu > 3.7 ? ROOF : SHOULDER) : BODY);
                    mb.quad(tr.point(lo, lat + p0[0], p0[1]), tr.point(hi, lat + p0[0], p0[1]),
                            tr.point(hi, lat + p1[0], p1[1]), tr.point(lo, lat + p1[0], p1[1]), col, Poly.CULL | lit, inside);
                    continue;
                }
                boolean openSide = side == doorSide && doorProgress > 0.01;
                for (double[] sec : sections) {
                    boolean door = sec[2] > 0;
                    int col;
                    int flags = Poly.CULL;
                    if (right == BAND_STRIP) {
                        if (door && openSide) continue;
                        else if (night) { col = 0xBCD1CC; flags |= Poly.LIT | Poly.GLASS; }
                        else { col = GLASS; flags |= Poly.GLASS; }
                    } else if (door) {
                        if(openSide) continue;
                        col = (right == STRIPE_STRIP ? STRIPE : DOOR);
                        if (!openSide) flags |= lit;
                    } else {
                        col = right == STRIPE_STRIP ? STRIPE : BODY;
                        flags |= lit;
                    }
                    boolean glazing=right==BAND_STRIP && close;
                    mb.alpha(glazing ? (night ? .33 : .62) : 1);
                    mb.quad(tr.point(sec[0], lat + p0[0], p0[1]), tr.point(sec[1], lat + p0[0], p0[1]),
                            tr.point(sec[1], lat + p1[0], p1[1]), tr.point(sec[0], lat + p1[0], p1[1]), col, flags, inside);
                    mb.alpha(1);
                }
            }
            if(close) {
                // Real interior surfaces behind the glazing, including floor, seats and light strips.
                mb.flags(Poly.LIT);
                mb.trackBox(tr,lo,hi,lat-1.41,lat+1.41,1.12,1.24,0x687B7E,0xBAAEA0,0,true);
                for(int side:new int[]{-1,1}) {
                    for(double[] sec:sections) {
                        if(sec[2]>0 || sec[1]-sec[0]<1.1) continue;
                        double a=sec[0]+.2,b=sec[1]-.2,seat=lat+side*.97;
                        mb.trackBox(tr,a,b,seat-.26,seat+.26,1.64,1.73,0x446F79,0x5CA0A6,0,true);
                        mb.trackBox(tr,a,b,seat+side*.2-.05,seat+side*.2+.05,1.73,2.16,0x558294,0x8DA9AD,0,false);
                    }
                    double light=lat+side*.64;
                    mb.trackBox(tr,lo,hi,light-.045,light+.045,3.52,3.55,0xFFF1C8,0xFFF1C8,Poly.EMISSIVE,true);
                    for(double[] door:doors) {
                        double st=door[0]-.09;
                        mb.trackBox(tr,st,st+.04,lat+side*.9-.02,lat+side*.9+.02,1.25,3.48,0xCBC7AB,0xCBC7AB,Poly.METAL,false);
                    }
                }
                mb.reset();
            }
            mb.contact(tr.point((sA+sB)/2,lat,.325),tr.heading((sA+sB)/2),1.48,L*.52,.44);
            if (!leadCab) endCap(mb, tr, bodyA, lat, inside);
            if (!tailCab) endCap(mb, tr, bodyB, lat, inside);
            if (leadCab) nose(mb, tr, sA, lat, dir, true);
            if (tailCab) nose(mb, tr, sB, lat, -dir, false);

            if (detail) {
                for (int side = -1; side <= 1; side += 2) {
                    double o = lat + side * 1.49;
                    boolean openSide = side == doorSide && doorProgress > 0.01;
                    for (double[] sec : sections) {
                        if (sec[2] > 0) {
                            // Door seams, or the two leaves slid open.
                            if (openSide) {
                                double slide = 0.66 * doorProgress, mid = (sec[0] + sec[1]) / 2, hw = (sec[1] - sec[0]) / 2;
                                sideQuad(mb, tr, mid - hw - slide, mid - slide, lat + side * 1.51, 1.2, 2.13, DOOR, lit, inside);
                                sideQuad(mb, tr, mid + slide, mid + hw + slide, lat + side * 1.51, 1.2, 2.13, DOOR, lit, inside);
                                for(int sign:new int[]{-1,1}) {
                                    double a=sign<0 ? mid-hw-slide : mid+slide;
                                    double b=a+hw;
                                    sideQuad(mb,tr,a,b,lat+side*1.51,2.13,3.12,GLASS,Poly.GLASS,inside);
                                    sideQuad(mb,tr,a,b,lat+side*1.51,3.12,3.24,DOOR,lit,inside);
                                    sideQuad(mb,tr,a,b,lat+side*1.518,1.54,1.68,STRIPE,lit,inside);
                                }
                            } else {
                                sideQuad(mb, tr, sec[0], sec[0] + 0.05, o, 1.22, 3.2, SEAM, 0, inside);
                                sideQuad(mb, tr, sec[1] - 0.05, sec[1], o, 1.22, 3.2, SEAM, 0, inside);
                                double mid = (sec[0] + sec[1]) / 2;
                                sideQuad(mb, tr, mid - 0.015, mid + 0.015, o, 1.22, 3.2, SEAM, 0, inside);
                            }
                        } else if (sec[1] - sec[0] > 1.2) {
                            // Window pillars between the side windows.
                            int panes = Math.max(1, (int) Math.round((sec[1] - sec[0]) / 1.7));
                            for (int q = 1; q < panes; q++) {
                                double ps = sec[0] + (sec[1] - sec[0]) * q / panes;
                                sideQuad(mb, tr, ps - 0.05, ps + 0.05, lat + side * 1.485, 2.1, 3.12, 0x26323C, 0, inside);
                            }
                        }
                    }
                    if (leadCab) sideQuad(mb, tr, sA - dir * (NOSE + 1.7), sA - dir * (NOSE + 0.2), lat + side * 1.5, 1.74, 1.86, ACCENT, 0, inside);
                    if (tailCab) sideQuad(mb, tr, sB + dir * (NOSE + 0.2), sB + dir * (NOSE + 1.7), lat + side * 1.5, 1.74, 1.86, ACCENT, 0, inside);
                }
                // Bogies near each end, equipment in between, roof units and the gangway.
                for (double e : new double[] { sA - dir * 2.7, sB + dir * 2.7 }) {
                    if(close) for(double axle:new double[]{e-.78,e+.78}) for(int side:new int[]{-1,1}) {
                        Vec3 a=tr.point(axle,lat+side*.87,.65),b=tr.point(axle,lat+side*1.05,.65);
                        mb.tube(a,b,.33,.33,10,0x30363A,0);
                        mb.tube(b,tr.point(axle,lat+side*1.07,.65),.185,.185,8,0x778086,Poly.METAL);
                    }
                    mb.trackBox(tr, e - 1.4, e + 1.4, lat - .85, lat + .85, 0.53, 0.98, BOGIE, BOGIE, 0, false);
                }
                double u0 = sB + dir * 4.6, u1 = sA - dir * 4.6;
                mb.trackBox(tr, Math.min(u0, u1), Math.max(u0, u1), lat - 0.98, lat + 0.98, 0.55, 0.96, UNDER, UNDER, 0, false);
                for (double q : new double[] { 0.3, 0.7 }) {
                    double m = sB + (sA - sB) * q;
                    if(close) for(int slat=0;slat<8;slat++) {
                        double q0=m-1.28+slat*.34;
                        mb.trackStrip(tr,q0,q0+.11,lat-.53,lat+.53,4.229,0x54616A,Poly.METAL);
                    }
                    mb.trackBox(tr, m - 1.6, m + 1.6, lat - 0.75, lat + 0.75, 3.9, 4.22, AC, 0xB4BBC0, Poly.LIT, false);
                }
                if (!tailCab) {
                    if(close) for(int rib=0;rib<4;rib++) {
                        double z=sB-dir*(rib*.16+.08);
                        mb.trackBox(tr,z-.037,z+.037,lat-1.13,lat+1.13,1.17,3.63,0x474B4F,0x585D60,0,true);
                    }
                    double g0 = sB, g1 = sB - dir * 0.72;
                    mb.trackBox(tr, Math.min(g0, g1), Math.max(g0, g1), lat - 1.05, lat + 1.05, 1.15, 3.6, GANGWAY, GANGWAY, 0, false);
                }
            }
            r.submitGroup(polys);
        }
        if (dist < 140) {
            Vec3 d = tr.point(f - dir * 1.08, lat, 3.28);
            r.label(d.x, d.y, d.z, destination, Math.min(.18,2.5/Math.max(1,destination.length())), new Color(255, 170, 40), new Color(8, 8, 8, 235), 140);
        }

        // Lights: headlights at the leading end, tail lights at the back.
        double ls = night ? 1.0 : 0.45;
        Color white = new Color(235, 245, 255), red = new Color(255, 55, 45);
        for (int side = -1; side <= 1; side += 2) {
            Vec3 h = tr.point(f - dir * .158, lat + side * .91, 1.63);
            r.glow(h.x, h.y, h.z, 0.5 * ls + 0.12, white, night ? 1.0 : 0.9);
            Vec3 t = tr.point(f - dir * (Vehicle.TRAIN_LENGTH - .158), lat + side * .91, 1.63);
            r.glow(t.x, t.y, t.z, 0.32 * ls + 0.1, red, 0.85);
        }
        if (night && dist < 900) {
            Vec3 beam = tr.point(f + dir * 25, lat, 0.5);
            r.glow(beam.x, beam.y, beam.z, 9, new Color(255, 240, 200), 0.16);
        }
    }

    /** Flat end of a car facing the gangway. */
    private static void endCap(MeshBuilder mb, TrackGeometry tr, double s, double lat, Vec3 inside) {
        double[][] pts = new double[PROFILE.length][];
        for (int k = 0; k < PROFILE.length; k++) {
            Vec3 p = tr.point(s, lat + PROFILE[k][0], PROFILE[k][1]);
            pts[k] = new double[] { p.x, p.y, p.z };
        }
        mb.poly(pts, CAP, Poly.CULL | Poly.LIT, inside);
    }

    /**
     * Raked, rounded cab front. Slices of the body profile get narrower, lower and pulled
     * back toward the top as they approach the tip, which gives the sloping windscreen.
     */
    private static void nose(MeshBuilder mb, TrackGeometry tr, double tip, double lat, int dir, boolean leading) {
        int n = PROFILE.length;
        Vec3[][] ring = new Vec3[SLICES.length][n];
        for (int j = 0; j < SLICES.length; j++) {
            double d = SLICES[j];
            double t = d / NOSE;
            for (int k = 0; k < n; k++) {
                double w = PROFILE[k][0], u = PROFILE[k][1];
                double recess = Math.max(0, (u - 1.8) / (3.96 - 1.8));
                double back = d + 1.45 * Math.pow(recess, 1.25) * Math.pow(1 - t, 1.15) + (u < 1.3 ? 0.18 * (1 - t) : 0);
                double ws = 0.8 + 0.2 * Math.sqrt(t);
                double uu = 1.0 + (u - 1.0) * (0.93 + 0.07 * t);
                ring[j][k] = tr.point(tip - dir * back, lat + w * ws, uu);
            }
        }
        Vec3 inside = tr.point(tip - dir * 4, lat, 2.4);
        for (int j = 0; j < SLICES.length - 1; j++) {
            for (int k = 0; k < n - 1; k++) {
                double mu = (PROFILE[k][1] + PROFILE[k + 1][1]) / 2;
                double mw = Math.abs(PROFILE[k][0] + PROFILE[k + 1][0]) / 2;
                boolean screen = mu > 2.1 && mu < 3.75 && (j == 0 || (j <= 1 && mw < 1.42) || (j <= 2 && mw < 1.2));
                boolean stripe = mu > 1.52 && mu < 1.70;
                int col = screen ? GLASS : (stripe ? STRIPE : (mu < 1.2 ? SKIRT : (mu > 3.3 ? ROOF : BODY)));
                mb.quad(ring[j][k], ring[j + 1][k], ring[j + 1][k + 1], ring[j][k + 1], col,
                        Poly.CULL | (screen ? Poly.GLASS : Poly.LIT | Poly.METAL), inside);
            }
        }
        // Loft the two mirrored shoulders across a convex, raked windscreen.
        // Shared endpoints keep the front welded to both side panels.
        for(int k=0;k<HALF.length-1;k++) {
            boolean glass=k==4 || k==5;
            int tint=switch(k) {
                case 0 -> SKIRT;
                case 1 -> BODY;
                case 2,3 -> 0x112C3C;
                case 4,5 -> GLASS;
                case 6 -> 0x204960;
                default -> ROOF;
            };
            for(int j=0;j<12;j++) {
                double l=j/6.-1, r=(j+1)/6.-1;
                boolean clear=glass && j>0 && j<11;
                mb.alpha(clear ? .64 : 1);
                mb.quad(bow(tr,tip,lat,dir,k,l),bow(tr,tip,lat,dir,k,r),
                        bow(tr,tip,lat,dir,k+1,r),bow(tr,tip,lat,dir,k+1,l),
                        tint,Poly.CULL|Poly.LIT|(glass?Poly.GLASS:Poly.METAL),inside);
            }
        }
        mb.alpha(1);
        double rear=tip-dir*2.34;
        mb.trackBox(tr,Math.min(rear,rear+dir*.07),Math.max(rear,rear+dir*.07),lat-1.14,lat+1.14,1.23,3.49,
                0x46606A,0x758687,Poly.LIT,true);
        mb.trackBox(tr,Math.min(tip-dir*.57,rear),Math.max(tip-dir*.57,rear),lat-1.04,lat+1.04,1.95,2.13,
                0x707E80,0x92A2A2,Poly.LIT,true);
        double led=tip-dir*1.74;
        mb.trackBox(tr,led-.06,led+.06,lat-.65,lat+.65,3.38,3.43,0xFFE5AD,0xFFE5AD,Poly.EMISSIVE,true);
        // Projector lenses and their machined bezels.
        for(int sign:new int[]{-1,1}) {
            double lateral=lat+sign*.91;
            Vec3 a=tr.point(tip+dir*.09,lateral,1.63),b=tr.point(tip+dir*.15,lateral,1.63);
            mb.tube(a,b,.124,.119,12,0x8193A1,Poly.METAL);
            mb.tube(b,tr.point(tip+dir*.19,lateral,1.63),.089,.089,12,leading ? 0xE5F2FA : 0xFF4836,Poly.EMISSIVE);
            Vec3 wiper=tr.point(tip+dir*.076,lat+sign*.81,2.08);
            Vec3 pivot=tr.point(tip+dir*.15,lat+sign*.08,2.18);
            mb.tube(wiper,pivot,.013,.015,5,0x20272B,0);
        }
        for(int j=-5;j<5;j++) {
            double x0=j*.15,x1=(j+1)*.15;
            Vec3 a=tr.point(tip+dir*(.34-.21*x0*x0),lat+x0,1.64+.13*x0*x0);
            Vec3 b=tr.point(tip+dir*(.34-.21*x1*x1),lat+x1,1.64+.13*x1*x1);
            mb.quad(a,b,b.add(new Vec3(0,.036,0)),a.add(new Vec3(0,.036,0)),0x60BDD9,Poly.METAL|Poly.LIT,null);
        }
    }

    private static Vec3 bow(TrackGeometry tr,double tip,double lat,int dir,int row,double across) {
        double height=HALF[row][1],width=HALF[row][0];
        double recess=Math.max(0,(height-1.8)/2.16);
        double setback=1.45*Math.pow(recess,1.25)+(height<1.3?.18:0);
        double bulge=.3*(1-across*across)*(1-.55*recess);
        return tr.point(tip+dir*(bulge-setback),lat+width*.8*across,1+(height-1)*.93);
    }

    private static void sideQuad(MeshBuilder mb, TrackGeometry tr, double s0, double s1, double lateral, double u0, double u1,
                                 int color, int flags, Vec3 inside) {
        mb.quad(tr.point(s0, lateral, u0), tr.point(s1, lateral, u0), tr.point(s1, lateral, u1), tr.point(s0, lateral, u1),
                color, Poly.CULL | flags, inside);
    }

    /** Doors open on the platform side: for the player's train that is the right-hand side. */
    public static int platformSide(Vehicle v) {
        return v.trackOffset() > 0 ? 1 : -1;
    }
}
