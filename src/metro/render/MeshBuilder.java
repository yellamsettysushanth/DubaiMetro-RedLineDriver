package metro.render;

import metro.math.Vec3;
import metro.sim.TrackGeometry;

import java.util.ArrayList;
import java.util.List;

/**
 * Helper for creating polygons: boxes, prisms and quads, either free-standing or
 * following the track. Every helper appends to the list it was created with.
 */
public final class MeshBuilder {
    private final List<Poly> out;
    private int flags;
    private double lod = 1e9;
    private double bias;
    private int seed;
    private double alpha = 1;

    public MeshBuilder(List<Poly> out) { this.out = out; }
    public MeshBuilder() { this(new ArrayList<>()); }

    public List<Poly> polys() { return out; }

    /** Material flags added to every polygon until changed. */
    public MeshBuilder flags(int f) { flags = f; return this; }
    public MeshBuilder lod(double d) { lod = d; return this; }
    public MeshBuilder bias(double b) { bias = b; return this; }
    public MeshBuilder seed(int s) { seed = s; return this; }
    public MeshBuilder alpha(double a) { alpha = a; return this; }
    public MeshBuilder reset() { flags = 0; lod = 1e9; bias = 0; seed = 0; alpha = 1; return this; }

    static double[] p(Vec3 v) { return new double[] { v.x, v.y, v.z }; }

    /** Newell's method: a robust normal for any planar polygon. */
    static Vec3 newell(double[][] pts) {
        double nx = 0, ny = 0, nz = 0;
        for (int i = 0; i < pts.length; i++) {
            double[] a = pts[i], b = pts[(i + 1) % pts.length];
            nx += (a[1] - b[1]) * (a[2] + b[2]);
            ny += (a[2] - b[2]) * (a[0] + b[0]);
            nz += (a[0] - b[0]) * (a[1] + b[1]);
        }
        return new Vec3(nx, ny, nz).normalize();
    }

    /** Adds a polygon whose normal points away from 'inside' (or as wound if inside is null). */
    public void poly(double[][] pts, int color, int extraFlags, Vec3 inside) {
        Vec3 n = newell(pts);
        if (inside != null) {
            double cx = 0, cy = 0, cz = 0;
            for (double[] q : pts) { cx += q[0]; cy += q[1]; cz += q[2]; }
            cx /= pts.length; cy /= pts.length; cz /= pts.length;
            if (n.dot(new Vec3(cx - inside.x, cy - inside.y, cz - inside.z)) < 0) n = n.scale(-1);
        }
        out.add(new Poly(pts, n, color, flags | extraFlags, bias, lod, seed, alpha));
    }

    public void quad(Vec3 a, Vec3 b, Vec3 c, Vec3 d, int color, int extraFlags, Vec3 inside) {
        poly(new double[][] { p(a), p(b), p(c), p(d) }, color, extraFlags, inside);
    }

    /**
     * A box from 8 corners: b[0..3] around the bottom, t[0..3] above them.
     * Side faces are wound bottom-left, bottom-right, top-right, top-left so window lines work.
     */
    public void box(Vec3[] b, Vec3[] t, int side, int top, int bottom, int sideFlags, boolean drawBottom) {
        Vec3 c = new Vec3(0, 0, 0);
        for (int i = 0; i < 4; i++) c = c.add(b[i]).add(t[i]);
        c = c.scale(1 / 8.0);
        for (int i = 0; i < 4; i++) {
            int j = (i + 1) % 4;
            quad(b[i], b[j], t[j], t[i], side, Poly.CULL | sideFlags, c);
        }
        poly(new double[][] { p(t[0]), p(t[1]), p(t[2]), p(t[3]) }, top, Poly.CULL, c);
        if (drawBottom) poly(new double[][] { p(b[0]), p(b[1]), p(b[2]), p(b[3]) }, bottom, Poly.CULL, c);
    }

    /** Box that follows the track between s0 and s1. Heights are relative to the deck surface. */
    public void trackBox(TrackGeometry tr, double s0, double s1, double lat0, double lat1,
                         double up0, double up1, int side, int top, int sideFlags, boolean drawBottom) {
        Vec3[] b = { tr.point(s0, lat0, up0), tr.point(s0, lat1, up0), tr.point(s1, lat1, up0), tr.point(s1, lat0, up0) };
        Vec3[] t = { tr.point(s0, lat0, up1), tr.point(s0, lat1, up1), tr.point(s1, lat1, up1), tr.point(s1, lat0, up1) };
        box(b, t, side, top, darker(side, 0.6), sideFlags, drawBottom);
    }

    /** Box beside the track with absolute heights (y0..y1 above the ground). */
    public void groundBox(TrackGeometry tr, double s0, double s1, double lat0, double lat1,
                          double y0, double y1, int side, int top, int sideFlags) {
        Vec3[] b = { tr.groundPoint(s0, lat0, y0), tr.groundPoint(s0, lat1, y0), tr.groundPoint(s1, lat1, y0), tr.groundPoint(s1, lat0, y0) };
        Vec3[] t = { tr.groundPoint(s0, lat0, y1), tr.groundPoint(s0, lat1, y1), tr.groundPoint(s1, lat1, y1), tr.groundPoint(s1, lat0, y1) };
        box(b, t, side, top, side, sideFlags, false);
    }

    /** Flat strip lying on the track (e.g. rails), heights relative to the deck. */
    public void trackStrip(TrackGeometry tr, double s0, double s1, double lat0, double lat1, double up, int color, int extraFlags) {
        Vec3 a = tr.point(s0, lat0, up), b = tr.point(s0, lat1, up), c = tr.point(s1, lat1, up), d = tr.point(s1, lat0, up);
        Vec3 below = a.add(new Vec3(0, -5, 0));
        quad(a, b, c, d, color, Poly.CULL | extraFlags, below);
    }

    /** Flat strip on the ground beside the track. */
    public void groundStrip(TrackGeometry tr, double s0, double s1, double lat0, double lat1, double y, int color, int extraFlags) {
        Vec3 a = tr.groundPoint(s0, lat0, y), b = tr.groundPoint(s0, lat1, y), c = tr.groundPoint(s1, lat1, y), d = tr.groundPoint(s1, lat0, y);
        quad(a, b, c, d, color, extraFlags, a.add(new Vec3(0, -5, 0)));
    }

    /** Rectangular block centred at (cx, cz), rotated by heading. */
    public void block(double cx, double cz, double heading, double width, double depth, double y0, double y1,
                      int side, int top, int sideFlags) {
        Vec3[] b = new Vec3[4], t = new Vec3[4];
        double cs = Math.cos(heading), sn = Math.sin(heading);
        double[][] corners = { { -width / 2, -depth / 2 }, { width / 2, -depth / 2 }, { width / 2, depth / 2 }, { -width / 2, depth / 2 } };
        for (int i = 0; i < 4; i++) {
            double lx = corners[i][0], lz = corners[i][1];
            double wx = cx + lx * cs + lz * sn, wz = cz - lx * sn + lz * cs;
            b[i] = new Vec3(wx, y0, wz);
            t[i] = new Vec3(wx, y1, wz);
        }
        box(b, t, side, top, side, sideFlags, false);
    }

    /** Vertical prism with 'sides' faces; top radius may differ (tapered). */
    public void prism(double cx, double cz, double y0, double y1, double r0, double r1, int sides, double rot,
                      int side, int top, int sideFlags, boolean cap) {
        Vec3 c = new Vec3(cx, (y0 + y1) / 2, cz);
        Vec3[] b = new Vec3[sides], t = new Vec3[sides];
        for (int i = 0; i < sides; i++) {
            double a = rot + i * 2 * Math.PI / sides;
            b[i] = new Vec3(cx + Math.cos(a) * r0, y0, cz + Math.sin(a) * r0);
            t[i] = new Vec3(cx + Math.cos(a) * r1, y1, cz + Math.sin(a) * r1);
        }
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            quad(b[i], b[j], t[j], t[i], side, Poly.CULL | sideFlags, c);
        }
        if (cap && r1 > 0.01) {
            double[][] pts = new double[sides][];
            for (int i = 0; i < sides; i++) pts[i] = p(t[i]);
            poly(pts, top, Poly.CULL, c);
        }
    }

    /**
     * Extrudes a footprint (list of {x, z} points, in order around the outline) from y0 to y1.
     * The top can be tilted: topLift is added to y1 in proportion to each point's position along
     * the (tiltX, tiltZ) direction (used for sloping roofs).
     */
    public void extrude(List<double[]> footprint, double y0, double y1, int side, int top, int sideFlags,
                        double tiltX, double tiltZ, double topLift) {
        int n = footprint.size();
        double cx = 0, cz = 0;
        for (double[] q : footprint) { cx += q[0]; cz += q[1]; }
        cx /= n; cz /= n;
        double maxD = 1e-9, minD = 1e9;
        for (double[] q : footprint) {
            double d = (q[0] - cx) * tiltX + (q[1] - cz) * tiltZ;
            maxD = Math.max(maxD, d); minD = Math.min(minD, d);
        }
        Vec3[] b = new Vec3[n], t = new Vec3[n];
        for (int i = 0; i < n; i++) {
            double[] q = footprint.get(i);
            double lift = topLift == 0 ? 0 : topLift * ((q[0] - cx) * tiltX + (q[1] - cz) * tiltZ - minD) / (maxD - minD);
            b[i] = new Vec3(q[0], y0, q[1]);
            t[i] = new Vec3(q[0], y1 + lift, q[1]);
        }
        Vec3 c = new Vec3(cx, (y0 + y1) / 2, cz);
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            quad(b[i], b[j], t[j], t[i], side, Poly.CULL | sideFlags, c);
        }
        double[][] cap = new double[n][];
        for (int i = 0; i < n; i++) cap[i] = p(t[i]);
        poly(cap, top, Poly.CULL, new Vec3(cx, y0, cz));
    }

    /** Rectangle with cut corners, centred at (cx, cz) and rotated by heading. */
    public static List<double[]> chamferedRect(double cx, double cz, double heading, double w, double d, double cut) {
        double hw = w / 2, hd = d / 2;
        double[][] local = { { -hw + cut, -hd }, { hw - cut, -hd }, { hw, -hd + cut }, { hw, hd - cut },
                             { hw - cut, hd }, { -hw + cut, hd }, { -hw, hd - cut }, { -hw, -hd + cut } };
        List<double[]> out = new ArrayList<>();
        double cs = Math.cos(heading), sn = Math.sin(heading);
        for (double[] q : local) out.add(new double[] { cx + q[0] * cs + q[1] * sn, cz - q[0] * sn + q[1] * cs });
        return out;
    }

    /** Square-ish prism whose top ring is rotated relative to the bottom (twisted towers). */
    public void prismTwisted(double cx, double cz, double y0, double y1, double r, double rot0, double rot1, int sides,
                             int side, int top, int sideFlags) {
        Vec3 c = new Vec3(cx, (y0 + y1) / 2, cz);
        Vec3[] b = new Vec3[sides], t = new Vec3[sides];
        for (int i = 0; i < sides; i++) {
            double a0 = rot0 + i * 2 * Math.PI / sides, a1 = rot1 + i * 2 * Math.PI / sides;
            b[i] = new Vec3(cx + Math.cos(a0) * r, y0, cz + Math.sin(a0) * r);
            t[i] = new Vec3(cx + Math.cos(a1) * r, y1, cz + Math.sin(a1) * r);
        }
        for (int i = 0; i < sides; i++) {
            int j = (i + 1) % sides;
            quad(b[i], b[j], t[j], t[i], side, Poly.CULL | sideFlags, c);
        }
        double[][] cap = new double[sides][];
        for (int i = 0; i < sides; i++) cap[i] = p(t[i]);
        poly(cap, top, Poly.CULL, new Vec3(cx, y0, cz));
    }

    /** Closed tapered tube between two joints, including horizontal axles and inclined braces. */
    public void tube(Vec3 a, Vec3 b, double ra, double rb, int sides, int color, int material) {
        Vec3 axis=b.sub(a).normalize();
        if(axis.length()<0.5) return;
        Vec3 ref=Math.abs(axis.y)<0.85 ? new Vec3(0,1,0) : new Vec3(1,0,0);
        Vec3 u=axis.cross(ref).normalize(), v=axis.cross(u);
        Vec3 centre=a.add(b).scale(.5);
        Vec3[] lo=new Vec3[sides], hi=new Vec3[sides];
        for(int i=0;i<sides;i++) {
            double angle=i*Math.PI*2/sides;
            Vec3 radial=u.scale(Math.cos(angle)).add(v.scale(Math.sin(angle)));
            lo[i]=a.add(radial.scale(ra)); hi[i]=b.add(radial.scale(rb));
        }
        double[][] top=new double[sides][],base=new double[sides][];
        for(int i=0;i<sides;i++) {
            int j=(i+1)%sides;
            quad(lo[i],lo[j],hi[j],hi[i],color,Poly.CULL|material,centre);
            top[i]=p(hi[i]); base[i]=p(lo[i]);
        }
        poly(top,color,Poly.CULL|material,centre);
        poly(base,color,Poly.CULL|material,centre);
    }

    /** Two overlapping translucent ellipses give a soft contact shadow close to the support. */
    public void contact(Vec3 centre,double heading,double width,double length,double strength) {
        int oldFlags=flags; double oldAlpha=alpha,oldBias=bias;
        flags=Poly.NO_EDGE|Poly.EMISSIVE; bias=.3;
        for(int layer=0;layer<2;layer++) {
            alpha=strength*(layer==0 ? .42 : .65);
            double scale=layer==0 ? 1 : .76;
            double[][] pts=new double[12][];
            for(int i=0;i<12;i++) {
                double angle=i*Math.PI/6, x=width*scale*Math.cos(angle),z=length*scale*Math.sin(angle);
                pts[i]=new double[]{centre.x+x*Math.cos(heading)+z*Math.sin(heading),centre.y+layer*.002,
                        centre.z-x*Math.sin(heading)+z*Math.cos(heading)};
            }
            poly(pts,0x182128,0,null);
        }
        flags=oldFlags; alpha=oldAlpha; bias=oldBias;
    }

    public static int darker(int rgb, double k) {
        int r = (int) (((rgb >> 16) & 255) * k), g = (int) (((rgb >> 8) & 255) * k), b = (int) ((rgb & 255) * k);
        return (Math.min(255, r) << 16) | (Math.min(255, g) << 8) | Math.min(255, b);
    }

    public static int mix(int a, int b, double t) {
        int r = (int) (((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) (((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) ((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }
}
