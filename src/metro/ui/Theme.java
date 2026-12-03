package metro.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;

/** Shared colours, fonts and drawing helpers for the HUD and menus. */
public final class Theme {
    private Theme() { }

    public static final Color INK = new Color(11, 21, 32, 235);
    public static final Color INK_SOLID = new Color(10, 23, 36);
    public static final Color EDGE = new Color(255, 255, 255, 46);
    public static final Color WHITE = new Color(246, 246, 242);
    public static final Color MUTED = new Color(173, 197, 207);
    public static final Color MINT = new Color(89, 221, 236);
    public static final Color RED_LINE = new Color(247, 69, 80);
    public static final Color GOLD = new Color(240, 196, 64);
    public static final Color GOOD = new Color(96, 220, 140);
    public static final Color WARN = new Color(255, 184, 64);
    public static final Color ALERT = new Color(255, 82, 72);

    private static final String FAMILY = pickFamily();

    private static String pickFamily() {
        String[] wanted = { "SF Pro Display", "Helvetica Neue", "Segoe UI", "Inter", "Roboto", "DejaVu Sans" };
        java.util.Set<String> have = new java.util.HashSet<>(java.util.Arrays.asList(
                java.awt.GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames()));
        for (String w : wanted) if (have.contains(w)) return w;
        return Font.SANS_SERIF;
    }

    public static Font font(int style, float size) { return new Font(FAMILY, style, Math.round(size)); }

    public static void smooth(Graphics2D g) {
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
    }

    /** Dark rounded card with a faint outline. */
    public static void panel(Graphics2D g, double x, double y, double w, double h, double radius) {
        RoundRectangle2D r = new RoundRectangle2D.Double(x, y, w, h, radius, radius);
        g.setColor(new Color(0, 0, 0, 60));
        g.fill(new RoundRectangle2D.Double(x + 2, y + 4, w, h, radius, radius));
        g.setPaint(new java.awt.GradientPaint((float)x,(float)y,new Color(31,50,62,235),
                (float)(x+w*.25),(float)(y+h),INK));
        g.fill(r);
        g.setColor(EDGE);
        g.setStroke(new BasicStroke(1f));
        g.draw(r);
    }

    public static int text(Graphics2D g, String s, double x, double y, Font f, Color c) {
        g.setFont(f);
        g.setColor(c);
        g.drawString(s, (float) x, (float) y);
        return g.getFontMetrics().stringWidth(s);
    }

    public static int width(Graphics2D g, String s, Font f) {
        FontMetrics fm = g.getFontMetrics(f);
        return fm.stringWidth(s);
    }

    public static void centered(Graphics2D g, String s, double cx, double y, Font f, Color c) {
        g.setFont(f);
        g.setColor(c);
        g.drawString(s, (float) (cx - g.getFontMetrics().stringWidth(s) / 2.0), (float) y);
    }

    public static void right(Graphics2D g, String s, double rx, double y, Font f, Color c) {
        g.setFont(f);
        g.setColor(c);
        g.drawString(s, (float) (rx - g.getFontMetrics().stringWidth(s)), (float) y);
    }

    /** Small key-cap style label, e.g. [D]. Returns width drawn. */
    public static int key(Graphics2D g, String k, double x, double y, float size) {
        Font f = font(Font.BOLD, size);
        int w = Math.max(width(g, k, f) + (int) (size * 0.9), (int) (size * 1.7));
        int h = (int) (size * 1.55);
        g.setColor(new Color(255, 255, 255, 34));
        g.fill(new RoundRectangle2D.Double(x, y - h + size * 0.38, w, h, 7, 7));
        g.setColor(new Color(255, 255, 255, 90));
        g.draw(new RoundRectangle2D.Double(x, y - h + size * 0.38, w, h, 7, 7));
        centered(g, k, x + w / 2.0, y, f, WHITE);
        return w;
    }
}
