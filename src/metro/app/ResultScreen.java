package metro.app;

import metro.math.MathUtil;
import metro.sim.DriveSession;
import metro.sim.Grade;
import metro.sim.Penalty;
import metro.sim.ScoreCard;
import metro.sim.StopRecord;
import metro.ui.Theme;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.awt.image.ConvolveOp;
import java.awt.image.Kernel;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** End-of-run report card: per-station breakdown, penalties, grade and best score. */
public final class ResultScreen implements Screen {
    private final GameApp app;
    private final DriveSession session;
    private final BufferedImage background;
    private final boolean newBest;
    private final int previousBest;
    private double time;
    private Rect again, menu;

    public ResultScreen(GameApp app, DriveSession session, BufferedImage lastFrame) {
        this.app = app;
        this.session = session;
        this.background = blur(lastFrame);
        String from = session.route().station(session.fromIndex()).name();
        String to = session.route().station(session.toIndex()).name();
        previousBest = app.highScores().best(from, to, session.difficulty());
        boolean complete = session.score().records().size() == session.toIndex() - session.fromIndex();
        newBest = complete && app.highScores().submit(from, to, session.difficulty(), session.score().total(), session.score().grade());
    }

    private static BufferedImage blur(BufferedImage src) {
        if (src == null) return null;
        int w = Math.max(1, src.getWidth() / 4), h = Math.max(1, src.getHeight() / 4);
        BufferedImage small = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = small.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        float[] k = new float[25];
        java.util.Arrays.fill(k, 1 / 25f);
        return new ConvolveOp(new Kernel(5, 5, k), ConvolveOp.EDGE_NO_OP, null).filter(small, null);
    }

    @Override public void update(double dt) { time += dt; }

    @Override
    public void keyPressed(KeyEvent e) {
        if (e.getKeyCode() == KeyEvent.VK_ENTER || e.getKeyCode() == KeyEvent.VK_SPACE || e.getKeyCode() == KeyEvent.VK_R) app.showScreen(new DriveScreen(app));
        if (e.getKeyCode() == KeyEvent.VK_ESCAPE || e.getKeyCode() == KeyEvent.VK_M) app.showScreen(new MenuScreen(app));
    }

    @Override
    public void mousePressed(int x, int y) {
        if (again != null && again.contains(x, y)) app.showScreen(new DriveScreen(app));
        if (menu != null && menu.contains(x, y)) app.showScreen(new MenuScreen(app));
    }

    @Override
    public void render(Graphics2D g, int w, int h) {
        if (background != null) {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(background, 0, 0, w, h, null);
        } else {
            g.setColor(Theme.INK_SOLID);
            g.fillRect(0, 0, w, h);
        }
        g.setColor(new Color(4, 12, 18, 150));
        g.fillRect(0, 0, w, h);
        Theme.smooth(g);
        double k = MathUtil.clamp(Math.min(w / 1280.0, h / 760.0), 0.7, 1.6);
        float fade = (float) Math.min(1, time * 3);
        g.setComposite(AlphaComposite.SrcOver.derive(fade));

        ScoreCard sc = session.score();
        double pw = Math.min(w - 60 * k, 1120 * k), ph = Math.min(h - 50 * k, 690 * k);
        double x = (w - pw) / 2, y = (h - ph) / 2;
        Theme.panel(g, x, y, pw, ph, 26 * k);

        boolean complete = sc.records().size() == session.toIndex() - session.fromIndex();
        Theme.text(g, complete ? "SERVICE COMPLETE" : "RUN ENDED EARLY", x + 36 * k, y + 46 * k, Theme.font(Font.BOLD, (float) (13 * k)), Theme.MINT);
        String title = session.route().station(session.fromIndex()).name() + "  →  " + session.route().station(session.toIndex()).name();
        Font tf = Theme.font(Font.BOLD, (float) (28 * k));
        while (Theme.width(g, title, tf) > pw - 360 * k && tf.getSize() > 14) tf = tf.deriveFont(tf.getSize2D() - 1);
        Theme.text(g, title, x + 36 * k, y + 82 * k, tf, Color.WHITE);
        Theme.text(g, session.difficulty().label() + "  |  " + session.timeOfDay().label() + "  |  Red Line", x + 36 * k, y + 108 * k,
                Theme.font(Font.PLAIN, (float) (14 * k)), Theme.MUTED);

        // Grade badge.
        Grade grade = sc.grade();
        double gx = x + pw - 190 * k, gy = y + 26 * k, gs = 120 * k;
        Color gc = gradeColour(grade);
        g.setColor(new Color(gc.getRed(), gc.getGreen(), gc.getBlue(), 50));
        g.fillOval((int) gx, (int) gy, (int) gs, (int) gs);
        g.setColor(gc);
        g.setStroke(new java.awt.BasicStroke((float) (4 * k)));
        g.drawOval((int) gx, (int) gy, (int) gs, (int) gs);
        double ratio=sc.maximum()>0 ? Math.max(0,Math.min(1,sc.total()/(double)sc.maximum())) : 0;
        g.setStroke(new java.awt.BasicStroke((float)(2*k)));
        g.draw(new java.awt.geom.Arc2D.Double(gx-6*k,gy-6*k,gs+12*k,gs+12*k,90,-360*ratio,java.awt.geom.Arc2D.OPEN));
        Theme.centered(g, grade.name(), gx + gs / 2, gy + gs / 2 + 26 * k, Theme.font(Font.BOLD, (float) (72 * k)), gc);
        Theme.right(g, sc.total() + " / " + sc.maximum(), x + pw - 210 * k, y + 60 * k, Theme.font(Font.BOLD, (float) (30 * k)), Theme.GOLD);
        Theme.right(g, grade.comment(), x + pw - 210 * k, y + 86 * k, Theme.font(Font.PLAIN, (float) (14 * k)), Color.WHITE);
        String best = newBest ? "NEW PERSONAL BEST!" : (previousBest >= 0 ? "Best on this route: " + previousBest : "");
        Theme.right(g, best, x + pw - 210 * k, y + 110 * k, Theme.font(Font.BOLD, (float) (13 * k)), newBest ? Theme.GOOD : Theme.MUTED);

        // Table.
        double tx = x + 36 * k, ty = y + 170 * k;
        String[] heads = { "Station", "Arrived", "vs timetable", "Stop error", "Accuracy", "On time", "Comfort", "Penalty", "Total" };
        double[] cols = { 0, 250, 345, 455, 560, 650, 735, 820, 905 };
        Font hf = Theme.font(Font.BOLD, (float) (12 * k));
        for (int i = 0; i < heads.length; i++) Theme.text(g, heads[i], tx + cols[i] * k * (pw - 72 * k) / (980 * k), ty, hf, Theme.MUTED);
        g.setColor(new Color(255, 255, 255, 40));
        g.fillRect((int) tx, (int) (ty + 10 * k), (int) (pw - 72 * k), 1);
        Font rf = Theme.font(Font.PLAIN, (float) (15 * k));
        Font rb = Theme.font(Font.BOLD, (float) (15 * k));
        double ry = ty + 38 * k;
        List<StopRecord> recs = sc.records();
        int rowNumber=0;
        for (StopRecord r : recs) {
            if((rowNumber++&1)==0) {
                g.setColor(new Color(160,199,209,13));
                g.fill(new java.awt.geom.RoundRectangle2D.Double(tx-6*k,ry-18*k,pw-60*k,24*k,5*k,5*k));
            }
            boolean skipped = r.stopError() > 900;
            String[] cells = {
                r.station(),
                skipped ? "-" : MathUtil.clock(r.actual()),
                skipped ? "missed" : (Math.abs(r.delay()) < 1 ? "0:00" : MathUtil.delta(r.delay())),
                skipped ? "-" : String.format("%+.2f m", r.stopError()),
                String.valueOf(r.accuracy()), String.valueOf(r.punctuality()), String.valueOf(r.comfort()),
                r.penaltyPoints() == 0 ? "-" : "-" + r.penaltyPoints(), String.valueOf(r.total())
            };
            for (int i = 0; i < cells.length; i++) {
                Color c = Color.WHITE;
                if (i == 2 && !skipped) c = r.delay() > 10 ? Theme.WARN : Theme.GOOD;
                if (i == 3 && !skipped) c = Math.abs(r.stopError()) <= 0.5 ? Theme.GOOD : (Math.abs(r.stopError()) <= 1.5 ? Color.WHITE : Theme.WARN);
                if (i == 7 && r.penaltyPoints() > 0) c = Theme.ALERT;
                if (i == 8) c = Theme.GOLD;
                String text = cells[i];
                Font f = i == 0 || i == 8 ? rb : rf;
                if (i == 0) {
                    while (Theme.width(g, text, f) > 230 * k && text.length() > 4) text = text.substring(0, text.length() - 2) + "…";
                }
                Theme.text(g, text, tx + cols[i] * k * (pw - 72 * k) / (980 * k), ry, f, c);
            }
            ry += 34 * k;
        }
        if (recs.isEmpty()) {
            Theme.text(g, "No stations completed.", tx, ry, rf, Theme.MUTED);
            ry += 34 * k;
        }

        // Penalty summary.
        Map<String, int[]> sum = new LinkedHashMap<>();
        for (Penalty p : sc.allPenalties()) {
            String key = p.reason().replaceAll("\\d+ passengers", "passengers");
            int[] v = sum.computeIfAbsent(key, kk -> new int[2]);
            v[0]++; v[1] += p.points();
        }
        double py = Math.max(ry + 14 * k, y + ph - 170 * k);
        Theme.text(g, "PENALTIES", tx, py, hf, Theme.MUTED);
        py += 24 * k;
        if (sum.isEmpty()) {
            Theme.text(g, "None - clean run!", tx, py, rf, Theme.GOOD);
        } else {
            double cx = tx;
            for (Map.Entry<String, int[]> e : sum.entrySet()) {
                String s = e.getValue()[0] + "× " + e.getKey() + "  (-" + e.getValue()[1] + ")";
                int sw = Theme.width(g, s, rf);
                if (cx + sw > x + pw - 40 * k) { cx = tx; py += 24 * k; }
                Theme.text(g, s, cx, py, rf, Theme.WARN);
                cx += sw + 28 * k;
            }
        }

        // Buttons.
        double bw = 230 * k, bh = 50 * k, by = y + ph - 76 * k;
        again = new Rect(x + pw - 36 * k - bw * 2 - 16 * k, by, bw, bh);
        menu = new Rect(x + pw - 36 * k - bw, by, bw, bh);
        button(g, again, "Drive again  (Enter)", true, k);
        button(g, menu, "Main menu  (Esc)", false, k);
        g.setComposite(AlphaComposite.SrcOver);
    }

    private static void button(Graphics2D g, Rect r, String label, boolean primary, double k) {
        g.setColor(primary ? Theme.MINT : new Color(255, 255, 255, 24));
        g.fillRoundRect((int) r.x, (int) r.y, (int) r.w, (int) r.h, (int) (16 * k), (int) (16 * k));
        Theme.centered(g, label, r.x + r.w / 2, r.y + r.h / 2 + 6 * k, Theme.font(Font.BOLD, (float) (16 * k)), primary ? Theme.INK_SOLID : Color.WHITE);
    }

    static Color gradeColour(Grade g) {
        switch (g) {
            case S: return new Color(255, 214, 90);
            case A: return Theme.GOOD;
            case B: return Theme.MINT;
            case C: return Theme.WARN;
            default: return Theme.ALERT;
        }
    }
}
