package metro.world;

import metro.math.Vec3;
import metro.render.MeshBuilder;
import metro.render.Palette;
import metro.render.Poly;
import metro.render.Renderer3D;
import metro.sim.DriveSession;
import metro.sim.Route;
import metro.sim.ServiceTrain;
import metro.sim.SpeedZone;
import metro.sim.Station;
import metro.sim.TrackGeometry;
import metro.sim.Train;
import metro.sim.Vehicle;

import java.awt.Color;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * The 3D city along the line: viaduct, stations, Sheikh Zayed Road, buildings and landmarks.
 * Static parts are built once per run; trains, cars, passengers and signals are drawn each frame.
 */
public final class World {
    public static final double STATION_DECK = 12.6;   // half-width of the deck at stations
    public static final double PLATFORM_OUTER = 11.4;  // outer edge of the platforms
    private static final double DECK = 5.4;           // half-width of the plain viaduct
    private static final double CHUNK = 40;

    private final Route route;
    private final TrackGeometry track;
    private final Palette palette;
    private final List<WorldObject> objects = new ArrayList<>();
    private final List<Vec3> lamps = new ArrayList<>();
    private final List<Vec3> stationLights = new ArrayList<>();
    private final List<Vec3> beacons = new ArrayList<>(); // red aircraft-warning lights on tall towers
    private final List<double[]> exclusions = new ArrayList<>(); // x, z, radius
    private final List<double[]> corridors = new ArrayList<>();  // x1, z1, x2, z2: keep views of landmarks open
    private final List<Figure> figures = new ArrayList<>();
    private final Traffic traffic;
    private final metro.render.SunShadow shadows;
    private final double canalS;
    private final java.util.Map<Station,List<Poly>[]> stationaryLeaves=new java.util.IdentityHashMap<>();
    private double lastCrowdTime=-1;
    private int crowdStop=-1,initialBoard,initialOff;

    /** A person waiting on a platform. */
    private static final class Figure {
        int station; boolean rightSide; int order;
        double s, lat; int clothes, skin; double height;
        List<Poly> idleLod;
    }

    public World(Route route, Palette palette) {
        this.route = route;
        this.track = route.track();
        this.palette = palette;
        int bb = indexOf("Business Bay");
        canalS = bb >= 0 ? route.station(bb).stopPosition() + 760 : -1e9;
        buildLandmarks();
        buildTrack();
        for (int i = 0; i < route.stationCount(); i++) buildStation(i);
        buildCity();
        traffic = new Traffic(track, 70);
        if(palette.night) shadows=null;
        else {
            double x0=0,z0=0,x1=0,z1=0;
            for(double s=-400;s<track.length()+600;s+=100) {
                Vec3 q=track.groundPoint(s,0,0);
                x0=Math.min(x0,q.x); z0=Math.min(z0,q.z); x1=Math.max(x1,q.x); z1=Math.max(z1,q.z);
            }
            shadows=new metro.render.SunShadow(palette.sunDir,x0-500,z0-500,x1+500,z1+500);
            for(WorldObject o:objects) {
                StaticMesh mesh=o instanceof StationObject station ? station.mesh : (StaticMesh)o;
                for(Poly p:mesh.polys) shadows.cast(p);
                for(List<Poly> group:mesh.groups) for(Poly p:group) shadows.cast(p);
            }
        }
    }

    private int indexOf(String name) {
        for (int i = 0; i < route.stationCount(); i++) if (route.station(i).name().startsWith(name)) return i;
        return -1;
    }

    private boolean inStation(double s, double margin) {
        for (Station st : route.stations()) {
            if (s > st.platformStart() - 16 - margin && s < st.platformEnd() + 16 + margin) return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ track and road

    private void buildTrack() {
        double start = -400, end = track.length() + 400;
        for (double c = start; c < end; c += CHUNK) {
            StaticMesh chunk = new StaticMesh();
            MeshBuilder mb = chunk.builder();
            for (double s0 = c; s0 < c + CHUNK - 0.01; s0 += 20) {
                double s1 = s0 + 20;
                boolean station = inStation(s0 + 5, 0) || inStation(s1 - 5, 0);
                double half = station ? STATION_DECK : DECK;
                // Deck girder: its top surface starts an ordered group so the track details
                // on it are always drawn after it.
                List<Poly> deck = new ArrayList<>();
                new MeshBuilder(deck).flags(Poly.CONCRETE).trackBox(track, s0, s1, -half, half, -1.8, 0, 0xE4E0D7, 0xA9A397, 0, true);
                Poly deckTop = deck.remove(4);
                mb.polys().addAll(deck);
                if(!station) {
                    mb.reset().lod(850).flags(Poly.CONCRETE);
                    for(int sign:new int[]{-1,1}) {
                        mb.quad(track.point(s0,sign*half,-.4),track.point(s1,sign*half,-.4),
                                track.point(s1,sign*(half-1.6),-2.35),track.point(s0,sign*(half-1.6),-2.35),0xB7B6AE,0,null);
                    }
                    mb.trackBox(track,s0,s1,-half+1.6,half-1.6,-2.36,-1.77,0xC1BEB1,0xCDC9BF,0,true);
                }
                MeshBuilder gb = chunk.groupBuilder();
                gb.polys().add(deckTop);
                gb.reset().lod(500);
                gb.trackStrip(track, s0, s1, -0.7, 0.7, 0.09, 0x948E82, 0);
                for (double t : new double[] { Route.PLAYER_TRACK, Route.OTHER_TRACK }) {
                    gb.reset().lod(700);
                    gb.trackStrip(track, s0, s1, t - 1.25, t + 1.25, 0.05, 0x726E66, Poly.CONCRETE);
                }
                for (double t : new double[] { Route.PLAYER_TRACK, Route.OTHER_TRACK }) {
                    gb.reset().lod(70);
                    for (double q = s0; q < s1 - 0.01; q += 1.25) {
                        gb.trackStrip(track, q, q + 0.32, t - 1.05, t + 1.05, 0.14, 0xA5A091, Poly.NO_EDGE | Poly.CONCRETE);
                    }
                    gb.reset().lod(420);
                    for (double q = s0; q < s1 - 0.01; q += 10) {
                        gb.trackStrip(track, q, q + 10, t - 0.76, t - 0.68, 0.3, 0xC5CCCE, Poly.NO_EDGE | Poly.METAL);
                        gb.trackStrip(track, q, q + 10, t + 0.68, t + 0.76, 0.3, 0xC5CCCE, Poly.NO_EDGE | Poly.METAL);
                    }
                    for(int side:new int[]{-1,1}) {
                        double rail=t+side*.72;
                        gb.reset().flags(Poly.METAL).lod(110);
                        gb.trackBox(track,s0,s1,rail-.025,rail+.025,.14,.291,0x73655A,0xAA9E91,0,false);
                        gb.trackStrip(track,s0,s1,rail-.078,rail+.078,.151,0x716C66,0);
                    }
                    double third = t + Math.signum(t) * 1.55;
                    gb.reset().lod(220);
                    gb.trackStrip(track, s0, s1, third - 0.08, third + 0.08, 0.33, 0xAB945D, Poly.NO_EDGE | Poly.METAL);
                }
            }
            if (!inStation(c + 2, 0) && !inStation(c + CHUNK - 2, 0)) {
                mb.reset();
                mb.trackBox(track, c, c + CHUNK, DECK - 0.35, DECK, 0, 1.05, 0xE2DED5, 0xC9C4B9, 0, false);
                mb.trackBox(track, c, c + CHUNK, -DECK, -DECK + 0.35, 0, 1.05, 0xE2DED5, 0xC9C4B9, 0, false);
                // Metal railing on top of each parapet: a see-through mesh panel and a top rail.
                for (int side = -1; side <= 1; side += 2) {
                    double rl = side * (DECK - 0.18);
                    mb.reset().lod(600).alpha(0.35).flags(Poly.TRANSLUCENT | Poly.NO_EDGE);
                    mb.quad(track.point(c, rl, 1.05), track.point(c + CHUNK, rl, 1.05), track.point(c + CHUNK, rl, 1.75),
                            track.point(c, rl, 1.75), 0x5E666C, 0, null);
                    mb.reset().lod(800);
                    mb.trackBox(track, c, c + CHUNK, rl - 0.05, rl + 0.05, 1.72, 1.82, 0xAEB4B8, 0xC4C9CC, 0, false);
                    for (double q = c; q < c + CHUNK - 0.1; q += 4) {
                        mb.reset().lod(250);
                        mb.trackBox(track, q - 0.04, q + 0.04, rl - 0.04, rl + 0.04, 1.05, 1.75, 0x8D9499, 0x8D9499, 0, false);
                    }
                }
            } else {
                for (double s0 = c; s0 < c + CHUNK - 0.01; s0 += 10) {
                    if (inStation(s0 + 5, 0)) continue;
                    mb.reset();
                    mb.trackBox(track, s0, s0 + 10, DECK - 0.35, DECK, 0, 1.05, 0xD7D1C4, 0xBDB7AA, 0, false);
                    mb.trackBox(track, s0, s0 + 10, -DECK, -DECK + 0.35, 0, 1.05, 0xD7D1C4, 0xBDB7AA, 0, false);
                }
            }
            buildGround(chunk.groupBuilder(), c, c + CHUNK, inStation(c + CHUNK / 2, 0));
            // Piers every 32 m.
            for (double p = Math.ceil(c / 32) * 32; p < c + CHUNK; p += 32) {
                double top = track.deckHeight(p) - 1.8;
                mb.reset().lod(1300).flags(Poly.CONCRETE);
                mb.contact(track.groundPoint(p,0,.108),track.heading(p),3.6,2.8,.35);
                mb.groundBox(track, p - 0.8, p + 0.8, -1.1, 1.1, 0, top - 1.2, 0xDCD8CE, 0xDCD8CE, 0);
                mb.groundBox(track, p - 1.3, p + 1.3, -4.4, 4.4, top - 1.2, top, 0xE2DED5, 0xE2DED5, 0);
            }
            // Lamps and palms along the road.
            for (double p = Math.ceil(c / 48) * 48; p < c + CHUNK; p += 48) {
                if (Math.abs(p - canalS) < 30) continue;
                streetLamp(mb, p, -35);
                lamps.add(track.groundPoint(p, -35 + 2.6, 12.2));
                lamps.add(track.groundPoint(p, -35 - 2.6, 12.2));
            }
            for (double p = Math.ceil(c / 24) * 24 + 12; p < c + CHUNK; p += 24) {
                if (Math.abs(p - canalS) < 30) continue;
                palm(mb, track.groundPoint(p, -35, 0), (int) p);
                if (((int) p / 24) % 2 == 0) palm(mb, track.groundPoint(p + 5, 21.5, 0), (int) p + 3);
            }
            chunk.finish();
            objects.add(chunk);
        }
    }

    private void buildGround(MeshBuilder mb, double s0, double s1, boolean station) {
        boolean canal = Math.abs((s0 + s1) / 2 - canalS) < 22;
        mb.reset().flags(Poly.GROUND);
        // Sheikh Zayed Road: two carriageways with a planted median.
        mb.groundStrip(track, s0, s1, -32, -11, 0.03, 0x43474C, Poly.ASPHALT);
        mb.groundStrip(track, s0, s1, -59.5, -38, 0.03, 0x43474C, Poly.ASPHALT);
        mb.groundStrip(track, s0, s1, -38, -32, 0.05, 0xCDC2AB, 0);
        mb.groundStrip(track, s0, s1, -36.6, -33.4, 0.07, 0x6F8A4C, 0);
        if (canal) {
            mb.groundStrip(track, s0, s1, -420, -62, 0.0, 0x2F6F86, Poly.GLASS);
            mb.groundStrip(track, s0, s1, -10, 420, 0.0, 0x2F6F86, Poly.GLASS);
        } else {
            mb.groundStrip(track, s0, s1, -66, -59.5, 0.04, 0xB9AE88, 0);
            mb.groundStrip(track, s0, s1, -11, 12, 0.02, 0xC2B497, 0);
            mb.groundStrip(track, s0, s1, 12, 19.5, 0.03, 0x55575B, 0);
            mb.groundStrip(track, s0, s1, 19.5, 23.5, 0.04, 0xCBBFA8, 0);
            if (!station) mb.groundStrip(track, s0, s1, -8.5, 8.5, 0.05, 0x7B8C55, 0);
        }
        // Shadow of the viaduct, shifted away from the sun.
        double h = track.deckHeight(s0);
        double heading = track.heading(s0);
        double rightX = Math.cos(heading), rightZ = -Math.sin(heading);
        double sunLat = palette.sunDir.x * rightX + palette.sunDir.z * rightZ;
        double shift = palette.night ? 0 : -h * sunLat / Math.max(0.15, palette.sunDir.y);
        double half = station ? STATION_DECK : DECK;
        mb.reset().flags(Poly.GROUND | Poly.EMISSIVE | Poly.NO_EDGE).alpha(palette.night ? 0.12 : 0.22).bias(-0.5);
        mb.groundStrip(track, s0, s1, shift - half, shift + half, 0.08, 0x000000, 0);
        // Lane markings (near the camera only).
        mb.reset().flags(Poly.GROUND | Poly.NO_EDGE).lod(190).bias(0.2);
        for (double lane : new double[] { -14.75, -18.25, -21.75, -25.25, -28.75, -41.25, -44.75, -48.25, -51.75, -55.25 }) {
            for (double q = s0; q < s1; q += 12) mb.groundStrip(track, q, q + 3, lane - 0.08, lane + 0.08, 0.09, 0xE8E6DF, 0);
        }
        mb.reset().flags(Poly.GROUND | Poly.NO_EDGE).lod(420).bias(0.2);
        for (double edge : new double[] { -11.4, -31.6, -38.4, -59.1 }) {
            mb.groundStrip(track, s0, s1, edge - 0.1, edge + 0.1, 0.09, 0xF0EEE8, 0);
        }
        mb.reset();
    }

    private void streetLamp(MeshBuilder mb, double s, double lat) {
        Vec3 base = track.groundPoint(s, lat, 0);
        double h = track.heading(s);
        mb.reset().lod(600);
        mb.prism(base.x, base.z, 0, 12.5, 0.18, 0.12, 4, h, 0x9EA3A7, 0x9EA3A7, 0, false);
        mb.block(base.x, base.z, h + Math.PI / 2, 5.6, 0.25, 12.3, 12.55, 0x9EA3A7, 0x9EA3A7, 0);
        mb.reset();
    }

    private void palm(MeshBuilder mb, Vec3 base, int seed) {
        Random r = new Random(seed * 31L);
        double h = 7 + r.nextDouble() * 4;
        mb.reset().lod(420);
        mb.prism(base.x, base.z, 0, h, 0.32, 0.22, 5, seed, 0x7A5F43, 0x7A5F43, 0, false);
        int fronds=11;
        mb.lod(240);
        double rot=r.nextDouble()*Math.PI;
        for(int i=0;i<fronds;i++) {
            double a=rot+i*2*Math.PI/fronds,len=3.4+r.nextDouble()*1.7;
            double ca=Math.cos(a),sa=Math.sin(a),lift=1+r.nextDouble()*1.4,bend=1.3+r.nextDouble();
            Vec3[] left=new Vec3[5],right=new Vec3[5];
            for(int j=0;j<=4;j++) {
                double t=j/4.,cx=base.x+t*len*ca,cz=base.z+t*len*sa;
                double y=base.y+h+lift*Math.sin(Math.PI*t)-bend*t*t;
                left[j]=new Vec3(cx-.69*sa,y,cz+.69*ca); right[j]=new Vec3(cx+.69*sa,y,cz-.69*ca);
            }
            for(int j=0;j<4;j++) {
                mb.seed(j).quad(left[j],right[j],right[j+1],left[j+1],i%2==0 ? 0x6D814C : 0x7F945A,Poly.FROND,null);
            }
        }
        mb.reset();
    }

    // ------------------------------------------------------------------ stations

    private void buildStation(int index) {
        Station st = route.station(index);
        StaticMesh mesh = new StaticMesh();
        MeshBuilder mb = mesh.builder();
        double a = st.platformStart(), b = st.platformEnd();
        double shellA = a - 16, shellB = b + 16;
        double PH = Route.PLATFORM_HEIGHT;
        double edge = Route.PLAYER_TRACK + Route.PLATFORM_EDGE;

        // Platforms (both sides): light tiled floor, tactile strip and the wavy blue and red bands.
        for (double s0 = a; s0 < b - 0.01; s0 += 20) {
            double s1 = Math.min(b, s0 + 20);
            for (int side = -1; side <= 1; side += 2) {
                MeshBuilder pg = mesh.groupBuilder().flags(Poly.LIT | Poly.STONE_TILE);
                double l0 = side > 0 ? edge : -PLATFORM_OUTER, l1 = side > 0 ? PLATFORM_OUTER : -edge;
                pg.trackBox(track, s0, s1, l0, l1, 0, PH, 0xBDB6AA, 0xD1CBC1, 0, false);
                pg.reset().lod(260).flags(Poly.LIT | Poly.NO_EDGE);
                double t0 = side * (edge + 0.55), t1 = side * (edge + 0.85);
                pg.trackStrip(track, s0, s1, Math.min(t0, t1), Math.max(t0, t1), PH + 0.01, 0xECC24C, Poly.TACTILE);
                for (double q = s0; q < s1 - 0.01; q += 4) {
                    double q1 = Math.min(s1, q + 4);
                    for (int band = 0; band < 2; band++) {
                        double base = edge + 1.9 + band * 0.42;
                        double w0 = base + 0.75 * Math.sin(q * 0.16), w1 = base + 0.75 * Math.sin(q1 * 0.16);
                        double hw = band == 0 ? 0.16 : 0.11;
                        int col = band == 0 ? 0x1F3F98 : 0xB3263A;
                        double[][] pts = {
                            pv(track.point(q, side * (w0 - hw), PH + 0.015)), pv(track.point(q1, side * (w1 - hw), PH + 0.015)),
                            pv(track.point(q1, side * (w1 + hw), PH + 0.015)), pv(track.point(q, side * (w0 + hw), PH + 0.015)) };
                        pg.poly(pts, col, Poly.CULL, track.point(q, 0, PH - 5));
                    }
                }
            }
        }
        // Outer walls / parapets at station level.
        mb.reset().flags(Poly.LIT);
        for (double s0 = shellA; s0 < shellB - 0.01; s0 += 12) {
            double s1 = Math.min(shellB, s0 + 12);
            mb.trackBox(track, s0, s1, STATION_DECK - 0.5, STATION_DECK, 0, PH + 1.1, 0xD8D2C6, 0xC6C0B4, 0, false);
            mb.trackBox(track, s0, s1, -STATION_DECK, -STATION_DECK + 0.5, 0, PH + 1.1, 0xD8D2C6, 0xC6C0B4, 0, false);
        }
        platformScreenDoors(mb, st, 1);
        platformScreenDoors(mb, st, -1);

        // The shell roof: silver cladding outside, a golden ribbed ceiling inside, glazed low down.
        int segs = 20;
        double span = STATION_DECK - 0.2, rise = 10.5;
        for (double s0=shellA;s0<shellB-.01;s0+=6) {
            double s1=Math.min(shellB,s0+6);
            Vec3 axis=track.point((s0+s1)/2,0,PH+1.1);
            for(int k=0;k<segs;k++) {
                double t0=Math.PI*k/segs,t1=Math.PI*(k+1)/segs;
                boolean glass=k<4 || k>=segs-4;
                Vec3 a0=shell(s0,t0,1,shellA,shellB),a1=shell(s1,t0,1,shellA,shellB);
                Vec3 b0=shell(s0,t1,1,shellA,shellB),b1=shell(s1,t1,1,shellA,shellB);
                if(glass) {
                    mb.reset().alpha(.36).flags(Poly.GLASS);
                    mb.quad(a0,a1,b1,b0,0x528093,0,null);
                } else {
                    int bronze=MeshBuilder.mix(0xAC7846,0xD4AD76,.45+.32*Math.cos((s0-shellA)*.09+k*.4));
                    mb.reset().flags(Poly.METAL);
                    mb.quad(a0,a1,b1,b0,bronze,Poly.CULL,axis);
                    Vec3 inner=shell(s0,t0,.976,shellA,shellB);
                    Vec3 centre=a0.add(b1).scale(.5);
                    mb.reset().flags(Poly.LIT|Poly.METAL);
                    mb.quad(inner,shell(s1,t0,.976,shellA,shellB),shell(s1,t1,.976,shellA,shellB),
                            shell(s0,t1,.976,shellA,shellB),0xC1A17D,Poly.CULL,centre.scale(2).sub(axis));
                }
                // Raised external standing seams and the soffit's structural arch share the profile.
                mb.reset().lod(550).flags(Poly.METAL|Poly.LIT);
                mb.quad(shell(s0,t0,1.003,shellA,shellB),shell(s0+.12,t0,1.003,shellA,shellB),
                        shell(s0+.12,t1,1.003,shellA,shellB),shell(s0,t1,1.003,shellA,shellB),glass ? 0xADB7B8 : 0xE1C093,0,null);
                mb.quad(shell(s0,t0,.965,shellA,shellB),shell(s0+.22,t0,.965,shellA,shellB),
                        shell(s0+.22,t1,.965,shellA,shellB),shell(s0,t1,.965,shellA,shellB),0x796E61,0,null);
                if(k==4 || k==segs-5) {
                    mb.reset().flags(Poly.NIGHT_GLOW|Poly.LIT);
                    mb.quad(shell(s0+.2,t0,.961,shellA,shellB),shell(s1-.2,t0,.961,shellA,shellB),
                            shell(s1-.2,t0+.012,.961,shellA,shellB),shell(s0+.2,t0+.012,.961,shellA,shellB),0xFFE0AD,0,null);
                }
            }
        }
        // Glazed end arches (lit warm white at night), above the train opening.
        for (double se : new double[] { shellA, shellB }) {
            double tStart = Math.asin(4.5 / rise);
            int steps = 10;
            double[][] fan = new double[steps + 1][];
            for (int i = 0; i <= steps; i++) {
                double t = tStart + (Math.PI - 2 * tStart) * i / steps;
                fan[i] = pv(track.point(se, -span * Math.cos(t), PH + 1.1 + rise * Math.sin(t)));
            }
            mb.reset().alpha(palette.night ? 0.85 : 0.35).flags(Poly.NIGHT_GLOW | Poly.TRANSLUCENT | Poly.NO_EDGE | Poly.GLASS);
            mb.poly(fan, palette.night ? 0xF6E6C4 : 0xA9CCD8, 0, null);
            double chord = span * Math.cos(tStart);
            mb.reset().flags(Poly.LIT);
            mb.trackBox(track, se - 0.3, se + 0.3, -chord, chord, PH + 5.25, PH + 5.65, 0xB9BFC3, 0xB9BFC3, 0, true);
            for (int i = 1; i < 6; i++) {
                double t = tStart + (Math.PI - 2 * tStart) * i / 6;
                double lx = -span * Math.cos(t);
                double top = PH + 1.1 + rise * Math.sin(t);
                mb.trackBox(track, se - 0.12, se + 0.12, lx - 0.06, lx + 0.06, PH + 5.6, top, 0x9AA1A6, 0x9AA1A6, 0, false);
            }
        }
        // Columns, benches and lights.
        for (double s = a + 7; s < b; s += 14) {
            for (int side = -1; side <= 1; side += 2) {
                mb.reset().lod(450).flags(Poly.LIT);
                mb.trackBox(track, s - 0.3, s + 0.3, side * 8.6 - 0.3, side * 8.6 + 0.3, PH, PH + 9.3, 0xE6E3DD, 0xE6E3DD, 0, false);
                mb.reset().lod(120).flags(Poly.METAL);
                mb.trackBox(track,s+3,s+5.4,side*10.2-.07,side*10.2+.07,PH+.52,PH+.87,0x91A1A5,0xB3BEC0,0,true);
                for(double leg:new double[]{s+3.28,s+5.12}) mb.trackBox(track,leg-.07,leg+.07,side*10.2-.20,side*10.2+.20,PH,PH+.41,0x555F62,0x6E7B7E,0,false);
                mb.trackBox(track, s + 3, s + 5.4, side * 10.2 - 0.3, side * 10.2 + 0.3, PH+.38, PH + 0.48, 0x8F969B, 0xA3AAAF, 0, false);
                mb.reset().flags(Poly.NIGHT_GLOW).lod(450);
                mb.trackBox(track, s - 5, s + 5, side * 5.8 - 0.15, side * 5.8 + 0.15, PH + 8.4, PH + 8.55, 0xFFF3D6, 0xFFF3D6, 0, true);
                stationLights.add(track.point(s, side * 5.8, PH + 8.2));
            }
        }
        // Box concourse beneath the platform and transverse frames below the shell.
        for(double q=a;q<b;q+=12) {
            double end=Math.min(b,q+12);
            mb.reset().flags(Poly.GLASS).alpha(.85);
            for(int side:new int[]{-1,1}) {
                double lat=side*(STATION_DECK-1);
                mb.quad(track.point(q,lat,-4.5),track.point(end,lat,-4.5),track.point(end,lat,-1.9),track.point(q,lat,-1.9),0x547782,0,null);
                mb.reset().flags(Poly.METAL);
                mb.trackBox(track,q,q+.17,lat-.09,lat+.09,-4.5,-1.8,0xA5ABA7,0xB5B9B2,0,false);
                mb.flags(Poly.GLASS).alpha(.85);
            }
            mb.reset().flags(Poly.CONCRETE);
            mb.trackBox(track,q,end,-STATION_DECK+1,STATION_DECK-1,-4.85,-4.5,0xA6A49A,0xC5BFB2,0,true);
        }
        // Stop marker board on the right-hand platform.
        double stop = st.stopPosition();
        mb.reset();
        mb.trackBox(track, stop - 0.08, stop + 0.08, edge + 0.55, edge + 0.7, PH, PH + 2.4, 0x2A2E33, 0x2A2E33, 0, false);
        mb.trackBox(track, stop - 0.45, stop + 0.45, edge + 0.5, edge + 0.75, PH + 2.0, PH + 2.9, 0xF2C230, 0xF2C230, 0, false);
        mb.reset().bias(0.5);
        mb.trackStrip(track, stop - 0.12, stop + 0.12, edge, edge + 1.4, PH + 0.02, 0xFFFFFF, Poly.NO_EDGE);
        // Concourse block underneath and the starting signal posts.

        mb.reset();
        for(double q:new double[]{a+25,b-25}) {
            mb.groundBox(track,q-4,q+4,-3.3,3.3,0,track.deckHeight(q)-4.7,0xB1AA9A,0xC6BBA4,Poly.CONCRETE);
            mb.groundBox(track,q-2,q+2,10,29,4.0,6.2,0x69828C,0xBDC6C6,Poly.GLASS);
        }
        mb.groundBox(track, a + 20, a + 40, 24, 38, 0, 7, 0xD9CDB6, 0xCDB98F, Poly.WINDOWS);
        mb.groundBox(track, b - 40, b - 20, 24, 38, 0, 7, 0xD9CDB6, 0xCDB98F, Poly.WINDOWS);
        double portal=b+24;
        mb.reset().flags(Poly.METAL).lod(600);
        for(int side:new int[]{-1,1}) {
            mb.trackBox(track,portal-.16,portal+.16,side*5.03-.1,side*5.03+.1,0,5.8,0x868F91,0xB3BABC,0,false);
        }
        mb.trackBox(track,portal-.19,portal+.19,-5.2,5.2,5.68,5.88,0x8C9597,0xB6C0BF,0,true);
        mb.reset();
        double sig = b + 14;
        mb.trackBox(track, sig - 0.12, sig + 0.12, 4.0, 4.25, 0, 4.1, 0x3A3F44, 0x3A3F44, 0, false);
        mb.trackBox(track, sig - 0.2, sig + 0.2, 3.75, 4.45, 3.2, 4.4, 0x15191C, 0x15191C, 0, false);
        double sigO = a - 14;
        mb.trackBox(track, sigO - 0.12, sigO + 0.12, -4.25, -4.0, 0, 4.1, 0x3A3F44, 0x3A3F44, 0, false);
        mb.trackBox(track, sigO - 0.2, sigO + 0.2, -4.45, -3.75, 3.2, 4.4, 0x15191C, 0x15191C, 0, false);
        // Palms by the entrances.
        for (int i = 0; i < 6; i++) palm(mb, track.groundPoint(a + 10 + i * 16, 42 + (i % 2) * 4, 0), index * 100 + i);
        mesh.finish();
        objects.add(new StationObject(mesh, index));

        // People waiting.
        Random rnd = new Random(500 + index);
        int[] clothes = { 0xF4F4F0, 0xF4F4F0, 0x1C1C1E, 0x2B3A55, 0x6E2A2A, 0x3D5A40, 0xC9B79C, 0x4A4A55, 0x8A5A9E, 0xD08A3A };
        int[] skins = { 0xC69C7A, 0x8D5E3C, 0xE0BB9A, 0x6B4429, 0xD3A684 };
        for (int i = 0; i < 70; i++) {
            Figure f = new Figure();
            f.station = index;
            f.rightSide = i < 50;
            f.order = i;
            f.lat = (f.rightSide ? 1 : -1) * (edge + 1.3 + rnd.nextDouble() * 5.5);
            int gate=i%15, car=gate/3, door=gate%3;
            double doorOffset=car*Vehicle.CAR_LENGTH+.35+Vehicle.CAR_LENGTH*(.2+door*.3);
            f.s=f.rightSide ? st.stopPosition()-doorOffset : st.platformStart()+Station.PLATFORM_OVERHANG+doorOffset;
            int rank=(49-i)/15;
            if(f.rightSide) f.lat=edge+1.2+rank*.76+rnd.nextDouble()*.22;
            f.clothes = clothes[rnd.nextInt(clothes.length)];
            f.skin = skins[rnd.nextInt(skins.length)];
            f.height = 1.55 + rnd.nextDouble() * 0.3;
            figures.add(f);
        }
    }

    private Vec3 shell(double s,double theta,double scale,double start,double end) {
        double along=Math.max(0,Math.min(1,(s-start)/(end-start)));
        double shoulder=Math.sin(Math.PI*along);
        double width=(STATION_DECK-.2)*(1+.085*shoulder);
        double height=10.5+3.4*shoulder;
        double tip=5.8*Math.pow(2*along-1,5)*Math.sin(theta)*Math.sin(theta);
        return track.point(s+tip,-width*Math.cos(theta)*scale,Route.PLATFORM_HEIGHT+1.1+height*Math.sin(theta)*scale);
    }

    private static double[] pv(Vec3 v) { return new double[] { v.x, v.y, v.z }; }

    /** Glass screens along the platform edge with openings that line up with the train doors. */
    private void platformScreenDoors(MeshBuilder mb, Station st, int side) {
        double PH = Route.PLATFORM_HEIGHT;
        double lat = side * (Route.PLAYER_TRACK + Route.PLATFORM_EDGE + 0.12);
        List<double[]> gaps = new ArrayList<>();
        for (int i = 0; i < Vehicle.CARS; i++) {
            for (int d = 0; d < 3; d++) {
                double off = i * Vehicle.CAR_LENGTH + 0.35 + Vehicle.CAR_LENGTH * (0.2 + d * 0.3);
                double c = side > 0 ? st.stopPosition() - off : st.platformStart() + Station.PLATFORM_OVERHANG + off;
                gaps.add(new double[] { c - 0.8, c + 0.8 });
            }
        }
        gaps.sort((p, q) -> Double.compare(p[0], q[0]));
        double cursor = st.platformStart() + 1;
        List<double[]> panels = new ArrayList<>();
        for (double[] g : gaps) {
            if (g[0] > cursor + 0.2) panels.add(new double[] { cursor, g[0] });
            cursor = g[1];
        }
        if (st.platformEnd() - 1 > cursor) panels.add(new double[] { cursor, st.platformEnd() - 1 });
        for (double[] p : panels) {
            mb.reset().alpha(0.26).flags(Poly.GLASS | Poly.TRANSLUCENT | Poly.NO_EDGE).lod(320);
            mb.quad(track.point(p[0], lat, PH), track.point(p[1], lat, PH), track.point(p[1], lat, PH + 2.35), track.point(p[0], lat, PH + 2.35), 0x9FC3CC, 0, null);
            mb.reset().lod(320).flags(Poly.LIT);
            for (double e : new double[] { p[0], p[1] }) {
                mb.trackBox(track, e - 0.07, e + 0.07, lat - 0.09, lat + 0.09, PH, PH + 2.35, 0xC3C8CC, 0xC3C8CC, 0, false);
            }
        }
        // Header over the whole screen line: stainless, the blue information band, stainless.
        for (double s0 = st.platformStart() + 1; s0 < st.platformEnd() - 1; s0 += 20) {
            double s1 = Math.min(st.platformEnd() - 1, s0 + 20);
            mb.reset().lod(500).flags(Poly.LIT);
            mb.trackBox(track, s0, s1, lat - 0.12, lat + 0.12, PH + 2.35, PH + 2.52, 0xC6CBCF, 0xC6CBCF, 0, false);
            mb.trackBox(track, s0, s1, lat - 0.1, lat + 0.1, PH + 2.52, PH + 2.95, 0x18307A, 0x18307A, 0, true);
            mb.trackBox(track, s0, s1, lat - 0.12, lat + 0.12, PH + 2.95, PH + 3.12, 0xC6CBCF, 0xC6CBCF, 0, false);
        }
    }

    /** Sliding leaves of the screen doors; they open together with the train doors. */
    private void drawScreenDoorLeaves(Renderer3D r, Station st, int side, double progress) {
        double PH = Route.PLATFORM_HEIGHT;
        double lat = side * (Route.PLAYER_TRACK + Route.PLATFORM_EDGE + 0.1);
        int slot=(side>0 ? 2 : 0)+(progress==1 ? 1 : 0);
        @SuppressWarnings("unchecked")
        List<Poly>[] cache=stationaryLeaves.computeIfAbsent(st,key->(List<Poly>[])new List<?>[4]);
        boolean fixed=progress==0 || progress==1;
        if(fixed && cache[slot]!=null) { r.submitAll(cache[slot]); return; }
        List<Poly> polys = new ArrayList<>();
        MeshBuilder mb = new MeshBuilder(polys);
        for (int i = 0; i < Vehicle.CARS; i++) {
            for (int d = 0; d < 3; d++) {
                double off = i * Vehicle.CAR_LENGTH + 0.35 + Vehicle.CAR_LENGTH * (0.2 + d * 0.3);
                double c = side > 0 ? st.stopPosition() - off : st.platformStart() + Station.PLATFORM_OVERHANG + off;
                double slide = 0.78 * progress;
                for (int leaf = -1; leaf <= 1; leaf += 2) {
                    double inner = c + leaf * slide, outer = c + leaf * (0.8 + slide);
                    double lo = Math.min(inner, outer), hi = Math.max(inner, outer);
                    mb.reset().alpha(0.32).flags(Poly.GLASS | Poly.TRANSLUCENT | Poly.NO_EDGE);
                    mb.quad(track.point(lo, lat, PH + 0.05), track.point(hi, lat, PH + 0.05), track.point(hi, lat, PH + 2.3),
                            track.point(lo, lat, PH + 2.3), 0xA8CAD2, 0, null);
                    mb.reset().flags(Poly.LIT);
                    int status=progress>=.99 ? 0x4CF6A4 : (progress>.01 ? 0xFFC052 : 0xE85D56);
                    mb.flags(Poly.EMISSIVE);
                    mb.trackBox(track,lo,hi,lat-.055,lat+.055,PH+2.13,PH+2.164,status,status,0,false);
                    mb.flags(Poly.LIT);
                    double edgeS = leaf < 0 ? lo : hi;
                    mb.trackBox(track, edgeS - 0.035, edgeS + 0.035, lat - 0.04, lat + 0.04, PH + 0.05, PH + 2.3, 0xD0D4D8, 0xD0D4D8, 0, false);
                    mb.trackBox(track, lo, hi, lat - 0.04, lat + 0.04, PH + 2.22, PH + 2.3, 0xD0D4D8, 0xD0D4D8, 0, false);
                }
            }
        }
        if(fixed) cache[slot]=polys;
        r.submitAll(polys);
    }

    /** Wraps a station mesh so labels (name boards, STOP) are drawn with it. */
    private final class StationObject extends WorldObject {
        private final StaticMesh mesh;
        private final int index;

        StationObject(StaticMesh mesh, int index) {
            this.mesh = mesh; this.index = index;
            setBounds(mesh.cx, mesh.cy, mesh.cz, mesh.radius);
        }

        @Override
        protected void render(Renderer3D r, SceneState state) {
            mesh.render(r, state);
            Station st = route.station(index);
            Color fg = Color.WHITE, bg = new Color(12, 31, 47, 243);
            double PH = Route.PLATFORM_HEIGHT;
            for (double s = st.platformStart() + 20; s < st.platformEnd(); s += 40) {
                for (int side = -1; side <= 1; side += 2) {
                    Vec3 p = track.point(s, side * 6.6, PH + 4.4);
                    r.label(p.x,p.y,p.z,st.name(),.39,fg,bg,180);
                    if(state.session!=null && side>0) {
                        DriveSession service=state.session;
                        String line=index==service.targetIndex() && service.train().isStopped() && Math.abs(service.stopError())<5
                                ? "AT PLATFORM" : "RED LINE";
                        r.label(p.x,p.y-.45,p.z,line+"  /  "+route.station(service.toIndex()).name(),.22,new Color(255,207,117),bg,65);
                    }
                }
            }
            double edge = Route.PLAYER_TRACK + Route.PLATFORM_EDGE;
            // Destination text on the blue band above the screen doors.
            for (double s = st.platformStart() + 12; s < st.platformEnd(); s += 30) {
                Vec3 p = track.point(s, edge + 0.0, PH + 2.74);
                r.label(p.x, p.y, p.z, "Red Line  \u2192  Expo 2020", 0.2, fg, null, 70);
                Vec3 q = track.point(s, -edge, PH + 2.74);
                r.label(q.x, q.y, q.z, "Red Line  \u2192  Centrepoint", 0.2, fg, null, 70);
            }
            Vec3 stop = track.point(st.stopPosition(), edge + 0.62, PH + 2.45);
            r.label(stop.x, stop.y, stop.z, "STOP", 0.42, new Color(20, 20, 20), null, 220);
        }
    }

    // ------------------------------------------------------------------ city

    private void buildLandmarks() {
        int wtc = indexOf("World Trade"), et = indexOf("Emirates Towers"), bk = indexOf("Burj Khalifa"), moe = indexOf("Mall of the");
        if (wtc >= 0) {
            double s = route.station(wtc).stopPosition() + 140;
            Vec3 p = track.groundPoint(s, 75, 0);
            addLandmark(new TradeCentreTower(p.x, p.z, track.heading(s)), 60);
        }
        if (et >= 0) {
            double s = route.station(et).stopPosition() + 170;
            Vec3 p1 = track.groundPoint(s, -112, 0), p2 = track.groundPoint(s + 85, -150, 0);
            EmiratesTowers towers = new EmiratesTowers(p1.x, p1.z, p2.x, p2.z, track.heading(s));
            addLandmark(towers, 95);
            viewCorridor(towers, route.station(et).stopPosition() - 600, route.station(et).stopPosition() + 40);
            exclusions.add(new double[] { p2.x, p2.z, 60 });
        }
        if (bk >= 0) {
            double s = route.station(bk).stopPosition() + 420;
            Vec3 p = track.groundPoint(s, -760, 0);
            BurjKhalifa burj = new BurjKhalifa(p.x, p.z, track.heading(s) + 0.3);
            addLandmark(burj, 160);
            beacons.add(new Vec3(p.x, 830, p.z));
            beacons.add(new Vec3(p.x, 600, p.z));
            viewCorridor(burj, route.station(bk).stopPosition() - 1100, route.station(bk).stopPosition() + 300);
            Vec3 mall = track.groundPoint(s - 260, -560, 0);
            GlassTower dubaiMall = new GlassTower(mall.x, mall.z, track.heading(s), 260, 170, 34, 0xD6C7A8, 9);
            dubaiMall.build();
            objects.add(dubaiMall);
            exclusions.add(new double[] { mall.x, mall.z, 170 });
        }
        if (moe >= 0) {
            double s = route.station(moe).stopPosition() + 120;
            Vec3 p = track.groundPoint(s, 175, 0);
            SkiMall mall = new SkiMall(p.x, p.z, track.heading(s));
            addLandmark(mall, 260);
            viewCorridor(mall, route.station(moe).stopPosition() - 700, route.station(moe).stopPosition());
        }
    }

    private void addLandmark(Building b, double clearRadius) {
        b.build();
        objects.add(b);
        exclusions.add(new double[] { b.x(), b.z(), clearRadius });
    }

    /** Keeps sight lines open from a stretch of the line to a landmark. */
    private void viewCorridor(Building b, double s0, double s1) {
        for (double s = s0; s <= s1; s += 60) {
            Vec3 p = track.point(s, Route.PLAYER_TRACK, 3);
            corridors.add(new double[] { p.x, p.z, b.x(), b.z() });
        }
    }

    private boolean inCorridor(double x, double z, double r) {
        for (double[] c : corridors) {
            double dx = c[2] - c[0], dz = c[3] - c[1];
            double t = Math.max(0, Math.min(1, ((x - c[0]) * dx + (z - c[1]) * dz) / (dx * dx + dz * dz)));
            double px = c[0] + dx * t - x, pz = c[1] + dz * t - z;
            if (t > 0.04 && t < 0.9 && px * px + pz * pz < (r + 10) * (r + 10)) return true;
        }
        return false;
    }

    private boolean excluded(double x, double z, double r) {
        for (double[] e : exclusions) {
            double dx = x - e[0], dz = z - e[1];
            if (dx * dx + dz * dz < (e[2] + r) * (e[2] + r)) return true;
        }
        return false;
    }

    private double tallness(double s) {
        int wtc = Math.max(0, indexOf("World Trade")), bb = Math.max(0, indexOf("Business Bay"));
        double a = route.station(wtc).stopPosition() - 400, b = route.station(bb).stopPosition() + 500;
        if (s > a && s < b) return 1.0;
        double d = s < a ? a - s : s - b;
        return Math.max(0.45, 1 - d / 2500);
    }

    private static final int[] GLASS = { 0x5E8FA8, 0x4E7790, 0x7FA6B5, 0x3F6A78, 0x8C9BA6, 0x9C8A6C, 0x6C8FB0, 0x557F84,
            0xA4B2BC, 0x2F4F68, 0x46646E, 0x7C93A0, 0x5D6F7C, 0xB09A74, 0x3E5E7A };
    private static final int[] STONE = { 0xD8C3A0, 0xE2D5BF, 0xCBB08A, 0xEFE6D8, 0xD4C7B0, 0xBFA886, 0xE9E4DA, 0xC9B79A };

    private void buildCity() {
        Random rnd = new Random(2026);
        double end = track.length() + 500;
        for (int row = 0; row < 2; row++) {
            for (int side = -1; side <= 1; side += 2) {
                double s = -500 + rnd.nextDouble() * 30;
                while (s < end) {
                    double w = 18 + rnd.nextDouble() * 30, d = 18 + rnd.nextDouble() * 24;
                    double t = tallness(s);
                    double h;
                    if (row == 0) h = 30 + Math.pow(rnd.nextDouble(), 1.6) * 250 * t;
                    else h = 60 + Math.pow(rnd.nextDouble(), 1.3) * 300 * t;
                    double lat;
                    if (side > 0) lat = (row == 0 ? 32 : 120) + d / 2 + rnd.nextDouble() * (row == 0 ? 25 : 120);
                    else lat = -((row == 0 ? 74 : 160) + d / 2 + rnd.nextDouble() * (row == 0 ? 25 : 130));
                    double sc = s + w / 2;
                    boolean canal = Math.abs(sc - canalS) < 50;
                    boolean nearStation = side > 0 && row == 0 && inStation(sc, 10) && lat < 60;
                    Vec3 p = track.groundPoint(sc, lat, 0);
                    boolean blocksView = h > 35 && inCorridor(p.x, p.z, Math.max(w, d) * 0.7);
                    if (blocksView) h = 25 + rnd.nextDouble() * 10; // keep low buildings in the sight line
                    if (!canal && !nearStation && !excluded(p.x, p.z, Math.max(w, d) * 0.7)) {
                        objects.add(makeBuilding(rnd, p.x, p.z, track.heading(sc), w, d, h));
                        if (h > 150) beacons.add(new Vec3(p.x, h + 3, p.z));
                    }
                    s += w + (row == 0 ? 8 + rnd.nextDouble() * 26 : 25 + rnd.nextDouble() * 70);
                }
            }
        }
    }

    private Building makeBuilding(Random rnd, double x, double z, double heading, double w, double d, double h) {
        int glass = GLASS[rnd.nextInt(GLASS.length)], stone = STONE[rnd.nextInt(STONE.length)];
        int seed = rnd.nextInt(1 << 20);
        double roll = rnd.nextDouble();
        Building b;
        if (h < 70 && roll < 0.55) b = new ResidentialBlock(x, z, heading, w, d, h, stone, seed);
        else if (roll < 0.22) b = new GlassTower(x, z, heading, w, d, h, glass, seed);
        else if (roll < 0.36) b = new PodiumTower(x, z, heading, w * 1.2, d * 1.2, h, glass, stone, seed);
        else if (roll < 0.50) b = new ChamferTower(x, z, heading, w, d, h, glass, h > 150 && rnd.nextInt(3) == 0, seed);
        else if (roll < 0.60 && h > 140) b = new CrownTower(x, z, heading, w, d, h, rnd.nextBoolean() ? glass : stone, rnd.nextBoolean() ? 4 : 8, seed);
        else if (roll < 0.63 && h > 170) b = new TwistedTower(x, z, heading, Math.min(w, d) * 1.2, h, glass, seed);
        else if (roll < 0.76) b = new SteppedTower(x, z, heading, w, d, h, glass, seed);
        else if (roll < 0.84) b = new RoundTower(x, z, heading, Math.min(w, d) * 1.1, h, glass, seed);
        else if (roll < 0.92) b = new ResidentialBlock(x, z, heading, w, d, Math.min(h, 120), stone, seed);
        else b = new GlassTower(x, z, heading, w, d, h, stone, seed);
        return b.build();
    }

    // ------------------------------------------------------------------ per frame

    public Traffic traffic() { return traffic; }
    public Route route() { return route; }
    public Palette palette() { return palette; }

    public int staticPolyCount() {
        int n = 0;
        for (WorldObject o : objects) if (o instanceof StaticMesh) n += ((StaticMesh) o).polyCount();
        return n;
    }

    public void update(double dt, double focusS) { traffic.update(dt, focusS); }

    public void render(Renderer3D r, SceneState state) {
        r.setShadows(shadows);
        for (WorldObject o : objects) o.draw(r, state);
        boolean night = palette.night;
        traffic.draw(r, night);
        if (night) {
            Color lamp = palette.lamp;
            Color pool = new Color(255, 150, 60);
            for (Vec3 l : lamps) {
                double d = r.distanceTo(l.x, l.y, l.z);
                if (d < 1400) r.glow(l.x, l.y, l.z, 3.2, lamp, 0.9);
                if (d < 500) r.glow(l.x, 0.3, l.z, 9, pool, 0.22);
            }
            for (Vec3 l : stationLights) {
                if (r.distanceTo(l.x, l.y, l.z) < 1600) r.glow(l.x, l.y, l.z, 3.5, new Color(255, 244, 215), 0.7);
            }
            Color red = new Color(255, 40, 30);
            for (int i = 0; i < beacons.size(); i++) {
                Vec3 b = beacons.get(i);
                double phase = (state.time * 0.8 + i * 0.37) % 1.0;
                if (phase < 0.45) r.glow(b.x, b.y, b.z, 2.6, red, 0.95);
            }
        }
        DriveSession session = state.session;
        if (session == null) return;
        drawSignals(r, session);
        if(night) headlights(r,session.train());
        for (int i = 0; i < route.stationCount(); i++) {
            Station st = route.station(i);
            Vec3 c = track.point(st.stopPosition() - 50, 0, 3);
            if (r.distanceTo(c.x, c.y, c.z) > 260 || !r.visible(c.x, c.y, c.z, 60, 300)) continue;
            Train pt = session.train();
            boolean here = i == session.targetIndex() && Math.abs(pt.front() - st.stopPosition()) < 5;
            drawScreenDoorLeaves(r, st, 1, here ? pt.doors().progress() : 0);
            double other = 0;
            for (ServiceTrain s2 : session.serviceTrains()) {
                if (s2.isDwelling() && Math.abs(s2.front() - (st.platformStart() + Station.PLATFORM_OVERHANG)) < 5) other = 1;
            }
            drawScreenDoorLeaves(r, st, -1, other);
        }
        drawFigures(r, session, state);
        for (ServiceTrain s : session.serviceTrains()) {
            TrainModel.draw(r, track, s, s.isDwelling() ? 1 : 0, TrainModel.platformSide(s), night);
        }
        if (!state.hidePlayerTrain) {
            Train t = session.train();
            TrainModel.draw(r, track, t, t.doors().progress(), TrainModel.platformSide(t),night,route.station(session.toIndex()).name().toUpperCase(java.util.Locale.ROOT));
        }
    }

    private void headlights(Renderer3D r,Train train) {
        Vec3 origin=track.point(train.front(),Route.PLAYER_TRACK,1.6);
        if(r.distanceTo(origin.x,origin.y,origin.z)>270) return;
        MeshBuilder beam=new MeshBuilder().flags(Poly.EMISSIVE);
        for(int i=0;i<14;i++) {
            double s=train.front()+2+i*3.5;
            double strength=.115*(1-i/14.)*Math.min(1,(i+1)/3.);
            for(int pass=0;pass<3;pass++) {
                double width=(1.2+i*.16)*(1-pass*.18);
                beam.alpha(strength*(.28+.12*pass));
                beam.trackStrip(track,s,s+3.5,Route.PLAYER_TRACK-width,Route.PLAYER_TRACK+width,.36+pass*.003,0xF5E8CB,0);
            }
        }
        r.submitAll(beam.polys());
    }

    private void drawSignals(Renderer3D r, DriveSession session) {
        Color red = new Color(255, 45, 40), green = new Color(60, 255, 140);
        for (int i = 0; i < route.stationCount(); i++) {
            Station st = route.station(i);
            double sig = st.platformEnd() + 14;
            boolean isCurrent = i == session.stationIndex();
            boolean green1 = isCurrent ? session.signalGreen() : i < session.stationIndex();
            if (i > session.stationIndex()) green1 = false;
            Vec3 p = track.point(sig - 0.22, 4.1, 3.75);
            if (r.distanceTo(p.x, p.y, p.z) < 1500) r.glow(p.x, p.y, p.z, 0.32, green1 ? green : red, 1.0);
            Vec3 q = track.point(st.platformStart() - 14 + 0.22, -4.1, 3.75);
            if (r.distanceTo(q.x, q.y, q.z) < 1500) r.glow(q.x, q.y, q.z, 0.32, green, 1.0);
        }
        // Speed limit boards at the start and end of each restriction.
        Color fg = new Color(20, 20, 20), bg = new Color(250, 250, 250, 240);
        for (SpeedZone z : route.zones()) {
            Vec3 p = track.point(z.from() - 8, DECK + 0.4, 2.2);
            r.label(p.x, p.y, p.z, String.valueOf((int) z.limitKmh()), 0.5, fg, bg, 380);
            Vec3 e = track.point(z.to() + 2, DECK + 0.4, 2.2);
            r.label(e.x, e.y, e.z, String.valueOf((int) route.limitKmh(z.to() + 3)), 0.42, new Color(20, 90, 40), bg, 300);
        }
    }

    private void drawFigures(Renderer3D r, DriveSession session, SceneState state) {
        List<Poly> polys = new ArrayList<>();
        MeshBuilder mb = new MeshBuilder(polys);
        int current=session.stationIndex();
        double now=session.elapsed();
        if(crowdStop!=current || now<lastCrowdTime) {
            crowdStop=current; initialBoard=session.boardingLeft(); initialOff=session.alightingLeft();

        }
        lastCrowdTime=now;
        // Exchange progress is continuous. The public remaining counts are rounded up.
        double left=(initialBoard+initialOff)*(1-session.exchangeProgress());
        double boardVisual=Math.min(initialBoard,left);
        double offVisual=Math.max(0,left-initialBoard);
        double edge=Route.PLAYER_TRACK+Route.PLATFORM_EDGE;
        boolean docked=session.train().isStopped() && session.train().doors().isOpen()
                && Math.abs(session.train().front()-route.station(current).stopPosition())<5;
        for(Figure f:figures) {
            boolean exchanging=f.rightSide && current==f.station && docked;
            double remaining=exchanging ? boardVisual/Math.max(2,initialBoard/50.) : session.waitingAt(f.station)*.5;
            int index=f.rightSide?f.order:f.order-50;
            if(index>=(f.rightSide ? Math.min(50,remaining) : 8+(f.station*5)%12)) continue;
            double depthInQueue=Math.min(12,Math.min(50,initialBoard*.5)-index);
            double travel=exchanging && offVisual<=.01 && depthInQueue>0
                    ? 1-metro.math.MathUtil.smoothstep(0,depthInQueue,remaining-index) : 0;
            double lat=f.lat+(Route.PLAYER_TRACK+.35-f.lat)*travel;
            double stationS=f.s+(f.rightSide ? -.49 : .35)*(1-travel);
            Vec3 base=track.point(stationS,lat,Route.PLATFORM_HEIGHT);
            if(!r.visible(base.x,base.y+.85,base.z,1.2,95)) continue;
            double d=r.distanceTo(base.x,base.y+.85,base.z);
            if(state.onFoot && d<1.5) continue;
            if(d>62) {
                mb.flags(Poly.LIT);
                mb.prism(base.x,base.z,base.y,base.y+f.height*.84,.16,.19,5,0,f.clothes,f.clothes,0,false);
                mb.prism(base.x,base.z,base.y+f.height*.84,base.y+f.height,.1,.09,5,0,f.skin,0x332F2C,0,true);
                mb.reset();
                continue;
            }
            double motion=4*travel*(1-travel);
            double yaw=track.heading(stationS)+(f.rightSide ? -Math.PI/2 : Math.PI/2)+.13*Math.sin(f.order*1.8)*(1-motion);
            if(d>30 && travel==0) {
                if(f.idleLod==null) {
                    f.idleLod=new ArrayList<>();
                    PassengerModel.draw(new MeshBuilder(f.idleLod),base,yaw,f.height,f.order,0,f.clothes,f.skin,f.order,false);
                }
                r.submitAll(f.idleLod);
                continue;
            }
            PassengerModel.draw(mb,base,yaw,f.height,state.time*1.15+travel*16+f.order,motion,
                    f.clothes,f.skin,f.order,d<29);
        }
        if(docked && initialOff>0) for(int i=0;i<Math.min(24,initialOff);i++) {
            // Each visible alighter follows an individual door and clears the boarding queue.
            double elapsedOff=(initialOff-offVisual)/metro.sim.PassengerPlan.ALIGHT_RATE;
            double elapsedBoard=(initialBoard-boardVisual)/metro.sim.PassengerPlan.BOARD_RATE;
            double progress=(elapsedOff+elapsedBoard-i/metro.sim.PassengerPlan.ALIGHT_RATE)/2.15;
            if(progress<=0 || progress>=1) continue;
            int door=i%15;
            double off=(door/3)*Vehicle.CAR_LENGTH+.35+Vehicle.CAR_LENGTH*(.2+(door%3)*.3);
            double t=metro.math.MathUtil.smoothstep(0,1,progress);
            double stationS=route.station(current).stopPosition()-off+.7*t;
            Vec3 base=track.point(stationS,Route.PLAYER_TRACK+.3+t*(edge+2.2-Route.PLAYER_TRACK),Route.PLATFORM_HEIGHT);
            if(!r.visible(base.x,base.y+.8,base.z,1.2,85)) continue;
            Figure f=figures.get(current*70+i);
            PassengerModel.draw(mb,base,track.heading(stationS)+Math.PI*.47,f.height,progress*16+i,Math.sin(progress*Math.PI),
                    f.clothes,f.skin,i,r.distanceTo(base.x,base.y,base.z)<29);
        }
        r.submitAll(polys);
    }
}
