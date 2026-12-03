package metro.app;

import metro.math.MathUtil;
import metro.math.Vec3;
import metro.render.Camera;
import metro.sim.Route;
import metro.sim.Station;
import metro.sim.TrackGeometry;
import metro.world.World;

import java.awt.event.KeyEvent;

/** First-person walking on the platform before the shift starts. */
public final class Walker {
    private static final double EYE = 1.66;
    private final Station station;
    private final TrackGeometry track;
    private double shownYaw,shownPitch=-.04;
    private double s, lat, yaw, pitch = -0.04, bobPhase, speed;

    public Walker(Route route, Station station) {
        this.station = station;
        this.track = route.track();
        s = station.stopPosition() - 62;
        lat = Route.PLAYER_TRACK + Route.PLATFORM_EDGE + 3.2;
        shownYaw=yaw=-.18;
    }

    private static double edge() { return Route.PLAYER_TRACK + Route.PLATFORM_EDGE; }

    /** Where the driver's door is: just behind the nose of the train on the platform side. */
    public double cabDoorS() { return station.stopPosition() - 2.6; }

    public double distanceToCab() {
        double ds = s - cabDoorS(), dl = lat - (edge() + 0.6);
        return Math.sqrt(ds * ds + dl * dl);
    }

    public boolean canBoard() { return distanceToCab() < 3.2; }

    public void look(double dx, double dy) {
        yaw += dx * 0.005;
        pitch = MathUtil.clamp(pitch - dy * 0.004, -0.9, 0.7);
    }

    public void update(double dt, Input in) {
        double fwd = 0, side = 0;
        if (in.isDown(KeyEvent.VK_W) || in.isDown(KeyEvent.VK_UP)) fwd += 1;
        if (in.isDown(KeyEvent.VK_S) || in.isDown(KeyEvent.VK_DOWN)) fwd -= 1;
        if (in.isDown(KeyEvent.VK_D)) side += 1;
        if (in.isDown(KeyEvent.VK_A)) side -= 1;
        if (in.isDown(KeyEvent.VK_LEFT)) yaw -= dt * 1.6;
        if (in.isDown(KeyEvent.VK_RIGHT)) yaw += dt * 1.6;
        double target = (fwd != 0 || side != 0) ? (in.isDown(KeyEvent.VK_SHIFT) ? 4.6 : 1.9) : 0;
        speed += (target - speed) * Math.min(1, dt * 8);
        double len = Math.sqrt(fwd * fwd + side * side);
        if (len > 0) {
            fwd /= len; side /= len;
            // Movement in track coordinates: yaw 0 looks along +s, positive yaw looks right (+lat).
            double ds = (Math.cos(yaw) * fwd - Math.sin(yaw) * side) * speed * dt;
            double dl = (Math.sin(yaw) * fwd + Math.cos(yaw) * side) * speed * dt;
            s += ds; lat += dl;
            bobPhase += speed * dt * 2.1;
        }
        double gain=-Math.expm1(-22*dt);
        shownYaw+=Math.atan2(Math.sin(yaw-shownYaw),Math.cos(yaw-shownYaw))*gain;
        shownPitch+=(pitch-shownPitch)*gain;
        s = MathUtil.clamp(s, station.platformStart() + 1.0, station.platformEnd() - 0.8);
        lat = MathUtil.clamp(lat, edge() + 0.45, World.PLATFORM_OUTER - 0.45);
    }

    public void apply(Camera cam) {
        double bob = Math.sin(bobPhase * Math.PI) * 0.035 * Math.min(1, speed);
        Vec3 p = track.point(s, lat, Route.PLATFORM_HEIGHT + EYE + bob);
        cam.set(p.x,p.y,p.z,track.heading(s)+shownYaw,shownPitch);
        cam.roll=Math.cos(bobPhase*Math.PI*.5)*.003*Math.min(1,speed);
        cam.hfovDeg = 78;
    }

    /** Eye position, for blending into the cab view when boarding. */
    public Vec3 eye() { return track.point(s, lat, Route.PLATFORM_HEIGHT + EYE); }
    public double yawWorld() { return track.heading(s) + shownYaw; }
    public double pitch() { return shownPitch; }
}
