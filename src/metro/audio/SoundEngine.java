package metro.audio;

import metro.sim.SimListener;
import metro.sim.StopRecord;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.util.Random;

/**
 * Synthesised train sounds: traction motor whine, rolling noise and rail joints, brake squeal,
 * door chimes, ATP alarm and horn. Runs on its own thread; if no audio device is available
 * the game simply stays silent. Listens to the simulation for events (observer pattern).
 */
public final class SoundEngine implements SimListener {
    private static final float RATE = 22050f;
    private static final int BLOCK = 441; // 20 ms

    // Continuous state set by the game every frame.
    private volatile double speed, power, brake;
    private volatile boolean running, enabled = true, inCab = true, alarm;
    // One-shot events, read and cleared by the audio thread.
    private volatile double chimeTime = -1, closeTime = -1, hornTime = -1, hissTime = -1, clickTime = -1;

    private Thread thread;
    private final Random random = new Random(3);

    // Synth state (audio thread only).
    private double phMotor, phMotor2, phSqueal, phHorn1, phHorn2, phChime, phBeep, t;
    private double noiseLp, noiseLp2, distance, jointPhase;

    public void start() {
        if (thread != null) return;
        running = true;
        thread = new Thread(this::loop, "metro-audio");
        thread.setDaemon(true);
        thread.start();
    }

    public void shutdown() { running = false; }

    public void setEnabled(boolean on) { enabled = on; }
    public boolean isEnabled() { return enabled; }

    /** Called every frame with the train state. */
    public void setTrain(double speedMs, double powerFraction, double brakeFraction, boolean cab) {
        speed = speedMs; power = powerFraction; brake = brakeFraction; inCab = cab;
    }

    /** Silences everything continuous (e.g. menu or pause). */
    public void idle() { speed = 0; power = 0; brake = 0; alarm = false; }

    public void setAlarm(boolean on) { alarm = on; }
    public void click() { clickTime = 0; }

    // ---------------------------------------------------------------- SimListener

    @Override public void doorsOpening() { chimeTime = 0; }
    @Override public void doorsClosing() { closeTime = 0; }
    @Override public void boardingComplete() { chimeTime = 0; }
    @Override public void signalCleared() { clickTime = 0; }
    @Override public void emergency() { hissTime = 0; }
    @Override public void horn() { hornTime = 0; }
    @Override public void arrived(StopRecord r) { }

    // ---------------------------------------------------------------- synthesis

    private void loop() {
        AudioFormat fmt = new AudioFormat(RATE, 16, 1, true, false);
        try (SourceDataLine line = AudioSystem.getSourceDataLine(fmt)) {
            line.open(fmt, BLOCK * 2 * 6);
            line.start();
            byte[] buf = new byte[BLOCK * 2];
            while (running) {
                for (int i = 0; i < BLOCK; i++) {
                    double s = enabled ? sample() : 0;
                    int v = (int) Math.max(-32767, Math.min(32767, s * 32767));
                    buf[i * 2] = (byte) v;
                    buf[i * 2 + 1] = (byte) (v >> 8);
                }
                line.write(buf, 0, buf.length);
            }
            line.drain();
        } catch (Exception | LinkageError e) {
            running = false; // no audio device: play silently
        }
    }

    private double sample() {
        double dt = 1 / RATE;
        t += dt;
        double v = speed, out = 0;
        double cabGain = inCab ? 1.0 : 0.7;

        // Traction / regenerative braking whine (inverter tones rising with speed).
        double drive = Math.max(power, brake * 0.55 * Math.min(1, v / 4));
        if (drive > 0.01 && v > 0.05) {
            double f = 140 + v * 26;
            phMotor += 2 * Math.PI * f * dt;
            phMotor2 += 2 * Math.PI * (f * 2.02 + 40) * dt;
            double amp = 0.055 * drive * Math.min(1, v / 2 + 0.3);
            out += amp * (Math.sin(phMotor) + 0.45 * Math.sin(phMotor2) + 0.2 * Math.sin(phMotor * 3.01));
        } else if (power > 0.01) {
            double f = 140;
            phMotor += 2 * Math.PI * f * dt;
            out += 0.025 * power * Math.sin(phMotor);
        }

        // Rolling noise and wind (filtered noise).
        double white = random.nextDouble() * 2 - 1;
        noiseLp += (white - noiseLp) * (0.02 + Math.min(0.2, v * 0.006));
        noiseLp2 += (noiseLp - noiseLp2) * 0.08;
        out += noiseLp2 * Math.min(0.5, v * 0.012) * cabGain;
        out += noiseLp * Math.min(0.12, v * v * 0.00012);

        // Rail joints: a pair of thumps every 18 m (two bogies).
        distance += v * dt;
        if (distance >= 18) { distance -= 18; jointPhase = 0; }
        else if (distance >= 2.4 && distance - v * dt < 2.4) jointPhase = 0; // second bogie
        if (v > 0.5 && jointPhase < 0.5) {
            double tick = Math.exp(-jointPhase * 160) * Math.sin(jointPhase * 2 * Math.PI * 90);
            out += tick * Math.min(0.12, 0.02 + v * 0.004);
        }
        jointPhase += dt;

        // Brake squeal in the last metres of a stop.
        if (brake > 0.05 && v > 0.05 && v < 2.5) {
            phSqueal += 2 * Math.PI * (2650 + 90 * Math.sin(t * 7)) * dt;
            out += 0.03 * Math.sin(phSqueal) * (1 - v / 2.5);
        }

        // Door chime: three falling notes.
        if (chimeTime >= 0) {
            double[] notes = { 987.8, 784.0, 659.3 };
            int n = (int) (chimeTime / 0.32);
            if (n < notes.length) {
                double local = chimeTime - n * 0.32;
                phChime += 2 * Math.PI * notes[n] * dt;
                out += 0.16 * Math.exp(-local * 5) * (Math.sin(phChime) + 0.3 * Math.sin(phChime * 2));
                chimeTime += dt;
            } else {
                chimeTime = -1;
            }
        }
        // Door closing warning: rapid beeps.
        if (closeTime >= 0) {
            if (closeTime < 2.4) {
                boolean on = (closeTime % 0.3) < 0.16;
                phBeep += 2 * Math.PI * 1560 * dt;
                if (on) out += 0.07 * Math.signum(Math.sin(phBeep)) * 0.6;
                closeTime += dt;
            } else {
                closeTime = -1;
            }
        }
        // ATP overspeed alarm.
        if (alarm) {
            boolean on = (t % 0.25) < 0.13;
            phBeep += 2 * Math.PI * 1040 * dt;
            if (on) out += 0.06 * Math.sin(phBeep);
        }
        // Horn: two tones with harmonics.
        if (hornTime >= 0) {
            if (hornTime < 0.9) {
                double env = Math.min(1, hornTime * 25) * Math.min(1, (0.9 - hornTime) * 10);
                phHorn1 += 2 * Math.PI * 311 * dt;
                phHorn2 += 2 * Math.PI * 392 * dt;
                double h = Math.sin(phHorn1) + 0.5 * Math.sin(2 * phHorn1) + Math.sin(phHorn2) + 0.5 * Math.sin(2 * phHorn2);
                out += 0.07 * env * h;
                hornTime += dt;
            } else {
                hornTime = -1;
            }
        }
        // Emergency brake air release.
        if (hissTime >= 0) {
            if (hissTime < 1.6) {
                out += white * 0.11 * Math.exp(-hissTime * 1.8);
                hissTime += dt;
            } else {
                hissTime = -1;
            }
        }
        // Short UI click.
        if (clickTime >= 0) {
            if (clickTime < 0.03) {
                out += 0.12 * Math.sin(clickTime * 2 * Math.PI * 1800) * (1 - clickTime / 0.03);
                clickTime += dt;
            } else {
                clickTime = -1;
            }
        }
        return Math.tanh(out * 1.6) * 0.8;
    }
}
