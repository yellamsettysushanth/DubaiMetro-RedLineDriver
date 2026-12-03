package metro.sim;

/**
 * Anything that runs on the track. Positions are measured along the line (metres);
 * the "front" is the leading end in the direction of travel.
 */
public abstract class Vehicle {
    public static final double CAR_LENGTH = 17.2;
    public static final int CARS = 5;
    public static final double TRAIN_LENGTH = CAR_LENGTH * CARS;

    protected double front;
    protected double speed;      // always >= 0, metres per second
    protected int direction = 1; // +1 travels toward higher s, -1 toward lower s

    protected Vehicle(double front, int direction) {
        this.front = front;
        this.direction = direction;
    }

    public double front() { return front; }
    public double rear() { return front - direction * TRAIN_LENGTH; }
    public double speed() { return speed; }
    public int direction() { return direction; }
    public double length() { return TRAIN_LENGTH; }

    /** Which track the vehicle runs on (lateral offset from the centre line). */
    public abstract double trackOffset();

    /** Advances the vehicle by dt seconds. */
    public abstract void update(double dt);
}
