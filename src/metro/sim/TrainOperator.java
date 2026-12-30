package metro.sim;

/** Strategy for who drives the train: the keyboard player or the autopilot. */
public interface TrainOperator {
    void operate(DriveSession session, double dt);
}
