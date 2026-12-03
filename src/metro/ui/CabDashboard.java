package metro.ui;

import metro.math.MathUtil;
import metro.sim.Atp;
import metro.sim.DriveSession;
import metro.sim.MasterController;
import metro.sim.Phase;
import metro.sim.Train;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RadialGradientPaint;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.Point2D;
import java.awt.geom.RoundRectangle2D;

/**
 * The driver's cab seen from the seat: windscreen frame and pillars, side windows,
 * and the desk with the speed screen (DMI), the stop/passenger screen, the power/brake
 * lever, door buttons, horn, reverser and the emergency stop button. Everything slides
 * with the driver's head when looking around, so it feels fixed to the train.
 */
public final class CabDashboard {
    private CabDashboard() { }

    private static final Color FRAME = new Color(22, 26, 30), FRAME_HI = new Color(48, 55, 62);
    private static final Color DESK_TOP = new Color(64, 74, 78), DESK_LOW = new Color(17, 20, 23);
    private static final Color WALL = new Color(62, 72, 78), WALL_LOW = new Color(36, 40, 45);

    private static final java.awt.TexturePaint DESK_FINISH=deskFinish();
    private static java.awt.TexturePaint deskFinish() {
        java.awt.image.BufferedImage tile=new java.awt.image.BufferedImage(96,96,java.awt.image.BufferedImage.TYPE_INT_ARGB);
        java.util.Random grain=new java.util.Random(814);
        for(int y=0;y<96;y++) for(int x=0;x<96;x++) {
            int opacity=grain.nextInt(17);
            tile.setRGB(x,y,opacity<<24|(grain.nextBoolean()?0xffffff:0));
        }
        return new java.awt.TexturePaint(tile,new java.awt.Rectangle(96,96));
    }

    /**
     * @param yaw   how far the driver is looking left/right (radians, 0 = straight ahead)
     * @param pitch how far the driver is looking up/down (radians, 0 = normal)
     * @param lever animated handle position (-8 = EB ... +4 = P4)
     */
    public static void draw(Graphics2D g, int w, int h, DriveSession s, double yaw, double pitch, double lever,
                            double time, boolean night) {
        double focal = (w * 0.5) / Math.tan(Math.toRadians(38));
        double ox = -yaw * focal, oy = pitch * focal - h * 0.035;
        double k = Hud.scale(w, h);
        Frame f = new Frame(w, h, ox, oy);

        sideWalls(g, f, night);
        windscreenFrame(g, f, night);
        desk(g, f, night);
        wiper(g, f);

        // Instruments on the desk.
        double screenTop = f.y(0.735);
        double screenH = Math.min(h - screenTop - 6 * k, f.h * 0.255);
        if (screenH > 40) {
            double dmiX = f.x(0.155), dmiW = f.w * 0.2;
            bezel(g, dmiX - 6 * k, screenTop - 6 * k, dmiW + 12 * k, screenH + 12 * k, k);
            double kk = screenH / 230.0;
            Hud.speedometer(g, s, dmiX + (dmiW - 230 * kk) / 2, screenTop, kk, time);

            double infoX = f.x(0.375), infoW = f.w * 0.225;
            bezel(g, infoX - 6 * k, screenTop - 6 * k, infoW + 12 * k, screenH + 12 * k, k);
            double kk2 = Math.min(screenH / 230.0, infoW / 300.0);
            Hud.stopPanel(g, s, infoX + (infoW - 300 * kk2) / 2, screenTop + (screenH - 230 * kk2) / 2, kk2, time);

            clockPanel(g, s, f, screenTop, screenH, k, night);
        }
        lever(g, s, f, lever, k, night);
        buttons(g, s, f, k, time, night);
    }

    /** Maps 0..1 layout coordinates to the screen, shifted by where the driver is looking. */
    private static final class Frame {
        final double w, h, ox, oy;
        Frame(double w, double h, double ox, double oy) { this.w = w; this.h = h; this.ox = ox; this.oy = oy; }
        double x(double u) { return ox + u * w; }
        double y(double v) { return oy + v * h; }
    }

    private static void sideWalls(Graphics2D g, Frame f, boolean night) {
        for (int side = 0; side < 2; side++) {
            double a = side == 0 ? -1.6 : 1.04, b = side == 0 ? -0.04 : 2.6;
            // Lower wall panel under the side window.
            Path2D wall = new Path2D.Double();
            wall.moveTo(f.x(a), f.y(0.6));
            wall.lineTo(f.x(b), f.y(0.62));
            wall.lineTo(f.x(b), f.y(1.4));
            wall.lineTo(f.x(a), f.y(1.4));
            wall.closePath();
            g.setPaint(new GradientPaint(0, (float) f.y(0.6), night ? WALL.darker() : WALL, 0, (float) f.y(1.1), WALL_LOW));
            g.fill(wall);
            // Window sill.
            g.setColor(FRAME_HI);
            g.fill(new java.awt.geom.Rectangle2D.Double(Math.min(f.x(a), f.x(b)), f.y(0.598), Math.abs(f.x(b) - f.x(a)), f.h * 0.012));
            // Header above the side window and a pillar between side windows.
            g.setColor(FRAME);
            g.fill(new java.awt.geom.Rectangle2D.Double(Math.min(f.x(a), f.x(b)), f.y(-0.3), Math.abs(f.x(b) - f.x(a)), f.h * 0.38));
            double p = side == 0 ? -0.55 : 1.55;
            g.fill(new java.awt.geom.Rectangle2D.Double(f.x(p) - f.w * 0.02, f.y(0.0), f.w * 0.04, f.h * 0.62));
        }
    }

    private static void windscreenFrame(Graphics2D g, Frame f, boolean night) {
        // Header (roof edge with a sun visor).
        Path2D head = new Path2D.Double();
        head.moveTo(f.x(-0.1), f.y(-0.3));
        head.lineTo(f.x(1.1), f.y(-0.3));
        head.lineTo(f.x(1.1), f.y(0.06));
        head.quadTo(f.x(0.5), f.y(0.115), f.x(-0.1), f.y(0.06));
        head.closePath();
        g.setPaint(new GradientPaint(0, (float) f.y(0.0), FRAME, 0, (float) f.y(0.1), FRAME_HI));
        g.fill(head);
        Path2D visor = new Path2D.Double();
        visor.moveTo(f.x(0.08), f.y(0.07));
        visor.lineTo(f.x(0.4), f.y(0.095));
        visor.lineTo(f.x(0.39), f.y(0.14));
        visor.lineTo(f.x(0.1), f.y(0.12));
        visor.closePath();
        g.setColor(new Color(20, 24, 28, 225));
        g.fill(visor);
        // A-pillars, angled like a raked cab front.
        for (int side = 0; side < 2; side++) {
            Path2D p = new Path2D.Double();
            double sgn = side == 0 ? 1 : -1, base = side == 0 ? 0 : 1;
            p.moveTo(f.x(base - sgn * 0.03), f.y(-0.3));
            p.lineTo(f.x(base + sgn * 0.045), f.y(-0.3));
            p.lineTo(f.x(base + sgn * 0.045), f.y(0.08));
            p.lineTo(f.x(base + sgn * 0.0), f.y(0.74));
            p.lineTo(f.x(base - sgn * 0.075), f.y(0.76));
            p.closePath();
            g.setPaint(new GradientPaint((float) f.x(base - sgn * 0.07), 0, FRAME, (float) f.x(base + sgn * 0.04), 0, FRAME_HI));
            g.fill(p);
        }
        // Thin rubber seal around the glass.
        g.setColor(new Color(8, 10, 12, 200));
        g.setStroke(new BasicStroke((float) Math.max(1.5, f.h * 0.004)));
        Path2D seal = new Path2D.Double();
        seal.moveTo(f.x(0.045), f.y(0.08));
        seal.quadTo(f.x(0.5), f.y(0.13), f.x(0.955), f.y(0.08));
        g.draw(seal);
    }

    private static void desk(Graphics2D g, Frame f, boolean night) {
        Path2D desk = new Path2D.Double();
        desk.moveTo(f.x(-0.1), f.y(0.765));
        desk.quadTo(f.x(0.5), f.y(0.655), f.x(1.1), f.y(0.765));
        desk.lineTo(f.x(1.1), f.y(1.4));
        desk.lineTo(f.x(-0.1), f.y(1.4));
        desk.closePath();
        Color top = night ? new Color(28, 33, 38) : DESK_TOP;
        g.setPaint(new GradientPaint(0, (float) f.y(0.69), top, 0, (float) f.y(1.0), DESK_LOW));
        g.fill(desk);
        java.awt.Shape oldClip=g.getClip();
        g.clip(desk);
        g.setPaint(DESK_FINISH);
        g.fill(desk);
        g.setClip(oldClip);
        // Highlight along the front edge of the glare shield.
        Path2D lip = new Path2D.Double();
        lip.moveTo(f.x(-0.1), f.y(0.765));
        lip.quadTo(f.x(0.5), f.y(0.655), f.x(1.1), f.y(0.765));
        g.setStroke(new BasicStroke((float) Math.max(2, f.h * 0.005)));
        g.setColor(new Color(120, 132, 142, night ? 70 : 130));
        g.draw(lip);
        // Shadow line where the desk meets the windscreen.
        g.setColor(new Color(0, 0, 0, 90));
        g.setStroke(new BasicStroke((float) Math.max(3, f.h * 0.01)));
        Path2D shade = new Path2D.Double();
        shade.moveTo(f.x(-0.1), f.y(0.752));
        shade.quadTo(f.x(0.5), f.y(0.642), f.x(1.1), f.y(0.752));
        g.draw(shade);
    }

    private static void wiper(Graphics2D g, Frame f) {
        g.setColor(new Color(12, 14, 16, 230));
        g.setStroke(new BasicStroke((float) Math.max(2, f.h * 0.006), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.Line2D.Double(f.x(0.18), f.y(0.715), f.x(0.44), f.y(0.676)));
        g.setStroke(new BasicStroke((float) Math.max(1, f.h * 0.003)));
        g.draw(new java.awt.geom.Line2D.Double(f.x(0.56), f.y(0.676), f.x(0.82), f.y(0.715)));
    }

    private static void bezel(Graphics2D g, double x, double y, double w, double h, double k) {
        g.setPaint(new GradientPaint((float)x,(float)y,new Color(66,77,81),(float)x,(float)(y+h),new Color(16,20,25)));
        g.fill(new RoundRectangle2D.Double(x, y, w, h, 16 * k, 16 * k));
        g.setColor(new Color(10,17,22));
        g.fill(new RoundRectangle2D.Double(x+3*k,y+3*k,w-6*k,h-6*k,12*k,12*k));
        g.setColor(new Color(70, 78, 86));
        g.setStroke(new BasicStroke((float) (1.5 * k)));
        g.draw(new RoundRectangle2D.Double(x, y, w, h, 16 * k, 16 * k));
        for(double px:new double[]{x+5*k,x+w-5*k}) for(double py:new double[]{y+5*k,y+h-5*k}) {
            g.setColor(new Color(124,137,140)); g.fill(new Ellipse2D.Double(px-k,py-k,2*k,2*k));
        }
    }

    private static void clockPanel(Graphics2D g, DriveSession s, Frame f, double top, double h, double k, boolean night) {
        double x = f.x(0.035), w = f.w * 0.1;
        bezel(g, x, top - 6 * k, w, h * 0.62, k);
        Theme.centered(g, MathUtil.clock(s.clock()), x + w / 2, top + h * 0.16, Theme.font(Font.BOLD, (float) (16 * k)), new Color(255, 190, 70));
        Theme.centered(g, "ON BOARD", x + w / 2, top + h * 0.3, Theme.font(Font.BOLD, (float) (9 * k)), Theme.MUTED);
        Theme.centered(g, String.valueOf(s.onboard()), x + w / 2, top + h * 0.45, Theme.font(Font.BOLD, (float) (18 * k)), Color.WHITE);
        // Small radio handset block under it.
        g.setColor(new Color(30, 34, 38));
        g.fill(new RoundRectangle2D.Double(x + w * 0.2, top + h * 0.7, w * 0.6, h * 0.22, 10 * k, 10 * k));
        Theme.centered(g, "RADIO", x + w / 2, top + h * 0.84, Theme.font(Font.BOLD, (float) (9 * k)), new Color(140, 150, 158));
    }

    /** The power/brake handle: a slot with notch labels and a T-handle that moves smoothly. */
    private static void lever(Graphics2D g, DriveSession s, Frame f, double lever, double k, boolean night) {
        double x = f.x(0.635), w = f.w * 0.085;
        double top = f.y(0.735), bottom = Math.min(f.h - 8 * k, f.y(0.985));
        if (bottom - top < 40) return;
        g.setColor(new Color(26, 30, 34));
        g.fill(new RoundRectangle2D.Double(x, top - 6 * k, w, bottom - top + 12 * k, 14 * k, 14 * k));
        double slotX = x + w * 0.3;
        g.setColor(new Color(6, 7, 8));
        g.fill(new RoundRectangle2D.Double(slotX - 3 * k, top + 4 * k, 6 * k, bottom - top - 8 * k, 6 * k, 6 * k));
        Font lf = Theme.font(Font.BOLD, (float) (9 * k));
        int notches = MasterController.MAX_POWER - MasterController.EMERGENCY;
        for (int n = MasterController.MAX_POWER; n >= MasterController.EMERGENCY; n--) {
            double t = (MasterController.MAX_POWER - n) / (double) notches;
            double y = top + 8 * k + t * (bottom - top - 16 * k);
            Color c = n > 0 ? new Color(110, 220, 190) : (n == 0 ? new Color(220, 220, 220) : (n == MasterController.EMERGENCY ? new Color(255, 80, 70) : new Color(240, 150, 80)));
            g.setColor(c);
            g.fill(new java.awt.geom.Rectangle2D.Double(slotX + 6 * k, y - 0.8 * k, 7 * k, 1.6 * k));
            Theme.text(g, MasterController.label(n), slotX + 16 * k, y + 3.5 * k, lf, c);
        }
        double t = (MasterController.MAX_POWER - lever) / (double) notches;
        double hy = top + 8 * k + t * (bottom - top - 16 * k);
        // Shadow, shaft and T-handle.
        g.setColor(new Color(0, 0, 0, 120));
        g.fill(new RoundRectangle2D.Double(slotX - 16 * k + 3 * k, hy - 7 * k + 5 * k, 32 * k, 14 * k, 8 * k, 8 * k));
        g.setPaint(new GradientPaint((float) (slotX - 16 * k), (float) (hy - 7 * k), new Color(210, 215, 220),
                (float) (slotX - 16 * k), (float) (hy + 7 * k), new Color(90, 96, 102)));
        g.fill(new RoundRectangle2D.Double(slotX - 16 * k, hy - 7 * k, 32 * k, 14 * k, 8 * k, 8 * k));
        g.setColor(new Color(40, 44, 48));
        g.fill(new RoundRectangle2D.Double(slotX - 4 * k, hy - 3 * k, 8 * k, 6 * k, 3 * k, 3 * k));
        Theme.centered(g, "MASTER", x + w / 2, top - 10 * k, Theme.font(Font.BOLD, (float) (9 * k)), new Color(150, 160, 168));
    }

    private static void buttons(Graphics2D g, DriveSession s, Frame f, double k, double time, boolean night) {
        Train t = s.train();
        double x = f.x(0.735), w = f.w * 0.17;
        double top = f.y(0.735), bottom = Math.min(f.h - 8 * k, f.y(0.985));
        if (bottom - top < 40) return;
        g.setColor(new Color(26, 30, 34));
        g.fill(new RoundRectangle2D.Double(x, top - 6 * k, w, bottom - top + 12 * k, 14 * k, 14 * k));
        boolean blink = ((int) (time * 2.5)) % 2 == 0;
        boolean aligned = s.phase() == Phase.RUNNING && t.isStopped() && Math.abs(s.stopError()) <= s.difficulty().stopTolerance();
        boolean canClose = s.phase() == Phase.DWELL && t.doors().isOpen() && s.exchangeComplete() && !s.isAtTerminal();
        double r = Math.min(w * 0.11, (bottom - top) * 0.13);
        double row1 = top + (bottom - top) * 0.2, row2 = top + (bottom - top) * 0.55;
        button(g, x + w * 0.18, row1, r, "OPEN", new Color(60, 220, 120), aligned && blink, k);
        button(g, x + w * 0.45, row1, r, "CLOSE", new Color(255, 180, 60), canClose && blink, k);
        button(g, x + w * 0.18, row2, r, "HORN", new Color(120, 180, 255), false, k);
        // Reverser key switch.
        double rx = x + w * 0.45, ry = row2;
        g.setColor(new Color(50, 55, 60));
        g.fill(new Ellipse2D.Double(rx - r, ry - r, r * 2, r * 2));
        double ang = t.isReverse() ? Math.toRadians(-135) : Math.toRadians(-45);
        g.setColor(new Color(220, 200, 120));
        g.setStroke(new BasicStroke((float) (3 * k), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new java.awt.geom.Line2D.Double(rx, ry, rx + Math.cos(ang) * r * 0.8, ry + Math.sin(ang) * r * 0.8));
        Theme.centered(g, t.isReverse() ? "REV" : "FWD", rx, ry + r + 12 * k, Theme.font(Font.BOLD, (float) (9 * k)), new Color(200, 205, 210));
        // Emergency stop mushroom.
        double ex = x + w * 0.78, ey = (row1 + row2) / 2, er = r * 1.45;
        g.setColor(new Color(240, 200, 40));
        g.fill(new Ellipse2D.Double(ex - er * 1.25, ey - er * 1.25, er * 2.5, er * 2.5));
        boolean eb = t.controller().isEmergency() || t.isAtpBraking();
        g.setPaint(new RadialGradientPaint(new Point2D.Double(ex - er * 0.3, ey - er * 0.3), (float) er,
                new float[] { 0f, 1f }, new Color[] { eb ? new Color(255, 120, 110) : new Color(240, 70, 60), new Color(140, 20, 20) }));
        g.fill(new Ellipse2D.Double(ex - er, ey - er, er * 2, er * 2));
        Theme.centered(g, "EMERGENCY", ex, ey + er * 1.25 + 12 * k, Theme.font(Font.BOLD, (float) (8 * k)), new Color(230, 200, 80));
        // Indicator lamps along the bottom.
        double ly = top + (bottom - top) * 0.9;
        boolean atpAlarm = s.atp().status() != Atp.Status.NORMAL;
        lamp(g, x + w * 0.15, ly, "ATP", atpAlarm ? Theme.ALERT : new Color(60, 70, 75), atpAlarm && blink, k);
        lamp(g, x + w * 0.42, ly, "DOORS", t.doors().isClosed() ? Theme.GOOD : Theme.WARN, true, k);
        boolean green = s.signalGreen() || s.signalPosition() < t.front();
        lamp(g, x + w * 0.7, ly, "SIGNAL", green ? Theme.GOOD : Theme.ALERT, true, k);
    }

    private static void button(Graphics2D g, double cx, double cy, double r, String label, Color c, boolean lit, double k) {
        g.setColor(new Color(12, 14, 16));
        g.fill(new Ellipse2D.Double(cx - r * 1.15, cy - r * 1.15, r * 2.3, r * 2.3));
        Color face = lit ? c : new Color(c.getRed() / 4, c.getGreen() / 4, c.getBlue() / 4);
        g.setPaint(new RadialGradientPaint(new Point2D.Double(cx - r * 0.3, cy - r * 0.3), (float) r, new float[] { 0f, 1f },
                new Color[] { lit ? Color.WHITE : face.brighter(), face }));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        if (lit) {
            g.setColor(new Color(c.getRed(), c.getGreen(), c.getBlue(), 70));
            g.fill(new Ellipse2D.Double(cx - r * 1.8, cy - r * 1.8, r * 3.6, r * 3.6));
        }
        Theme.centered(g, label, cx, cy + r + 12 * k, Theme.font(Font.BOLD, (float) (9 * k)), new Color(200, 205, 210));
    }

    private static void lamp(Graphics2D g, double cx, double cy, String label, Color c, boolean on, double k) {
        double r = 4.5 * k;
        g.setColor(on ? c : new Color(40, 44, 48));
        g.fill(new Ellipse2D.Double(cx - r, cy - r, r * 2, r * 2));
        Theme.text(g, label, cx + r + 4 * k, cy + 3.5 * k, Theme.font(Font.BOLD, (float) (8.5 * k)), new Color(170, 178, 184));
    }
}
