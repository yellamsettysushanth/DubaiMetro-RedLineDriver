package metro.sim;

import metro.math.MathUtil;

/**
 * Automatic Train Protection. Watches the speed against the limit under the whole train,
 * warns on overspeed and applies the emergency brake if the driver ignores it.
 */
public final class Atp {
    public enum Status { NORMAL, WARNING, INTERVENTION }

    public static final double WARN_MARGIN = 3.0;       // km/h over the limit before the alarm
    public static final double INTERVENE_MARGIN = 7.0;  // km/h over the limit before ATP brakes
    public static final double REVERSE_LIMIT = 10.0;

    private Status status = Status.NORMAL;
    private double permittedKmh;

    public Status status() { return status; }
    public double permittedKmh() { return permittedKmh; }

    /** @return the new status; callers compare with the previous one to raise events. */
    public Status update(Train train, Route route) {
        double rear = train.front() - Vehicle.TRAIN_LENGTH;
        permittedKmh = route.limitKmh(rear, train.front());
        if (train.isReverse()) permittedKmh = Math.min(permittedKmh, REVERSE_LIMIT);
        double v = MathUtil.kmh(train.speed());

        if (status == Status.INTERVENTION) {
            // Released once the train is back under the limit and the driver has the handle in brake.
            if (v <= permittedKmh - 3 && train.controller().notch() < 0) {
                status = Status.NORMAL;
                train.setAtpBrake(false);
            }
            return status;
        }
        if (v > permittedKmh + INTERVENE_MARGIN) {
            status = Status.INTERVENTION;
            train.setAtpBrake(true);
        } else if (v > permittedKmh + WARN_MARGIN) {
            status = Status.WARNING;
        } else {
            status = Status.NORMAL;
        }
        return status;
    }

    public void reset() { status = Status.NORMAL; }
}
