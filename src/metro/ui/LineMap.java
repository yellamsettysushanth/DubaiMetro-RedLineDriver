package metro.ui;

import metro.sim.Route;
import metro.sim.Station;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;

/** Line diagram of the Red Line section: a compact strip for the HUD and a full-screen map. */
public final class LineMap {
    private LineMap() { }

    private static double progress(Route route, double s) {
        double a = route.station(0).stopPosition(), b = route.station(route.stationCount() - 1).stopPosition();
        return Math.max(0, Math.min(1, (s - a) / (b - a)));
    }

    /** Compact horizontal strip: stations of this run, with the train's position. */
    public static void strip(Graphics2D g, Route route, int from, int to, double trainS, double x, double y, double w, double scale) {
        double a = route.station(from).stopPosition(), b = route.station(to).stopPosition();
        g.setStroke(new BasicStroke((float) (5 * scale), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(Theme.RED_LINE);
        g.draw(new Line2D.Double(x, y, x + w, y));
        double t = Math.max(0, Math.min(1, (trainS - a) / (b - a)));
        g.setColor(Theme.MINT);
        g.draw(new Line2D.Double(x, y, x + w * t, y));
        Font f = Theme.font(Font.BOLD, (float) (11 * scale));
        for (int i = from; i <= to; i++) {
            double px = x + w * (route.station(i).stopPosition() - a) / (b - a);
            boolean passed = trainS >= route.station(i).stopPosition() - 3;
            g.setColor(passed ? new Color(255, 255, 255) : Theme.INK_SOLID);
            double r = 6 * scale;
            g.fill(new Ellipse2D.Double(px - r, y - r, r * 2, r * 2));
            g.setStroke(new BasicStroke((float) (2.5 * scale)));
            g.setColor(Theme.WHITE);
            g.draw(new Ellipse2D.Double(px - r, y - r, r * 2, r * 2));
            String name = shortName(route.station(i).name());
            boolean above = (i - from) % 2 == 0;
            int nw = Theme.width(g, name, f);
            double tx = Math.max(x - 10 * scale, Math.min(x + w - nw + 10 * scale, px - nw / 2.0));
            Theme.text(g, name, tx, above ? y - 12 * scale : y + 22 * scale, f, Theme.MUTED);
        }
        double px = x + w * t;
        double r = 7.5 * scale;
        g.setColor(new Color(89,221,236,65));
        g.fill(new Ellipse2D.Double(px-r*1.5,y-r*1.5,r*3,r*3));
        g.setColor(Theme.MINT);
        g.fill(new Ellipse2D.Double(px - r, y - r, r * 2, r * 2));
        g.setColor(Theme.INK_SOLID);
        g.setStroke(new BasicStroke((float) (2.5 * scale)));
        g.draw(new Ellipse2D.Double(px - r, y - r, r * 2, r * 2));
    }

    public static String shortName(String n) {
        if (n.startsWith("Burj Khalifa")) return "Burj Khalifa";
        if (n.startsWith("Mall of the")) return "MoE";
        if (n.startsWith("World Trade")) return "WTC";
        if (n.startsWith("Financial")) return "Financial C.";
        if (n.startsWith("Emirates Towers")) return "Emirates Twr";
        return n;
    }

    /** Full map overlay: the whole section drawn diagonally like the network map. */
    public static void full(Graphics2D g, Route route, int from, int to, double trainS, int w, int h, double scale) {
        g.setColor(new Color(4, 12, 18, 200));
        g.fillRect(0, 0, w, h);
        double pw = Math.min(w - 80 * scale, 1000 * scale), ph = Math.min(h - 80 * scale, 620 * scale);
        double px = (w - pw) / 2, py = (h - ph) / 2;
        g.setColor(new Color(229, 237, 237));
        g.fillRoundRect((int) px, (int) py, (int) pw, (int) ph, (int) (24 * scale), (int) (24 * scale));
        // Coastline hint.
        g.setColor(new Color(172, 210, 216));
        int[] cx = { (int) px, (int) (px + pw * 0.55), (int) px };
        int[] cy = { (int) py + (int) (24 * scale), (int) py + (int) (24 * scale), (int) (py + ph * 0.75) };
        g.fillPolygon(cx, cy, 3);
        Theme.text(g, "ARABIAN GULF", px + 30 * scale, py + 60 * scale, Theme.font(Font.BOLD, (float) (13 * scale)), new Color(120, 160, 175));
        Theme.text(g, "Dubai Metro  -  Red Line", px + pw - 290 * scale, py + 46 * scale, Theme.font(Font.BOLD, (float) (22 * scale)), new Color(30, 40, 46));
        Theme.text(g, "Max  to  Mall of the Emirates  (Sheikh Zayed Road)", px + pw - 400 * scale, py + 70 * scale, Theme.font(Font.PLAIN, (float) (14 * scale)), new Color(90, 100, 106));

        double x0 = px + pw * 0.82, y0 = py + ph * 0.2, x1 = px + pw * 0.16, y1 = py + ph * 0.88;
        g.setStroke(new BasicStroke((float) (11 * scale), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.setColor(Theme.RED_LINE);
        g.draw(new Line2D.Double(x0, y0, x1, y1));
        Font f = Theme.font(Font.BOLD, (float) (15 * scale));
        Font small = Theme.font(Font.PLAIN, (float) (12 * scale));
        for (int i = 0; i < route.stationCount(); i++) {
            Station st = route.station(i);
            double t = progress(route, st.stopPosition());
            double sx = x0 + (x1 - x0) * t, sy = y0 + (y1 - y0) * t;
            boolean inRun = i >= from && i <= to;
            double r = (inRun ? 10 : 8) * scale;
            g.setColor(Color.WHITE);
            g.fill(new Ellipse2D.Double(sx - r, sy - r, r * 2, r * 2));
            g.setStroke(new BasicStroke((float) (3.5 * scale)));
            g.setColor(inRun ? new Color(30, 40, 46) : new Color(150, 150, 150));
            g.draw(new Ellipse2D.Double(sx - r, sy - r, r * 2, r * 2));
            int nw = Theme.text(g, st.name(), sx + 18 * scale, sy + 5 * scale, f, inRun ? new Color(25, 30, 35) : new Color(130, 130, 130));
            if (i == from) Theme.text(g, "  START", sx + 18 * scale + nw, sy + 5 * scale, small, new Color(20, 120, 100));
            if (i == to) Theme.text(g, "  END", sx + 18 * scale + nw, sy + 5 * scale, small, new Color(200, 40, 50));
        }
        double t = progress(route, trainS);
        double tx = x0 + (x1 - x0) * t, ty = y0 + (y1 - y0) * t;
        double r = 13 * scale;
        g.setColor(new Color(20, 160, 140));
        g.fill(new Ellipse2D.Double(tx - r, ty - r, r * 2, r * 2));
        g.setColor(Color.WHITE);
        g.setStroke(new BasicStroke((float) (3 * scale)));
        g.draw(new Ellipse2D.Double(tx - r, ty - r, r * 2, r * 2));
        Theme.text(g, "You are here", tx - 120 * scale, ty - 18 * scale, Theme.font(Font.BOLD, (float) (13 * scale)), new Color(20, 120, 100));
        Theme.centered(g, "Press M to close", w / 2.0, py + ph - 18 * scale, small, new Color(90, 100, 106));
    }
}
