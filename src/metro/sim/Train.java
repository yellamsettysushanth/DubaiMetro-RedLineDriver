package metro.sim;

import metro.math.MathUtil;

/**
 * The player's train. Physics: notch-based traction and braking, a lag between the
 * handle and the actual acceleration (so jerk is realistic), running resistance and grade.
 */
public final class Train extends Vehicle {
    public static final double MAX_ACCEL = 1.05;       // m/s^2 at low speed, P4
    public static final double BASE_SPEED = 11.0;      // above this, traction falls off (constant power)
    public static final double SERVICE_BRAKE = 1.0;    // m/s^2 at B7
    public static final double EMERGENCY_BRAKE = 1.35; // m/s^2
    public static final double TOP_SPEED = 100 / 3.6;  // traction cuts out here
    public static final double RESPONSE_TIME = 0.42;   // seconds, handle -> acceleration lag

    private final Route route;
    private final MasterController controller = new MasterController();
    private final Doors doors = new Doors();

    private double commandedAccel;
    private double jerk;
    private double acceleration;
    private boolean atpBrake;
    private boolean reverse;
    private boolean tractionInterlock;
    private double odometer;

    public Train(Route route, double front) {
        super(front, 1);
        this.route = route;
    }

    public MasterController controller() { return controller; }
    public Doors doors() { return doors; }
    public double acceleration() { return acceleration; }
    public double commandedAcceleration() { return commandedAccel; }
    public double jerk() { return jerk; }
    public boolean isReverse() { return reverse; }
    public boolean isAtpBraking() { return atpBrake; }
    public double odometer() { return odometer; }
    public boolean isStopped() { return speed < 0.01; }

    /** The leading end in the forward sense, regardless of reverser. */
    @Override public double front() { return front; }
    @Override public double rear() { return front - TRAIN_LENGTH; }
    @Override public double trackOffset() { return Route.PLAYER_TRACK; }

    /** Signed velocity along the line (negative when reversing). */
    public double velocity() { return reverse ? -speed : speed; }

    public void setAtpBrake(boolean on) { atpBrake = on; }
    /** When true (e.g. doors not closed) the traction motors are cut out. */
    public void setTractionInterlock(boolean on) { tractionInterlock = on; }
    public boolean tractionInterlock() { return tractionInterlock; }

    /** Reverser can only be changed at a standstill. Returns true if it changed. */
    public boolean toggleReverser() {
        if (!isStopped()) return false;
        reverse = !reverse;
        return true;
    }

    /** Braking distance (m) from the current speed at a given deceleration. */
    public double brakingDistance(double decel) { return speed * speed / (2 * decel); }

    /** Target acceleration that the handle asks for (before lag, grade and resistance). */
    private double handleAcceleration() {
        if (atpBrake || controller.isEmergency()) return -EMERGENCY_BRAKE;
        if (controller.isBrake()) return -SERVICE_BRAKE * controller.brakeFraction();
        if (controller.isPower() && !tractionInterlock) {
            double fall = speed <= BASE_SPEED ? 1.0 : BASE_SPEED / speed;
            // Motor limit: traction fades out between 90 and 100 km/h.
            fall *= Math.max(0, Math.min(1, (TOP_SPEED - speed) / 2.8));
            return MAX_ACCEL * controller.powerFraction() * fall;
        }
        return 0;
    }

    @Override
    public void update(double dt) {
        if (dt <= 0) return;
        double target = handleAcceleration();
        double previous = commandedAccel;
        double k = 1 - Math.exp(-dt / RESPONSE_TIME);
        // Emergency braking engages faster than service braking.
        if (target <= -EMERGENCY_BRAKE + 1e-9) k = 1 - Math.exp(-dt / 0.18);
        commandedAccel += (target - commandedAccel) * k;
        jerk = (commandedAccel - previous) / dt;

        int dir = reverse ? -1 : 1;
        double gradeAccel = -9.81 * route.track().grade(front - TRAIN_LENGTH / 2) * dir;
        double resistance = speed > 0 ? 0.006 + 0.00011 * speed * speed : 0;

        double net = commandedAccel - resistance + gradeAccel;
        boolean holding = commandedAccel <= 0.02; // brakes or coasting hold a stopped train
        double newSpeed = speed + net * dt;
        if (newSpeed < 0) newSpeed = 0;
        if (speed < 0.01 && holding && net <= 0.0) newSpeed = 0;
        if (speed < 0.01 && commandedAccel < -0.05) newSpeed = 0; // brakes hold on a grade
        double travelled = (speed + newSpeed) / 2 * dt;
        acceleration = (newSpeed - speed) / dt;
        speed = newSpeed;
        if (speed < 0.003 && commandedAccel <= 0) speed = 0;
        front += dir * travelled;
        odometer += travelled;
    }

    /** Places the train with its front at s, at rest. */
    public void placeAt(double s) {
        front = s; speed = 0; commandedAccel = 0; acceleration = 0; jerk = 0;
    }

    public double speedKmh() { return MathUtil.kmh(speed); }
}
