package metro.ui;

import metro.math.MathUtil;
import metro.sim.Atp;
import metro.sim.DriveSession;
import metro.sim.MasterController;
import metro.sim.Phase;
import metro.sim.Route;
import metro.sim.SpeedZone;
import metro.sim.Station;
import metro.sim.Train;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.geom.Arc2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.RoundRectangle2D;

/** The driving HUD: station info, speedometer, power/brake handle, stop guidance. */
public final class Hud {
    private Hud() { }

    public static double scale(int w, int h) { return MathUtil.clamp(Math.min(w / 1280.0, h / 760.0), 0.72, 1.6); }

    public static void draw(Graphics2D g, DriveSession s, int w, int h, String cameraLabel, double time) {
        draw(g, s, w, h, cameraLabel, time, false);
    }

    /** @param cab true in the cab view, where the speedometer, handle and stop screen are on the desk instead. */
    public static void draw(Graphics2D g, DriveSession s, int w, int h, String cameraLabel, double time, boolean cab) {
        double k = scale(w, h);
        stationCard(g, s, k);
        lineStrip(g, s, w, k);
        if (!cab) {
            speedometer(g, s, 24 * k, h - 24 * k - 230 * k, k, time);
            handle(g, s, w, h, k);
            stopPanel(g, s, w - 324 * k, h - 254 * k, k, time);
        }
        hints(g, w, cab ? (int) (30 * k) : h, k, cameraLabel, s);
    }

    private static void stationCard(Graphics2D g, DriveSession s, double k) {
        double x = 24 * k, y = 22 * k, w = 380 * k, h = 112 * k;
        Theme.panel(g, x, y, w, h, 16 * k);
        g.setColor(Theme.RED_LINE);
        g.fill(new RoundRectangle2D.Double(x + 16 * k, y + 16 * k, 64 * k, 18 * k, 8 * k, 8 * k));
        Theme.centered(g, "RED", x + 48 * k, y + 30 * k, Theme.font(Font.BOLD, (float) (12 * k)), Color.WHITE);
        boolean running = s.phase() == Phase.RUNNING;
        String tag = running ? "NEXT STOP" : (s.phase() == Phase.COMPLETE ? "TERMINATED" : "AT PLATFORM");
        Theme.text(g, tag, x + 92 * k, y + 30 * k, Theme.font(Font.BOLD, (float) (12 * k)), Theme.MINT);
        Theme.right(g, MathUtil.clock(s.clock()), x + w - 16 * k, y + 30 * k, Theme.font(Font.BOLD, (float) (14 * k)), Theme.WHITE);
        String name = s.targetStation().name();
        Font big = Theme.font(Font.BOLD, (float) (26 * k));
        while (Theme.width(g, name, big) > w - 32 * k && big.getSize() > 12) big = big.deriveFont(big.getSize2D() - 1);
        Theme.text(g, name, x + 16 * k, y + 66 * k, big, Theme.WHITE);
        // Timetable line.
        double delay = s.runningDelay();
        String sched;
        if (running) {
            sched = "Due " + MathUtil.clock(s.scheduledArrivalAtTarget()).substring(0, 8);
        } else if (s.phase() == Phase.DWELL && s.stationIndex() < s.toIndex()) {
            sched = "Departs " + MathUtil.clock(s.timetable().departure(s.stationIndex()));
        } else {
            sched = "Service complete";
        }
        Font small = Theme.font(Font.PLAIN, (float) (14 * k));
        int sw = Theme.text(g, sched, x + 16 * k, y + 94 * k, small, Theme.MUTED);
        if (s.phase() != Phase.COMPLETE) {
            Color c = delay > 20 ? Theme.ALERT : (delay > 10 ? Theme.WARN : Theme.GOOD);
            String d;
            if (!running && delay < 0) { d = "departs in " + MathUtil.delta(delay).substring(1); c = Theme.MINT; }
            else d = Math.abs(delay) < 10 ? "on time" : (delay > 0 ? MathUtil.delta(delay) + " late" : MathUtil.delta(delay) + " early");
            Theme.text(g, "  |  " + d, x + 16 * k + sw, y + 94 * k, Theme.font(Font.BOLD, (float) (14 * k)), c);
        }
    }

    private static void lineStrip(Graphics2D g, DriveSession s, int w, double k) {
        int stations = s.toIndex() - s.fromIndex() + 1;
        double pw = Math.min(520 * k, Math.max(300 * k, stations * 95 * k)), ph = 86 * k;
        double x = w - pw - 24 * k, y = 22 * k;
        Theme.panel(g, x, y, pw, ph, 16 * k);
        Theme.text(g, "RED LINE", x + 18 * k, y + 22 * k, Theme.font(Font.BOLD, (float) (11 * k)), Theme.RED_LINE);
        Theme.right(g, "Map  M", x + pw - 18 * k, y + 22 * k, Theme.font(Font.BOLD, (float) (11 * k)), Theme.MUTED);
        LineMap.strip(g, s.route(), s.fromIndex(), s.toIndex(), s.train().front(), x + 40 * k, y + 52 * k, pw - 80 * k, k);
    }

    /** Speed gauge in a 230k x 230k panel at (x, y). */
    public static void speedometer(Graphics2D g, DriveSession s, double x, double y, double k, double time) {
        double size = 230 * k;
        Theme.panel(g, x, y, size, size, 26 * k);
        double cx = x + size / 2, cy = y + size / 2 + 8 * k, r = size * 0.38;
        double max = 100;
        double start = 225, sweep = -270;
        // Scale.
        g.setStroke(new BasicStroke((float) (7 * k), BasicStroke.CAP_BUTT, BasicStroke.JOIN_ROUND));
        g.setColor(new Color(255, 255, 255, 30));
        g.draw(new Arc2D.Double(cx - r, cy - r, r * 2, r * 2, start, sweep, Arc2D.OPEN));
        double limit = s.atp().permittedKmh() > 0 ? s.atp().permittedKmh() : s.route().limitKmh(s.train().front());
        double lim0 = start + sweep * (limit / max);
        g.setColor(new Color(255, 82, 72, 200));
        g.draw(new Arc2D.Double(cx - r, cy - r, r * 2, r * 2, lim0, start + sweep - lim0, Arc2D.OPEN));
        double limitAngle=Math.toRadians(lim0);
        double tx=cx+(r+2*k)*Math.cos(limitAngle),ty=cy-(r+2*k)*Math.sin(limitAngle);
        java.awt.geom.Path2D limitBug=new java.awt.geom.Path2D.Double();
        limitBug.moveTo(tx,ty);
        for(double da:new double[]{-.037,.037}) limitBug.lineTo(cx+(r+10*k)*Math.cos(limitAngle+da),cy-(r+10*k)*Math.sin(limitAngle+da));
        limitBug.closePath(); g.setColor(Theme.ALERT); g.fill(limitBug);
        // Minor marks between the numbered ten-kilometre intervals.
        g.setStroke(new BasicStroke((float)Math.max(.65,k)));
        g.setColor(new Color(170,198,206,125));
        for(int mark=2;mark<100;mark+=2) if(mark%10!=0) {
            double a=Math.toRadians(start+sweep*mark/max);
            g.draw(new Line2D.Double(cx+(r-5*k)*Math.cos(a),cy-(r-5*k)*Math.sin(a),cx+(r-2*k)*Math.cos(a),cy-(r-2*k)*Math.sin(a)));
        }
        // Next restriction preview.
        SpeedZone next = s.route().nextZone(s.train().front(), 500);
        if (next != null && next.limitKmh() < limit) {
            double a = start + sweep * (next.limitKmh() / max);
            g.setColor(Theme.WARN);
            g.setStroke(new BasicStroke((float) (3 * k)));
            double ra = Math.toRadians(a);
            g.draw(new Line2D.Double(cx + Math.cos(ra) * (r + 6 * k), cy - Math.sin(ra) * (r + 6 * k), cx + Math.cos(ra) * (r + 16 * k), cy - Math.sin(ra) * (r + 16 * k)));
        }
        Font tick = Theme.font(Font.PLAIN, (float) (11 * k));
        for (int v = 0; v <= max; v += 10) {
            double a = Math.toRadians(start + sweep * (v / max));
            double r0 = r - (v % 20 == 0 ? 14 : 8) * k;
            g.setColor(new Color(255, 255, 255, 150));
            g.setStroke(new BasicStroke((float) (2 * k)));
            g.draw(new Line2D.Double(cx + Math.cos(a) * r0, cy - Math.sin(a) * r0, cx + Math.cos(a) * (r - 2 * k), cy - Math.sin(a) * (r - 2 * k)));
            if (v % 20 == 0) {
                double rt = r - 28 * k;
                Theme.centered(g, String.valueOf(v), cx + Math.cos(a) * rt, cy - Math.sin(a) * rt + 4 * k, tick, Theme.MUTED);
            }
        }
        double v = s.train().speedKmh();
        // Speed arc.
        Atp.Status st = s.atp().status();
        Color arc = st == Atp.Status.NORMAL ? Theme.MINT : (st == Atp.Status.WARNING ? Theme.WARN : Theme.ALERT);
        g.setStroke(new BasicStroke((float) (7 * k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(arc);
        g.draw(new Arc2D.Double(cx - r, cy - r, r * 2, r * 2, start, sweep * Math.min(1, v / max), Arc2D.OPEN));
        // Needle.
        double a = Math.toRadians(start + sweep * Math.min(1.02, v / max));
        g.setStroke(new BasicStroke((float) (3.2 * k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(Color.WHITE);
        g.draw(new Line2D.Double(cx, cy, cx + Math.cos(a) * (r - 18 * k), cy - Math.sin(a) * (r - 18 * k)));
        g.fill(new Ellipse2D.Double(cx - 6 * k, cy - 6 * k, 12 * k, 12 * k));
        // Digital readout.
        Theme.centered(g, String.valueOf((int) Math.round(v)), cx, cy + 46 * k, Theme.font(Font.BOLD, (float) (30 * k)), Color.WHITE);
        Theme.centered(g, "km/h", cx, cy + 62 * k, Theme.font(Font.PLAIN, (float) (11 * k)), Theme.MUTED);
        // Limit badge.
        double bx = x + size - 52 * k, by = y + 14 * k, br = 20 * k;
        g.setColor(Color.WHITE);
        g.fill(new Ellipse2D.Double(bx, by, br * 2, br * 2));
        g.setColor(Theme.RED_LINE);
        g.setStroke(new BasicStroke((float) (4 * k)));
        g.draw(new Ellipse2D.Double(bx + 2 * k, by + 2 * k, br * 2 - 4 * k, br * 2 - 4 * k));
        Theme.centered(g, String.valueOf((int) limit), bx + br, by + br + 6 * k, Theme.font(Font.BOLD, (float) (16 * k)), new Color(20, 20, 20));
        // ATP status.
        String atp = st == Atp.Status.NORMAL ? "ATP" : (st == Atp.Status.WARNING ? "OVERSPEED" : "ATP BRAKE");
        boolean blink = st == Atp.Status.NORMAL || ((int) (time * 4)) % 2 == 0;
        Theme.text(g, atp, x + 16 * k, y + 28 * k, Theme.font(Font.BOLD, (float) (12 * k)), blink ? arc : new Color(0, 0, 0, 0));
    }

    private static void handle(Graphics2D g, DriveSession s, int w, int h, double k) {
        Train t = s.train();
        int notch = t.controller().notch();
        int count = MasterController.MAX_POWER - MasterController.EMERGENCY + 1; // 13
        double cell = 34 * k, gap = 4 * k;
        double pw = count * (cell + gap) + 36 * k, ph = 118 * k;
        double x = (w - pw) / 2, y = h - ph - 24 * k;
        Theme.panel(g, x, y, pw, ph, 18 * k);
        Theme.text(g, "POWER / BRAKE", x + 18 * k, y + 24 * k, Theme.font(Font.BOLD, (float) (11 * k)), Theme.MUTED);
        // Doors and reverser state.
        String doors;
        switch (t.doors().state()) {
            case OPEN: doors = "DOORS OPEN"; break;
            case OPENING: doors = "DOORS OPENING"; break;
            case CLOSING: doors = "DOORS CLOSING"; break;
            default: doors = "DOORS CLOSED";
        }
        Color dc = t.doors().isClosed() ? Theme.GOOD : Theme.WARN;
        String rev = t.isReverse() ? "REVERSE" : "FORWARD";
        Font f11 = Theme.font(Font.BOLD, (float) (11 * k));
        double rx = x + pw - 18 * k;
        int rw = Theme.width(g, rev, f11);
        Theme.text(g, rev, rx - rw, y + 24 * k, f11, t.isReverse() ? Theme.WARN : Theme.MUTED);
        int dw = Theme.width(g, doors, f11);
        Theme.text(g, doors, rx - rw - 16 * k - dw, y + 24 * k, f11, dc);
        Font nf = Theme.font(Font.BOLD, (float) (12 * k));
        for (int i = 0; i < count; i++) {
            int n = MasterController.EMERGENCY + i;
            double cx = x + 18 * k + i * (cell + gap);
            double cy = y + 40 * k;
            double hh = 46 * k;
            boolean active = n == notch;
            Color base = n < 0 ? (n == MasterController.EMERGENCY ? new Color(200, 40, 40) : new Color(230, 120, 60)) : (n == 0 ? new Color(200, 200, 200) : new Color(80, 200, 170));
            double fill = n < 0 ? (n == MasterController.EMERGENCY ? 1 : -n / 7.0) : (n == 0 ? 0.25 : n / 4.0);
            g.setColor(new Color(255, 255, 255, 18));
            g.fill(new RoundRectangle2D.Double(cx, cy, cell, hh, 8 * k, 8 * k));
            double bar = hh * (0.25 + 0.75 * fill);
            g.setColor(active ? base : new Color(base.getRed(), base.getGreen(), base.getBlue(), 70));
            g.fill(new RoundRectangle2D.Double(cx, cy + hh - bar, cell, bar, 8 * k, 8 * k));
            if (active) {
                g.setColor(Color.WHITE);
                g.setStroke(new BasicStroke((float) (2.5 * k)));
                g.draw(new RoundRectangle2D.Double(cx - 1, cy - 1, cell + 2, hh + 2, 9 * k, 9 * k));
            }
            Theme.centered(g, MasterController.label(n), cx + cell / 2, cy + hh + 18 * k, nf, active ? Color.WHITE : Theme.MUTED);
        }
        // Actual acceleration indicator.
        double acc = t.acceleration();
        String accs = String.format("%+.2f m/s²", acc);
        Theme.text(g, accs, x + 140 * k, y + 24 * k, Theme.font(Font.PLAIN, (float) (11 * k)), Theme.MUTED);
    }

    /** Stop guidance / passenger screen in a 300k x 230k panel at (x, y). */
    public static void stopPanel(Graphics2D g, DriveSession s, double x, double y, double k, double time) {
        double pw = 300 * k, ph = 230 * k;
        Theme.panel(g, x, y, pw, ph, 22 * k);
        Train t = s.train();
        if (s.phase() == Phase.DWELL || s.phase() == Phase.COMPLETE) {
            Theme.text(g, "PASSENGERS", x + 18 * k, y + 28 * k, Theme.font(Font.BOLD, (float) (12 * k)), Theme.MINT);
            Font big = Theme.font(Font.BOLD, (float) (22 * k));
            Font lab = Theme.font(Font.PLAIN, (float) (13 * k));
            Theme.text(g, String.valueOf(s.alightingLeft()), x + 18 * k, y + 64 * k, big, Color.WHITE);
            Theme.text(g, "alighting", x + 18 * k, y + 82 * k, lab, Theme.MUTED);
            Theme.text(g, String.valueOf(s.boardingLeft()), x + 120 * k, y + 64 * k, big, Color.WHITE);
            Theme.text(g, "boarding", x + 120 * k, y + 82 * k, lab, Theme.MUTED);
            Theme.text(g, String.valueOf(s.onboard()), x + 214 * k, y + 64 * k, big, Color.WHITE);
            Theme.text(g, "on board", x + 214 * k, y + 82 * k, lab, Theme.MUTED);
            double bx = x + 18 * k, by = y + 100 * k, bw = pw - 36 * k;
            g.setColor(new Color(255, 255, 255, 30));
            g.fill(new RoundRectangle2D.Double(bx, by, bw, 10 * k, 10 * k, 10 * k));
            g.setColor(Theme.MINT);
            g.fill(new RoundRectangle2D.Double(bx, by, bw * s.exchangeProgress(), 10 * k, 10 * k, 10 * k));
            String prompt;
            Color pc = Theme.WHITE;
            if (s.phase() == Phase.COMPLETE || s.isAtTerminal() && s.exchangeComplete()) prompt = "Service complete";
            else if (s.isAtTerminal()) prompt = "Terminus - all passengers alight";
            else if (!t.doors().isOpen() && t.doors().state() != metro.sim.Doors.State.OPENING) prompt = "Doors closing...";
            else if (s.exchangeComplete()) { prompt = "Press D to close the doors"; pc = ((int) (time * 2.5)) % 2 == 0 ? Theme.GOOD : Theme.WHITE; }
            else prompt = "Wait for boarding to finish";
            Theme.text(g, prompt, x + 18 * k, y + 146 * k, Theme.font(Font.BOLD, (float) (15 * k)), pc);
            Theme.text(g, "Departure " + MathUtil.clock(s.timetable().departure(s.stationIndex())), x + 18 * k, y + 172 * k,
                    Theme.font(Font.PLAIN, (float) (13 * k)), Theme.MUTED);
            Theme.text(g, "Score  " + s.score().total(), x + 18 * k, y + 208 * k, Theme.font(Font.BOLD, (float) (14 * k)), Theme.GOLD);
            return;
        }
        double d = s.distanceToStop();
        Theme.text(g, "STOP MARKER", x + 18 * k, y + 28 * k, Theme.font(Font.BOLD, (float) (12 * k)), Theme.MINT);
        String ds = Math.abs(d) >= 1000 ? String.format("%.2f km", d / 1000) : String.format("%.1f m", d);
        Theme.text(g, ds, x + 18 * k, y + 66 * k, Theme.font(Font.BOLD, (float) (32 * k)), Color.WHITE);
        Theme.right(g, "Score  " + s.score().total(), x + pw - 18 * k, y + 28 * k, Theme.font(Font.BOLD, (float) (13 * k)), Theme.GOLD);

        // Signal state.
        if (!s.signalGreen() && s.signalPosition() > t.front()) {
            Theme.text(g, "Signal: RED - wait", x + 18 * k, y + 94 * k, Theme.font(Font.BOLD, (float) (14 * k)), Theme.ALERT);
        } else {
            // Braking advice.
            double need = s.requiredDeceleration();
            String advice;
            Color ac;
            if (d < -s.difficulty().stopTolerance()) { advice = "Overran - R to reverse"; ac = Theme.ALERT; }
            else if (t.isStopped() && Math.abs(d) <= s.difficulty().stopTolerance()) { advice = "Aligned - press D for doors"; ac = Theme.GOOD; }
            else if (!s.difficulty().brakeAdvice()) { advice = "Judge your braking"; ac = Theme.MUTED; }
            else if (need > 0.85) { advice = "BRAKE HARD  (" + String.format("%.2f", need) + ")"; ac = Theme.ALERT; }
            else if (need > 0.55) { advice = "BRAKE NOW  (" + String.format("%.2f", need) + ")"; ac = Theme.WARN; }
            else if (need > 0.35) { advice = "Prepare to brake"; ac = Theme.MINT; }
            else { advice = "Line clear"; ac = Theme.MUTED; }
            Theme.text(g, advice, x + 18 * k, y + 94 * k, Theme.font(Font.BOLD, (float) (14 * k)), ac);
        }
        // Stop ruler: shows the last 30 m with the tolerance window.
        double rx = x + 18 * k, ry = y + 128 * k, rw = pw - 36 * k, rh = 40 * k;
        double range = 30;
        g.setColor(new Color(255, 255, 255, 22));
        g.fill(new RoundRectangle2D.Double(rx, ry, rw, rh, 8 * k, 8 * k));
        double markerX = rx + rw * 0.8;
        double perM = rw * 0.8 / range;
        double tol = s.difficulty().stopTolerance();
        g.setColor(new Color(96, 220, 140, 70));
        g.fill(new java.awt.geom.Rectangle2D.Double(markerX - tol * perM, ry, tol * 2 * perM, rh));
        g.setColor(new Color(96, 220, 140, 140));
        g.fill(new java.awt.geom.Rectangle2D.Double(markerX - 0.5 * perM, ry, perM, rh));
        g.setColor(Theme.GOLD);
        g.setStroke(new BasicStroke((float) (2.5 * k)));
        g.draw(new Line2D.Double(markerX, ry - 4 * k, markerX, ry + rh + 4 * k));
        Font f10 = Theme.font(Font.PLAIN, (float) (10 * k));
        for (int m = -6; m <= 30; m += 5) {
            double tx = markerX - m * perM;
            if (tx < rx || tx > rx + rw) continue;
            g.setColor(new Color(255, 255, 255, 80));
            g.draw(new Line2D.Double(tx, ry + rh - 6 * k, tx, ry + rh));
        }
        double clamped = MathUtil.clamp(d, -6, range);
        double tx = markerX - clamped * perM;
        Path2D tri = new Path2D.Double();
        tri.moveTo(tx, ry + 8 * k);
        tri.lineTo(tx - 9 * k, ry + rh - 8 * k);
        tri.lineTo(tx + 9 * k, ry + rh - 8 * k);
        tri.closePath();
        g.setColor(Math.abs(d) <= tol ? Theme.GOOD : (d < 0 ? Theme.ALERT : Color.WHITE));
        g.fill(tri);
        Theme.text(g, "30 m", rx + 2 * k, ry + rh + 16 * k, f10, Theme.MUTED);
        Theme.right(g, "marker", markerX + 18 * k, ry + rh + 16 * k, f10, Theme.GOLD);
        if (d > range) Theme.text(g, ">", rx + 4 * k, ry + rh / 2 + 5 * k, Theme.font(Font.BOLD, (float) (16 * k)), Color.WHITE);
        String eta = "Speed limit " + (int) s.atp().permittedKmh() + " km/h";
        SpeedZone z = s.route().nextZone(t.front(), 600);
        if (z != null) eta = String.format("%s %d km/h in %d m", z.reason(), (int) z.limitKmh(), (int) (z.from() - t.front()));
        Theme.text(g, eta, x + 18 * k, y + 214 * k, Theme.font(Font.PLAIN, (float) (12 * k)), Theme.MUTED);
    }

    private static void hints(Graphics2D g, int w, int h, double k, String cam, DriveSession s) {
        String text = "W/S handle   Space EB   D doors   R reverser   B horn   1-6 camera (" + cam + ")   drag/Q/E/Z/X angle   wheel zoom   H help   Esc pause";
        Font f = Theme.font(Font.PLAIN, (float) (12 * k));
        int tw = Theme.width(g, text, f);
        g.setColor(new Color(0, 0, 0, 90));
        g.fillRoundRect((int) ((w - tw) / 2 - 10 * k), (int) (h - 18 * k), (int) (tw + 20 * k), (int) (18 * k), 10, 10);
        Theme.centered(g, text, w / 2.0, h - 5 * k, f, new Color(220, 230, 232));
    }

    /** Small helper so the drive screen can show which station a walker is at. */
    public static void walkCard(Graphics2D g, Station st, double distanceToCab, boolean canBoard, int w, int h, double time) {
        double k = scale(w, h);
        double x = 24 * k, y = 22 * k, pw = 380 * k, ph = 92 * k;
        Theme.panel(g, x, y, pw, ph, 16 * k);
        Theme.text(g, "DUBAI METRO  /  ON FOOT", x + 18 * k, y + 28 * k, Theme.font(Font.BOLD, (float) (12 * k)), Theme.MINT);
        Theme.text(g, st.name(), x + 18 * k, y + 66 * k, Theme.font(Font.BOLD, (float) (26 * k)), Theme.WHITE);
        String msg = canBoard ? "Press E to enter the cab" : "Walk to the front of the train - the cab door";
        Font f = Theme.font(Font.BOLD, (float) (20 * k));
        int tw = Theme.width(g, msg, f);
        double bw = Math.max(tw + 48 * k, 520 * k), bh = 78 * k;
        double bx = (w - bw) / 2, by = h - bh - 40 * k;
        Theme.panel(g, bx, by, bw, bh, 18 * k);
        Color c = canBoard && ((int) (time * 2.5)) % 2 == 0 ? Theme.GOOD : Theme.WHITE;
        Theme.centered(g, msg, w / 2.0, by + 34 * k, f, c);
        String sub = String.format("Cab %d m   |   W A S D walk   |   Shift jog   |   drag or ← → look   |   Enter skip", Math.round(distanceToCab));
        Theme.centered(g, sub, w / 2.0, by + 60 * k, Theme.font(Font.PLAIN, (float) (14 * k)), Theme.MINT);
    }

    static double routeLength(Route r) { return r.track().length(); }
}
