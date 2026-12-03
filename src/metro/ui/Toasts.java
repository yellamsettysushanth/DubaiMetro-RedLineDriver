package metro.ui;

import metro.sim.SimListener;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Short messages that slide in at the top of the screen and fade out. */
public final class Toasts implements SimListener {
    private static final class Toast {
        final String text; final Level level; double age;
        Toast(String text, Level level) { this.text = text; this.level = level; }
    }

    private final List<Toast> toasts = new ArrayList<>();

    @Override
    public void message(String text, Level level) {
        // Avoid stacking the same message.
        for (Toast t : toasts) if (t.text.equals(text)) { t.age = 0; return; }
        toasts.add(0, new Toast(text, level));
        while (toasts.size() > 3) toasts.remove(toasts.size() - 1);
    }

    public void update(double dt) {
        for (Iterator<Toast> it = toasts.iterator(); it.hasNext(); ) {
            Toast t = it.next();
            t.age += dt;
            if (t.age > 5.5) it.remove();
        }
    }

    public void clear() { toasts.clear(); }

    public void draw(Graphics2D g, int w, double top, double scale) {
        double y = top;
        Font f = Theme.font(Font.BOLD, (float) (16 * scale));
        for (Toast t : toasts) {
            double alpha = Math.min(1, Math.min(t.age * 5, (5.5 - t.age) * 1.5));
            if (alpha <= 0) continue;
            int tw = Theme.width(g, t.text, f);
            double pw = tw + 46 * scale, ph = 38 * scale;
            double x = (w - pw) / 2;
            double slide = (1 - Math.min(1, t.age * 6)) * -12 * scale;
            java.awt.Composite old = g.getComposite();
            g.setComposite(java.awt.AlphaComposite.SrcOver.derive((float) alpha));
            Theme.panel(g, x, y + slide, pw, ph, 14 * scale);
            Color c = colour(t.level);
            g.setColor(c);
            g.fillRoundRect((int) (x + 10 * scale), (int) (y + slide + ph / 2 - 8 * scale), (int) (3 * scale), (int) (16 * scale), 3, 3);
            Theme.text(g, t.text, x + 30 * scale, y + slide + ph / 2 + 6 * scale, f, Theme.WHITE);
            g.setComposite(old);
            y += ph + 8 * scale;
        }
    }

    static Color colour(Level l) {
        switch (l) {
            case GOOD: return Theme.GOOD;
            case WARN: return Theme.WARN;
            case ALERT: return Theme.ALERT;
            default: return Theme.MINT;
        }
    }
}
