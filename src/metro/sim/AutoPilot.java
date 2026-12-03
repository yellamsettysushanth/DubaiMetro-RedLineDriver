package metro.sim;

import metro.math.MathUtil;

/**
 * Computer driver. Used for the menu's attract mode, for building the timetable,
 * and by the self-test to prove every section can be driven within the rules.
 */
public final class AutoPilot implements TrainOperator {
    private static final double PLAN_BRAKE = 0.62;   // deceleration used for speed-limit planning
    private static final double STOP_BRAKE = 0.68;   // deceleration used for the station stop curve
    private double doorTimer;
    private double stepTimer;

    /** Chooses a handle position that follows the speed limits and stops at stopPos. */
    public static int decideNotch(Route route, Train t, double stopPos) {
        double s = t.front(), v = t.speed();
        double d = stopPos - s;
        double limit = MathUtil.ms(route.limitKmh(s - Vehicle.TRAIN_LENGTH, s) - 2.0);
        for (SpeedZone z : route.zones()) {
            if (z.from() > s && z.from() - s < 2500 && z.from() < stopPos) {
                double vz = MathUtil.ms(z.limitKmh() - 3.0);
                limit = Math.min(limit, Math.sqrt(vz * vz + 2 * PLAN_BRAKE * Math.max(0, z.from() - s - 25)));
            }
        }
        double vStop = Math.sqrt(2 * STOP_BRAKE * Math.max(0, d - 0.2));
        double gradeAccel = -9.81 * route.track().grade(s - Vehicle.TRAIN_LENGTH / 2);
        double resistance = v > 0 ? 0.006 + 0.00011 * v * v : 0;

        if (d < 0.35 && v < 0.6) return -5;          // at the marker: hold the brake
        if (d < 0) return -7;                         // overshooting: brake hard

        double want;
        if (vStop <= limit + 0.3 && d < 600) {
            double needed = v * v / (2 * Math.max(0.15, d - 0.1));
            if (v < 0.8 && d > 0.6) want = 0.25;      // creep the last metres
            else if (v < vStop - 0.6) want = MathUtil.clamp((vStop - v) * 0.5, 0, 0.5);
            else want = -needed;
        } else {
            want = MathUtil.clamp((limit - v) * 0.55, -1.0, 1.05);
        }
        double command = want - gradeAccel + resistance;

        if (command > 0.06) {
            double fall = v <= Train.BASE_SPEED ? 1.0 : Train.BASE_SPEED / v;
            fall = Math.max(0.05, fall);
            double perNotch = Train.MAX_ACCEL * fall / MasterController.MAX_POWER;
            return MathUtil.clamp((int) Math.ceil(command / perNotch), 1, MasterController.MAX_POWER);
        }
        if (command < -0.05) {
            int n = (int) Math.round(-command / (Train.SERVICE_BRAKE / 7.0));
            return -MathUtil.clamp(n, 1, 7);
        }
        return 0;
    }

    @Override
    public void operate(DriveSession session, double dt) {
        Train t = session.train();
        switch (session.phase()) {
            case DWELL:
                t.controller().set(-4);
                if (t.doors().isOpen() && session.exchangeComplete() && !session.isAtTerminal()) {
                    doorTimer += dt;
                    if (doorTimer > 1.2) { session.toggleDoors(); doorTimer = 0; }
                }
                break;
            case RUNNING:
                if (session.atp().status() == Atp.Status.INTERVENTION) {
                    t.controller().set(-7); // acknowledge the ATP brake
                    return;
                }
                if (!session.signalGreen() && session.signalPosition() - t.front() < 60) {
                    t.controller().set(-5);
                    return;
                }
                if (t.isReverse() && t.isStopped()) t.toggleReverser();
                int notch = decideNotch(session.route(), t, session.targetStation().stopPosition());
                stepTimer -= dt;
                if (stepTimer <= 0) { stepToward(t.controller(), notch); stepTimer = 0.22; }
                if (t.isStopped() && Math.abs(session.stopError()) <= session.difficulty().stopTolerance()) {
                    doorTimer += dt;
                    if (doorTimer > 0.8) { session.toggleDoors(); doorTimer = 0; }
                } else {
                    doorTimer = 0;
                }
                break;
            default:
                t.controller().set(-4);
        }
    }

    /** Moves the handle one notch toward the wanted position, like a smooth human driver. */
    private static void stepToward(MasterController mc, int wanted) {
        if (wanted > mc.notch()) mc.set(mc.notch() < 0 ? Math.min(0, wanted) : mc.notch() + 1);
        else if (wanted < mc.notch()) mc.set(mc.notch() > 0 ? Math.max(0, wanted) : mc.notch() - 1);
    }

    /** Simulates an ideal run from one stop to another and returns the running time in seconds. */
    public static double estimateRunTime(Route route, double fromStop, double toStop) {
        Train t = new Train(route, fromStop);
        double time = 0, dt = 0.05, step = 0;
        while (time < 1500) {
            step -= dt;
            if (step <= 0) { stepToward(t.controller(), decideNotch(route, t, toStop)); step = 0.22; }
            t.update(dt);
            time += dt;
            if (t.isStopped() && time > 5 && Math.abs(toStop - t.front()) < 1.0) break;
        }
        return time;
    }
}
