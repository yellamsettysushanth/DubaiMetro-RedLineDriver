package metro.test;

import metro.sim.*;

/**
 * Automated checks for the simulation rules. Run with:
 *   java -cp DubaiMetro.jar metro.test.SimSelfTest
 */
public final class SimSelfTest {
    private static int passed;

    private static void check(boolean ok, String what) {
        if (!ok) throw new AssertionError("FAILED: " + what);
        passed++;
        System.out.println("  ok  " + what);
    }

    public static void main(String[] args) {
        Route route = RouteFactory.redLine();
        System.out.println("Dubai Metro self-test");

        // 1. Master controller limits.
        MasterController mc = new MasterController();
        for (int i = 0; i < 20; i++) mc.up();
        check(mc.notch() == 4 && mc.label().equals("P4"), "handle stops at P4");
        for (int i = 0; i < 20; i++) mc.down();
        check(mc.isEmergency() && mc.label().equals("EB"), "handle stops at EB");

        // 2. Traction is cut while doors are open.
        DriveSession s = new DriveSession(route, 2, 4, Difficulty.DRIVER, TimeOfDay.DAY, 7);
        check(s.phase() == Phase.DWELL && s.train().doors().isOpen(), "run starts at the platform with doors open");
        for (int i = 0; i < 8; i++) s.notchUp();
        double start = s.train().front();
        for (int i = 0; i < 100; i++) s.update(0.05);
        check(s.train().front() == start, "doors-open interlock stops the train taking power");

        // 3. Doors cannot open away from a platform, and are locked in motion.
        s.toggleDoors(); // close early -> penalty
        check(s.score().allPenalties().size() == 1, "closing doors early is penalised");
        for (int i = 0; i < 100; i++) s.update(0.05);
        check(s.phase() == Phase.RUNNING && s.train().doors().isClosed(), "doors closed -> running phase");

        // 4. Passing the red signal is a SPAD.
        DriveSession spad = new DriveSession(route, 0, 1, Difficulty.DRIVER, TimeOfDay.DAY, 1);
        spad.toggleDoors();
        for (int i = 0; i < 80; i++) spad.update(0.05);
        for (int i = 0; i < 6; i++) spad.notchUp();
        for (int i = 0; i < 400 && !spad.signalGreen(); i++) spad.update(0.05);
        boolean spadSeen = false;
        for (Penalty p : spad.score().allPenalties()) spadSeen |= p.reason().contains("signal at danger");
        check(spadSeen, "running the red starting signal is detected");

        // 5. Physics: speed capped by power curve, braking stops the train.
        Train t = new Train(route, 600);
        t.controller().set(4);
        for (int i = 0; i < 2400; i++) t.update(0.05);
        check(t.speedKmh() > 80 && t.speedKmh() < 125, "P4 accelerates to a realistic top speed: " + (int) t.speedKmh());
        t.controller().set(-7);
        int n = 0;
        while (!t.isStopped() && n++ < 2000) t.update(0.05);
        check(t.isStopped(), "full service brake stops the train");

        // 6. ATP intervenes on gross overspeed.
        Train fast = new Train(route, route.station(2).platformStart() - 10);
        fast.controller().set(4);
        Atp atp = new Atp();
        Atp.Status worst = Atp.Status.NORMAL;
        for (int i = 0; i < 3000; i++) {
            fast.update(0.05);
            Atp.Status st = atp.update(fast, route);
            if (st == Atp.Status.INTERVENTION) { worst = st; break; }
        }
        check(worst == Atp.Status.INTERVENTION && fast.isAtpBraking(), "ATP applies the emergency brake on overspeed");

        // 7. Autopilot drives the whole line within the rules.
        for (Difficulty d : Difficulty.values()) {
            DriveSession run = new DriveSession(route, 0, route.stationCount() - 1, d, TimeOfDay.SUNSET, 42);
            AutoPilot ap = new AutoPilot();
            double maxOver = 0;
            for (int i = 0; i < 20 * 60 * 20 && run.phase() != Phase.COMPLETE; i++) {
                ap.operate(run, 0.05);
                run.update(0.05);
                maxOver = Math.max(maxOver, run.train().speedKmh() - run.route().limitKmh(run.train().rear(), run.train().front()));
            }
            check(run.phase() == Phase.COMPLETE, d + ": autopilot completes the full line");
            StringBuilder sb = new StringBuilder();
            for (StopRecord r : run.score().records()) {
                sb.append(String.format("%n      %-26s err %+5.2f m  delay %+5.1f s  acc %3d  time %3d  comfort %3d  pen %3d",
                        r.station(), r.stopError(), r.delay(), r.accuracy(), r.punctuality(), r.comfort(), r.penaltyPoints()));
            }
            System.out.println(sb);
            check(run.score().allPenalties().isEmpty(), d + ": autopilot earns no penalties (max over limit " + String.format("%.1f", maxOver) + " km/h)");
            check(run.score().grade() == Grade.S, d + ": autopilot grade S (" + run.score().total() + "/" + run.score().maximum() + ")");
        }
        System.out.println(passed + " checks passed");
    }
}
