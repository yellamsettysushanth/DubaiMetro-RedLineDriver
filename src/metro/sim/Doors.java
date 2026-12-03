package metro.sim;

/** Saloon doors on the platform side. A small state machine with timed transitions. */
public final class Doors {
    public enum State { CLOSED, OPENING, OPEN, CLOSING }

    public static final double OPEN_TIME = 2.4;
    public static final double CLOSE_TIME = 3.2;

    private State state = State.CLOSED;
    private double progress; // 0 = closed, 1 = fully open

    public State state() { return state; }
    public double progress() { return progress; }
    public boolean isClosed() { return state == State.CLOSED; }
    public boolean isOpen() { return state == State.OPEN; }

    public void open() { if (state == State.CLOSED || state == State.CLOSING) state = State.OPENING; }
    public void close() { if (state == State.OPEN || state == State.OPENING) state = State.CLOSING; }

    /** Puts the doors straight into the open state (used when a run starts at a platform). */
    public void forceOpen() { state = State.OPEN; progress = 1; }

    public void update(double dt) {
        switch (state) {
            case OPENING:
                progress = Math.min(1, progress + dt / OPEN_TIME);
                if (progress >= 1) state = State.OPEN;
                break;
            case CLOSING:
                progress = Math.max(0, progress - dt / CLOSE_TIME);
                if (progress <= 0) state = State.CLOSED;
                break;
            default:
                break;
        }
    }
}
