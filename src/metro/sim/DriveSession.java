package metro.sim;

import metro.math.MathUtil;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One run from a starting station to a terminating station. Owns the train, the ATP,
 * the timetable, passengers, signals and the score card, and applies the rules of the game.
 * The UI never changes the train directly; it calls the driver actions on this class.
 */
public final class DriveSession {
    private static final double SIGNAL_OFFSET = 14;   // signal stands this far past the platform end
    private static final double SIGNAL_DELAY = 2.5;   // route setting time after the doors close

    private final Route route;
    private final int from, to;
    private final Difficulty difficulty;
    private final TimeOfDay timeOfDay;
    private final Train train;
    private final Atp atp = new Atp();
    private final PassengerPlan passengers;
    private final Timetable timetable;
    private final ScoreCard score = new ScoreCard();
    private final List<SimListener> listeners = new ArrayList<>();
    private final List<ServiceTrain> serviceTrains = new ArrayList<>();
    private final double startClock;

    private Phase phase = Phase.DWELL;
    private int stationIndex;          // station we are standing at (DWELL) or just left (RUNNING)
    private double time;
    private double alightLeft, boardLeft;
    private int onboard;
    private boolean exchangeAnnounced;
    private boolean signalGreen;
    private double signalTimer;
    private Atp.Status lastAtp = Atp.Status.NORMAL;
    private double lastOverspeedPenalty = -100;
    private boolean wasMoving;
    private boolean reversePenalised;
    private boolean emergencyCounted;
    private boolean overrunWarned;
    private double completeTimer = -1;
    private double spawnTimer = 25;

    public DriveSession(Route route, int from, int to, Difficulty difficulty, TimeOfDay timeOfDay, long seed) {
        if (from < 0 || to >= route.stationCount() || from >= to) {
            throw new IllegalArgumentException("Choose a start station before the end station");
        }
        this.route = route;
        this.from = from;
        this.to = to;
        this.difficulty = difficulty;
        this.timeOfDay = timeOfDay;
        this.startClock = timeOfDay.startClock();
        this.passengers = new PassengerPlan(route, from, to, seed);
        this.timetable = new Timetable(route, from, to, startClock, passengers);
        this.train = new Train(route, route.station(from).stopPosition());
        this.stationIndex = from;
        beginDwell(from, true);
        // A train on the other track is already heading our way.
        serviceTrains.add(new ServiceTrain(route, route.station(from).stopPosition() + 1500));
    }

    // ------------------------------------------------------------------ accessors

    public Route route() { return route; }
    public Train train() { return train; }
    public Atp atp() { return atp; }
    public Timetable timetable() { return timetable; }
    public ScoreCard score() { return score; }
    public Phase phase() { return phase; }
    public Difficulty difficulty() { return difficulty; }
    public TimeOfDay timeOfDay() { return timeOfDay; }
    public int fromIndex() { return from; }
    public int toIndex() { return to; }
    public int stationIndex() { return stationIndex; }
    public double elapsed() { return time; }
    public double clock() { return startClock + time; }
    public int onboard() { return onboard; }
    public boolean signalGreen() { return signalGreen; }
    public double signalPosition() { return route.station(stationIndex).platformEnd() + SIGNAL_OFFSET; }
    public List<ServiceTrain> serviceTrains() { return Collections.unmodifiableList(serviceTrains); }
    public boolean isAtTerminal() { return phase != Phase.RUNNING && stationIndex == to; }
    public boolean exchangeComplete() { return alightLeft <= 0 && boardLeft <= 0; }

    /** The station the driver must stop at next (or is standing at). */
    public Station targetStation() {
        return route.station(phase == Phase.RUNNING ? stationIndex + 1 : stationIndex);
    }
    public int targetIndex() { return phase == Phase.RUNNING ? stationIndex + 1 : stationIndex; }

    /** Signed: positive = train front is past the stop marker. */
    public double stopError() { return train.front() - targetStation().stopPosition(); }
    public double distanceToStop() { return -stopError(); }

    /** Deceleration needed to stop exactly at the marker from the current speed. */
    public double requiredDeceleration() {
        double d = distanceToStop();
        if (d <= 0.05) return train.speed() > 0 ? 9.9 : 0;
        return train.speed() * train.speed() / (2 * d);
    }

    public double scheduledArrivalAtTarget() { return timetable.arrival(targetIndex()); }

    /** Passengers waiting on the platform of a station, for drawing figures. */
    public int waitingAt(int station) {
        if (station < from || station > to) return 6 + (station * 7) % 11;
        if (station == stationIndex && phase != Phase.RUNNING) return (int) Math.ceil(Math.max(0, boardLeft));
        if (station <= stationIndex) return 3;
        return passengers.boarding(station);
    }

    /** 0..1 progress of the passenger exchange at the current station. */
    public double exchangeProgress() {
        double total = passengers.alighting(stationIndex) + passengers.boarding(stationIndex);
        if (total <= 0) return 1;
        return 1 - (Math.max(0, alightLeft) + Math.max(0, boardLeft)) / total;
    }
    public int alightingLeft() { return (int) Math.ceil(Math.max(0, alightLeft)); }
    public int boardingLeft() { return (int) Math.ceil(Math.max(0, boardLeft)); }

    public void addListener(SimListener l) { listeners.add(l); }
    public void removeListener(SimListener l) { listeners.remove(l); }

    private void say(String text, SimListener.Level level) {
        for (SimListener l : listeners) l.message(text, level);
    }

    // ------------------------------------------------------------------ driver actions

    public void notchUp() { if (phase != Phase.COMPLETE) train.controller().up(); }
    public void notchDown() { if (phase != Phase.COMPLETE) train.controller().down(); }

    public void emergencyBrake() {
        train.controller().emergency();
        if (!train.isStopped()) for (SimListener l : listeners) l.emergency();
    }

    public void horn() { for (SimListener l : listeners) l.horn(); }

    public void toggleReverser() {
        if (phase == Phase.COMPLETE) return;
        if (!train.doors().isClosed()) { say("Close the doors before changing direction", SimListener.Level.WARN); return; }
        if (train.toggleReverser()) {
            say(train.isReverse() ? "Reverser: REVERSE - 10 km/h limit" : "Reverser: FORWARD", SimListener.Level.INFO);
        } else {
            say("Stop the train before changing direction", SimListener.Level.WARN);
        }
    }

    /** The doors button: opens when correctly stopped, closes when the dwell is over. */
    public void toggleDoors() {
        Doors doors = train.doors();
        if (phase == Phase.COMPLETE) return;
        if (!doors.isClosed()) {
            if (phase != Phase.DWELL) return;
            if (stationIndex == to) { say("This train terminates here", SimListener.Level.INFO); return; }
            if (doors.state() == Doors.State.CLOSING) return;
            if (!exchangeComplete()) {
                int left = boardingLeft() + alightingLeft();
                score.penalize("Doors closed on " + left + " passengers", 40, clock());
                say("Doors closed early - " + left + " passengers left behind", SimListener.Level.WARN);
                alightLeft = 0;
                boardLeft = 0;
            }
            doors.close();
            for (SimListener l : listeners) l.doorsClosing();
            return;
        }
        if (phase == Phase.DWELL) { say("Waiting for the signal", SimListener.Level.INFO); return; }
        if (!train.isStopped()) { say("Doors are locked while the train is moving", SimListener.Level.WARN); return; }
        if (train.isReverse()) { say("Set the reverser to FORWARD first (R)", SimListener.Level.WARN); return; }
        double err = stopError();
        if (Math.abs(err) > difficulty.stopTolerance()) {
            if (err < 0 && err > -Station.PLATFORM_LENGTH - 60) {
                say(String.format("%.1f m short of the marker - creep forward", -err), SimListener.Level.WARN);
            } else if (err > 0) {
                say(String.format("Overran by %.1f m - press R for reverse and back up", err), SimListener.Level.WARN);
            } else {
                say("You are not at a platform", SimListener.Level.WARN);
            }
            return;
        }
        arrive(err);
    }

    // ------------------------------------------------------------------ rules

    private void arrive(double err) {
        int idx = stationIndex + 1;
        Station st = route.station(idx);
        StopRecord rec = score.recordStop(st.name(), timetable.arrival(idx), clock(), err);
        stationIndex = idx;
        phase = Phase.DWELL;
        beginDwell(idx, false);
        train.doors().open();
        for (SimListener l : listeners) { l.arrived(rec); l.doorsOpening(); }
        String quality = Math.abs(err) <= 0.5 ? "Perfect stop!" : (Math.abs(err) <= 1.5 ? "Good stop" : "Stop accepted");
        say(String.format("%s  %.2f m  -  %s", quality, Math.abs(err), st.name()),
                Math.abs(err) <= 1.5 ? SimListener.Level.GOOD : SimListener.Level.INFO);
    }

    private void beginDwell(int idx, boolean initial) {
        alightLeft = passengers.alighting(idx);
        boardLeft = passengers.boarding(idx);
        exchangeAnnounced = false;
        signalGreen = false;
        reversePenalised = false;
        overrunWarned = false;
        if (initial) {
            train.doors().forceOpen();
            train.controller().set(-4);
            say("Welcome aboard. Passengers are boarding at " + route.station(idx).name(), SimListener.Level.INFO);
        }
    }

    public void update(double dt) {
        if (dt <= 0) return;
        dt = Math.min(dt, 0.1);
        time += dt;
        Doors doors = train.doors();
        Doors.State before = doors.state();
        doors.update(dt);
        train.setTractionInterlock(!doors.isClosed());
        train.update(dt);
        updateServiceTrains(dt);

        switch (phase) {
            case DWELL: updateDwell(dt, before); break;
            case RUNNING: updateRunning(dt); break;
            default: break;
        }
        if (completeTimer >= 0) {
            completeTimer -= dt;
            if (completeTimer < 0 && phase != Phase.COMPLETE) {
                phase = Phase.COMPLETE;
                for (SimListener l : listeners) l.serviceComplete();
            }
        }
    }

    private void updateDwell(double dt, Doors.State before) {
        Doors doors = train.doors();
        if (doors.isOpen()) {
            if (alightLeft > 0) {
                double n = Math.min(alightLeft, PassengerPlan.ALIGHT_RATE * dt);
                alightLeft -= n;
                onboard = Math.max(0, onboard - (int) Math.round(n));
            } else if (boardLeft > 0) {
                double n = Math.min(boardLeft, PassengerPlan.BOARD_RATE * dt);
                boardLeft -= n;
            }
            if (exchangeComplete() && !exchangeAnnounced) {
                exchangeAnnounced = true;
                recountOnboard();
                for (SimListener l : listeners) l.boardingComplete();
                if (stationIndex == to) {
                    say("Service complete - thank you for riding the Red Line", SimListener.Level.GOOD);
                    completeTimer = 2.5;
                } else {
                    say("Boarding complete - close the doors (D)", SimListener.Level.GOOD);
                }
            }
        }
        if (doors.isClosed() && before != Doors.State.CLOSED) {
            recountOnboard();
            phase = Phase.RUNNING;
            signalTimer = SIGNAL_DELAY;
            emergencyCounted = false;
            say("Doors closed - wait for the green signal", SimListener.Level.INFO);
        }
    }

    private void recountOnboard() {
        int total = 0;
        for (int i = from; i <= stationIndex; i++) total += passengers.boarding(i) - passengers.alighting(i);
        onboard = Math.max(0, total);
    }

    private void updateRunning(double dt) {
        // Starting signal.
        if (!signalGreen) {
            signalTimer -= dt;
            double readyAt = timetable.departure(stationIndex) - 3;
            if (signalTimer <= 0 && clock() >= readyAt) {
                signalGreen = true;
                for (SimListener l : listeners) l.signalCleared();
                say("Signal clear - depart for " + targetStation().name(), SimListener.Level.GOOD);
            } else if (train.front() > signalPosition()) {
                signalGreen = true;
                score.penalize("Passed a signal at danger", 150, clock());
                train.controller().emergency();
                for (SimListener l : listeners) l.emergency();
                say("SIGNAL PASSED AT DANGER - emergency stop", SimListener.Level.ALERT);
            }
        }

        // ATP.
        Atp.Status st = atp.update(train, route);
        if (st != lastAtp) {
            if (st == Atp.Status.WARNING && time - lastOverspeedPenalty > 6) {
                lastOverspeedPenalty = time;
                score.penalize("Overspeed", 10, clock());
                for (SimListener l : listeners) l.atpWarning();
                say("OVERSPEED - reduce speed to " + (int) atp.permittedKmh() + " km/h", SimListener.Level.WARN);
            } else if (st == Atp.Status.INTERVENTION) {
                score.penalize("ATP emergency brake", 50, clock());
                for (SimListener l : listeners) l.emergency();
                say("ATP INTERVENTION - put the handle in brake to release", SimListener.Level.ALERT);
            }
            lastAtp = st;
        }

        // Ride comfort.
        double excessJerk = Math.max(0, Math.abs(train.jerk()) - 0.9);
        score.addHarshness(excessJerk * dt * 8);
        boolean moving = !train.isStopped();
        if (train.controller().isEmergency() && moving && !emergencyCounted) {
            emergencyCounted = true;
            score.addHarshness(20);
        }
        if (!train.controller().isEmergency()) emergencyCounted = false;
        if (wasMoving && !moving && train.commandedAcceleration() < -0.72 && !train.controller().isEmergency()) {
            score.addHarshness(10);
            say("Harsh stop - ease off the brake just before stopping", SimListener.Level.INFO);
        }
        wasMoving = moving;

        // Reversing.
        if (train.isReverse() && moving && !reversePenalised) {
            reversePenalised = true;
            score.penalize("Reverse movement", 30, clock());
        }

        // Overrun warning and missed stations.
        double err = stopError();
        if (!moving && err > difficulty.stopTolerance() && err < 60 && !overrunWarned) {
            overrunWarned = true;
            say(String.format("Overran by %.1f m - press R, then back up slowly", err), SimListener.Level.WARN);
        }
        if (moving) overrunWarned = false;
        if (err > 160) skipStation();
    }

    private void skipStation() {
        int idx = stationIndex + 1;
        Station st = route.station(idx);
        score.penalize("Skipped " + st.name(), 100, clock());
        score.addHarshness(1000); // no comfort points for a station that was missed
        StopRecord rec = score.recordStop(st.name(), timetable.arrival(idx), clock() + 3600, 999);
        say("You ran through " + st.name() + "!", SimListener.Level.ALERT);
        stationIndex = idx;
        for (SimListener l : listeners) l.arrived(rec);
        if (idx == to) {
            phase = Phase.COMPLETE;
            for (SimListener l : listeners) l.serviceComplete();
        } else {
            signalGreen = true;
            overrunWarned = false;
        }
    }

    private void updateServiceTrains(double dt) {
        for (ServiceTrain s : serviceTrains) s.update(dt);
        serviceTrains.removeIf(s -> s.front() < train.front() - 900 || s.front() < -200);
        spawnTimer -= dt;
        if (spawnTimer <= 0 && serviceTrains.size() < 2) {
            spawnTimer = 80 + (time * 13) % 40;
            double at = train.front() + 2600;
            if (at < route.track().length() + 400) serviceTrains.add(new ServiceTrain(route, at));
        }
    }

    /** Clock difference from the timetable for the next arrival (positive = late). */
    public double runningDelay() {
        if (phase == Phase.RUNNING) {
            double eta = clock() + MathUtil.clamp(distanceToStop(), 0, 5000) / Math.max(train.speed(), 12);
            return eta - scheduledArrivalAtTarget();
        }
        return clock() - timetable.departure(stationIndex);
    }
}
