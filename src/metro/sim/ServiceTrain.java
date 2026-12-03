package metro.sim;

/**
 * Computer-driven train on the opposite track, heading toward lower s.
 * It runs at line speed and calls at every platform for a short dwell.
 */
public final class ServiceTrain extends Vehicle {
    private static final double CRUISE = 72 / 3.6;
    private static final double ACCEL = 0.9;
    private static final double DECEL = 0.85;
    private static final double DWELL = 16;

    private final Route route;
    private int nextStation;
    private double dwellLeft;

    public ServiceTrain(Route route, double front) {
        super(front, -1);
        this.route = route;
        this.speed = CRUISE;
        nextStation = -1;
        for (int i = route.stationCount() - 1; i >= 0; i--) {
            if (stopPoint(i) < front - 5) { nextStation = i; break; }
        }
    }

    /** Opposite trains stop with their front at the far end of the platform (low s side). */
    private double stopPoint(int i) {
        return route.station(i).platformStart() + Station.PLATFORM_OVERHANG;
    }

    @Override public double trackOffset() { return Route.OTHER_TRACK; }
    public boolean isDwelling() { return dwellLeft > 0; }

    @Override
    public void update(double dt) {
        if (dwellLeft > 0) {
            dwellLeft -= dt;
            if (dwellLeft <= 0) nextStation--;
            return;
        }
        double target = CRUISE;
        if (nextStation >= 0) {
            double d = front - stopPoint(nextStation);
            target = Math.min(CRUISE, Math.sqrt(2 * DECEL * Math.max(0, d - 0.5)));
            if (d < 1.0 && speed < 1.0) {
                speed = 0;
                dwellLeft = DWELL;
                return;
            }
        }
        if (speed < target) speed = Math.min(target, speed + ACCEL * dt);
        else speed = Math.max(target, speed - DECEL * 1.3 * dt);
        front -= speed * dt;
    }
}
