package metro.app;

import metro.math.MathUtil;
import metro.math.Vec3;
import metro.render.Camera;
import metro.sim.Route;
import metro.sim.Station;
import metro.sim.TrackGeometry;
import metro.sim.Train;
import metro.sim.Vehicle;

/**
 * Positions the camera for the driving views. Every view can be turned, tilted and zoomed
 * by the player (mouse drag, mouse wheel, or Q/E, Z/X and +/- on the keyboard).
 */
public final class CameraRig {
    public enum Mode {
        CAB("Cab", "1"), CHASE("Chase", "2"), SIDE("Side", "3"), FRONT("Front", "4"),
        DRONE("Drone", "5"), TRACKSIDE("Trackside", "6");
        public final String label, key;
        Mode(String label, String key) { this.label = label; this.key = key; }
    }

    private Mode mode = Mode.CAB;
    // Cab: head turn and tilt. Other views: orbit angle, height angle and distance.
    private double lookYaw, lookPitch;
    private final double[] orbitYaw = new double[Mode.values().length];
    private final double[] orbitPitch = new double[Mode.values().length];
    private final double[] distance = new double[Mode.values().length];
    private final double[] fov = new double[Mode.values().length];
    private double sideS = Double.NaN, sideLat, sideUp;
    private int sideCount;
    private double sway, droneSpin;
    private final CameraMotion motion=new CameraMotion();
    void seed(Camera camera) { motion.seed(camera); }

    public CameraRig() { resetAll(); }

    private void resetAll() { for (Mode m : Mode.values()) resetMode(m); }

    private void resetMode(Mode m) {
        int i = m.ordinal();
        switch (m) {
            case CAB: lookYaw = 0; lookPitch = 0; fov[i] = 76; break;
            case CHASE: orbitYaw[i] = 0.35; orbitPitch[i] = 0.22; distance[i] = 70; fov[i] = 64; break;
            case SIDE: orbitYaw[i] = 0; orbitPitch[i] = 0.08; distance[i] = 18; fov[i] = 70; break;
            case FRONT: orbitYaw[i] = 0.25; orbitPitch[i] = 0.1; distance[i] = 30; fov[i] = 60; break;
            case DRONE: orbitYaw[i] = 0.6; orbitPitch[i] = 0.75; distance[i] = 230; fov[i] = 60; break;
            default: orbitYaw[i] = 0; orbitPitch[i] = 0; distance[i] = 0; fov[i] = 0; break; // 0 = automatic zoom
        }
    }

    public Mode mode() { return mode; }
    public double lookYaw() { return mode == Mode.CAB ? lookYaw : 0; }
    public double lookPitch() { return mode == Mode.CAB ? lookPitch : 0; }
    public void setMode(Mode m) { mode = m; sideS = Double.NaN; }
    public void next() { setMode(Mode.values()[(mode.ordinal() + 1) % Mode.values().length]); }

    /** Back to the default angle and zoom for the current view. */
    public void reset() { resetMode(mode); sideS = Double.NaN; }

    /** Mouse drag (pixels): turn the head in the cab, orbit around the train elsewhere. */
    public void drag(double dx, double dy) {
        turn(dx * 0.005);
        tilt(-dy * 0.004);
    }

    /** Turn left/right (radians). */
    public void turn(double d) {
        int i = mode.ordinal();
        if (mode == Mode.CAB) lookYaw = MathUtil.clamp(lookYaw + d, -1.9, 1.9);
        else orbitYaw[i] += d * 1.2;
    }

    /** Tilt up/down (radians). Positive looks up in the cab, raises the camera elsewhere. */
    public void tilt(double d) {
        int i = mode.ordinal();
        if (mode == Mode.CAB) lookPitch = MathUtil.clamp(lookPitch + d, -0.6, 0.5);
        else if (mode == Mode.DRONE) orbitPitch[i] = MathUtil.clamp(orbitPitch[i] - d, 0.2, 1.45);
        else orbitPitch[i] = MathUtil.clamp(orbitPitch[i] - d, -0.05, 1.3);
    }

    /** Zoom: positive = further away / wider. */
    public void zoom(double amount) {
        int i = mode.ordinal();
        switch (mode) {
            case CAB: fov[i] = MathUtil.clamp(fov[i] * (1 + amount * 0.06), 45, 95); break;
            case TRACKSIDE: fov[i] = MathUtil.clamp((fov[i] == 0 ? 50 : fov[i]) * (1 + amount * 0.08), 20, 90); break;
            case DRONE: distance[i] = MathUtil.clamp(distance[i] * (1 + amount * 0.1), 60, 900); break;
            case SIDE: distance[i] = MathUtil.clamp(distance[i] * (1 + amount * 0.1), 6, 120); break;
            default: distance[i] = MathUtil.clamp(distance[i] * (1 + amount * 0.1), 12, 300); break;
        }
    }

    /** Old name kept for the keyboard arrows. */
    public void look(double dyaw) { turn(dyaw); }

    public void apply(Camera cam, Route route, Train train, double time, double dt) {
        TrackGeometry tr = route.track();
        double f = train.front();
        boolean relocate=false;
        cam.roll=0;
        int i = mode.ordinal();
        switch (mode) {
            case CAB: {
                double v = train.speed();
                double bob = Math.sin(time * 9.0) * 0.012 * Math.min(1, v / 15) + Math.sin(time * 23) * 0.004 * Math.min(1, v / 20);
                sway += (tr.curvature(f) * v * v * 2.0 - sway) * Math.min(1, dt * 2);
                Vec3 p = tr.point(f - 1.05, Route.PLAYER_TRACK + MathUtil.clamp(sway, -0.08, 0.08), 2.95 + bob);
                double pitch = -0.035 + lookPitch - train.acceleration() * 0.004;
                cam.set(p.x, p.y, p.z, tr.heading(f) + lookYaw, pitch);
                cam.hfovDeg=fov[i]+Math.min(2.8,v*.1);
                cam.roll=MathUtil.clamp(-tr.curvature(f)*v*v*.011,-.024,.024);
                break;
            }
            case CHASE:
                orbit(cam, route, tr.point(f - 22, Route.PLAYER_TRACK, 2.6), tr.heading(f - 22) + Math.PI, i, f);
                break;
            case SIDE:
                // Beside the leading car, looking at its side; drag swings the camera round.
                orbit(cam, route, tr.point(f - 12, Route.PLAYER_TRACK, 2.3), tr.heading(f - 12) + Math.PI / 2, i, f);
                break;
            case FRONT:
                // Ahead of the train, looking back at the nose as it comes towards you.
                orbit(cam, route, tr.point(f - 4, Route.PLAYER_TRACK, 2.4), tr.heading(f), i, f);
                break;
            case DRONE: {
                droneSpin += dt * 0.04;
                double saved = orbitYaw[i];
                orbitYaw[i] = saved + droneSpin;
                orbit(cam, route, tr.point(f - Vehicle.TRAIN_LENGTH / 2, Route.PLAYER_TRACK, 2), tr.heading(f) + Math.PI, i, f);
                orbitYaw[i] = saved;
                break;
            }
            default: {
                if (Double.isNaN(sideS) || f - sideS > 70) {
                    relocate=true;
                    sideCount++;
                    sideS = f + 170 + train.speed() * 3;
                    boolean ground = sideCount % 2 == 0;
                    sideLat = ground ? -22 : 9.5;
                    sideUp = ground ? 1.7 : 3.2;
                }
                Vec3 p = sideLat < 0 ? tr.groundPoint(sideS, sideLat, sideUp) : tr.point(sideS, sideLat, sideUp);
                Vec3 target = tr.point(f - 25, Route.PLAYER_TRACK, 2.2);
                double dx = target.x - p.x, dy = target.y - p.y, dz = target.z - p.z;
                cam.set(p.x, p.y, p.z, Math.atan2(dx, dz) + orbitYaw[i] * 0.3, Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)) - orbitPitch[i] * 0.3);
                double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
                cam.hfovDeg = fov[i] > 0 ? fov[i] : MathUtil.clamp(2400 / Math.max(30, dist), 34, 70);
                break;
            }
        }
        motion.follow(cam,route,f,mode,dt,relocate);
    }

    /** Places the camera on a sphere around a target point and looks at it. */
    private void orbit(Camera cam, Route route, Vec3 target, double baseHeading, int i, double front) {
        TrackGeometry tr = route.track();
        double h = baseHeading + orbitYaw[i];
        double horiz = distance[i] * Math.cos(orbitPitch[i]);
        double up = distance[i] * Math.sin(orbitPitch[i]);
        double cx = target.x + Math.sin(h) * horiz, cz = target.z + Math.cos(h) * horiz;
        double cy = target.y + up;
        // Stay under the station roofs and above the ground.
        for (Station st : route.stations()) {
            if (mode != Mode.DRONE && front > st.platformStart() - 30 && front - Vehicle.TRAIN_LENGTH < st.platformEnd() + 30) {
                cy = Math.min(cy, tr.deckHeight(front) + 8.5);
            }
        }
        cy = Math.max(cy, 1.5);
        double dx = target.x - cx, dy = target.y - cy, dz = target.z - cz;
        cam.set(cx, cy, cz, Math.atan2(dx, dz), Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
        cam.hfovDeg = fov[i];
    }
}
