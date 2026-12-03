package metro.sim;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A line: its stations, track geometry and speed restrictions. */
public final class Route {
    /** Player track: metres right of the viaduct centre line. */
    public static final double PLAYER_TRACK = 2.1;
    /** Opposite-direction track. */
    public static final double OTHER_TRACK = -2.1;
    /** Distance from a track centre to the platform edge. */
    public static final double PLATFORM_EDGE = 1.55;
    public static final double PLATFORM_WIDTH = 5.0;
    /** Rail head height above the deck surface. */
    public static final double RAIL_HEIGHT = 0.35;
    /** Platform surface height above the deck surface. */
    public static final double PLATFORM_HEIGHT = 1.4;

    private final String name;
    private final List<Station> stations;
    private final TrackGeometry track;
    private final List<SpeedZone> zones;
    private final double lineSpeedKmh;

    public Route(String name, List<Station> stations, TrackGeometry track, List<SpeedZone> zones, double lineSpeedKmh) {
        this.name = name;
        this.stations = Collections.unmodifiableList(new ArrayList<>(stations));
        this.track = track;
        this.zones = Collections.unmodifiableList(new ArrayList<>(zones));
        this.lineSpeedKmh = lineSpeedKmh;
    }

    public String name() { return name; }
    public List<Station> stations() { return stations; }
    public Station station(int i) { return stations.get(i); }
    public int stationCount() { return stations.size(); }
    public TrackGeometry track() { return track; }
    public List<SpeedZone> zones() { return zones; }
    public double lineSpeedKmh() { return lineSpeedKmh; }

    /** Speed limit (km/h) at a single point of track. */
    public double limitKmh(double s) {
        double limit = lineSpeedKmh;
        for (SpeedZone z : zones) if (z.contains(s)) limit = Math.min(limit, z.limitKmh());
        return limit;
    }

    /** Speed limit for a train occupying [rear, front]: the lowest limit anywhere under it. */
    public double limitKmh(double rear, double front) {
        double lo = Math.min(rear, front), hi = Math.max(rear, front);
        double limit = Math.min(limitKmh(lo), limitKmh(hi));
        for (SpeedZone z : zones) if (z.to() >= lo && z.from() <= hi) limit = Math.min(limit, z.limitKmh());
        return limit;
    }

    /** The next zone starting ahead of s (within range), or null. */
    public SpeedZone nextZone(double s, double range) {
        SpeedZone best = null;
        for (SpeedZone z : zones) {
            if (z.from() > s && z.from() - s <= range && (best == null || z.from() < best.from())) best = z;
        }
        return best;
    }
}
