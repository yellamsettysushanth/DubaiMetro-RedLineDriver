package metro.app;

import metro.render.Palette;
import metro.render.Renderer3D;
import metro.render.SkyRenderer;
import metro.sim.AutoPilot;
import metro.sim.Difficulty;
import metro.sim.DriveSession;
import metro.sim.Phase;
import metro.sim.Route;
import metro.sim.TimeOfDay;
import metro.ui.Theme;
import metro.world.SceneState;
import metro.world.World;

import java.awt.Color;
import java.awt.Font;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.geom.Path2D;

/**
 * Title screen. A computer-driven train runs along the line in the background
 * (attract mode) while the player chooses the route and options.
 */
public final class MenuScreen implements Screen {
    private static final int ROWS = 7; // options + start button

    private final GameApp app;
    private final Settings settings;
    private final Route route = DriveScreen.route();
    private World world;
    private SkyRenderer sky;
    private Palette palette;
    private DriveSession demo;
    private final AutoPilot pilot = new AutoPilot();
    private final Renderer3D renderer = new Renderer3D();
    private SceneState state;
    private final CameraRig rig = new CameraRig();
    private TimeOfDay builtFor;
    private final metro.render.FrameTarget frame = new metro.render.FrameTarget();
    private double time, camTimer, lastCameraTime;
    private int tourIndex;
    private int row = ROWS - 1;
    private final Rect[] left = new Rect[ROWS], right = new Rect[ROWS], rowRects = new Rect[ROWS];
    private Rect startButton, quitButton;

    public MenuScreen(GameApp app) {
        this.app = app;
        this.settings = app.settings();
        rig.setMode(CameraRig.Mode.CHASE);
        rebuildWorld();
    }

    private void rebuildWorld() {
        builtFor = settings.time;
        palette = Palette.of(settings.time);
        world = new World(route, palette);
        sky = new SkyRenderer(palette);
        state = new SceneState(palette);
        newDemo();
    }

    private void newDemo() {
        demo = new DriveSession(route, 1, route.stationCount() - 1, Difficulty.DRIVER, settings.time, 99);
        state.session = demo;
        // Skip the first dwell so the train is moving quickly.
        for (int i = 0; i < 20 * 40; i++) { pilot.operate(demo, 0.05); demo.update(0.05); }
    }

    @Override public void onEnter() { app.sound().idle(); }

    @Override
    public void update(double dt) {
        time += dt;
        state.time = time;
        if (builtFor != settings.time) rebuildWorld();
        double step = Math.min(dt, 0.05);
        pilot.operate(demo, step);
        demo.update(step);
        if (demo.phase() == Phase.COMPLETE) newDemo();
        world.update(dt, demo.train().front());
        camTimer += dt;
        if (camTimer > 12) {
            camTimer = 0;
            CameraRig.Mode[] tour = { CameraRig.Mode.CHASE, CameraRig.Mode.FRONT, CameraRig.Mode.TRACKSIDE, CameraRig.Mode.DRONE, CameraRig.Mode.SIDE };
            tourIndex = (tourIndex + 1) % tour.length;
            rig.setMode(tour[tourIndex]);
        }
        if (rig.mode() != CameraRig.Mode.TRACKSIDE) rig.turn(dt * 0.08);
    }

    // ------------------------------------------------------------------ input

    private void change(int r, int d) {
        int n = route.stationCount();
        switch (r) {
            case 0:
                settings.from = Math.floorMod(settings.from + d, n - 1);
                if (settings.to <= settings.from) settings.to = settings.from + 1;
                break;
            case 1:
                settings.to = settings.from + 1 + Math.floorMod(settings.to - settings.from - 1 + d, n - 1 - settings.from);
                break;
            case 2: settings.time = TimeOfDay.values()[Math.floorMod(settings.time.ordinal() + d, 3)]; break;
            case 3: settings.difficulty = Difficulty.values()[Math.floorMod(settings.difficulty.ordinal() + d, 3)]; break;
            case 4: settings.startOnFoot = !settings.startOnFoot; break;
            case 5: settings.highQuality = !settings.highQuality; break;
            default: break;
        }
        app.sound().click();
    }

    @Override
    public void keyPressed(KeyEvent e) {
        switch (e.getKeyCode()) {
            case KeyEvent.VK_UP: case KeyEvent.VK_W: row = Math.floorMod(row - 1, ROWS); break;
            case KeyEvent.VK_DOWN: case KeyEvent.VK_S: row = Math.floorMod(row + 1, ROWS); break;
            case KeyEvent.VK_LEFT: case KeyEvent.VK_A: if (row < ROWS - 1) change(row, -1); break;
            case KeyEvent.VK_RIGHT: case KeyEvent.VK_D: if (row < ROWS - 1) change(row, 1); break;
            case KeyEvent.VK_ENTER: case KeyEvent.VK_SPACE:
                if (row < ROWS - 1 && e.getKeyCode() == KeyEvent.VK_SPACE) change(row, 1);
                else start();
                break;
            case KeyEvent.VK_ESCAPE: app.quit(); break;
            default: break;
        }
    }

    private void start() { app.showScreen(new DriveScreen(app)); }

    @Override
    public void mousePressed(int x, int y) {
        for (int i = 0; i < ROWS - 1; i++) {
            if (left[i] != null && left[i].contains(x, y)) { row = i; change(i, -1); return; }
            if (right[i] != null && right[i].contains(x, y)) { row = i; change(i, 1); return; }
            if (rowRects[i] != null && rowRects[i].contains(x, y)) { row = i; change(i, 1); return; }
        }
        if (startButton != null && startButton.contains(x, y)) start();
        if (quitButton != null && quitButton.contains(x, y)) app.quit();
    }

    @Override
    public void mouseMoved(int x, int y) {
        for (int i = 0; i < ROWS - 1; i++) if (rowRects[i] != null && rowRects[i].contains(x, y)) row = i;
        if (startButton != null && startButton.contains(x, y)) row = ROWS - 1;
    }

    // ------------------------------------------------------------------ render

    @Override
    public void render(Graphics2D g, int w, int h) {
        double scale = w > 1600 ? 0.75 : 1.0;
        int sw = (int) (w * scale), sh = (int) (h * scale);
        frame.ensure(sw, sh, Renderer3D.bandCount());
        renderer.setHighQuality(settings.highQuality);
        rig.apply(renderer.camera(),route,demo.train(),time,Math.max(0,time-lastCameraTime));
        lastCameraTime=time;
        renderer.begin(sw, sh, palette);
        state.hidePlayerTrain = false;
        palette.setElapsed(time);
        sky.setTime(time);
        sky.prepare(renderer.camera());
        world.render(renderer, state);
        renderer.flush(frame, bg -> sky.draw(bg, renderer.camera()), null);
        frame.drawTo(g, w, h);
        Theme.smooth(g);

        double k = Math.max(0.75, Math.min(w / 1280.0, h / 760.0));
        // Left shade for legibility.
        g.setPaint(new GradientPaint(0, 0, new Color(7, 19, 32, 249), (float) (940 * k), 0, new Color(6, 16, 22, 0)));
        g.fillRect(0, 0, w, h);

        double x = 56 * k, y = 46 * k;
        // Title.
        g.setColor(Theme.RED_LINE);
        g.fillRoundRect((int) x, (int) y, (int) (110 * k), (int) (30 * k), (int) (10 * k), (int) (10 * k));
        Theme.centered(g, "RED LINE", x + 55 * k, y + 21 * k, Theme.font(Font.BOLD, (float) (14 * k)), Color.WHITE);
        Theme.text(g, "Dubai Metro", x, y + 86 * k, Theme.font(Font.BOLD, (float) (54 * k)), Color.WHITE);
        g.setColor(new Color(138,187,197,140));
        g.fillRect((int)x,(int)(y+148*k),(int)(138*k),Math.max(1,(int)k));
        Theme.text(g, "Red Line Driver", x, y + 136 * k, Theme.font(Font.BOLD, (float) (40 * k)), Theme.MINT);
        Theme.text(g, "Drive the metro along Sheikh Zayed Road. Stop on the marker, keep to time, ride smooth.",
                x, y + 172 * k, Theme.font(Font.PLAIN, (float) (15 * k)), new Color(220, 232, 236));

        // Options.
        String[] labels = { "From", "To", "Time of day", "Difficulty", "Start", "Graphics" };
        String[] values = {
            route.station(settings.from).name(),
            route.station(settings.to).name(),
            settings.time.label(),
            settings.difficulty.label(),
            settings.startOnFoot ? "On foot on the platform" : "In the cab",
            settings.highQuality ? "High · cinematic lighting" : "Fast",
        };
        double oy = y + 206 * k, rw = 560 * k, rh = 44 * k;
        Font lf = Theme.font(Font.BOLD, (float) (13 * k)), vf = Theme.font(Font.BOLD, (float) (18 * k));
        for (int i = 0; i < labels.length; i++) {
            double ry = oy + i * (rh + 8 * k);
            rowRects[i] = new Rect(x, ry, rw, rh);
            boolean sel = row == i;
            g.setColor(sel ? new Color(77, 206, 222, 66) : new Color(14, 31, 45, 211));
            g.fillRoundRect((int) x, (int) ry, (int) rw, (int) rh, (int) (14 * k), (int) (14 * k));
            if (sel) {
                g.setColor(Theme.MINT);
                g.drawRoundRect((int) x, (int) ry, (int) rw, (int) rh, (int) (14 * k), (int) (14 * k));
            }
            Theme.text(g, labels[i].toUpperCase(), x + 20 * k, ry + 28 * k, lf, sel ? Theme.MINT : Theme.MUTED);
            double vx = x + 170 * k;
            left[i] = new Rect(vx - 6 * k, ry, 34 * k, rh);
            right[i] = new Rect(x + rw - 40 * k, ry, 34 * k, rh);
            arrow(g, vx + 10 * k, ry + rh / 2, -1, k, sel);
            arrow(g, x + rw - 22 * k, ry + rh / 2, 1, k, sel);
            Theme.text(g, values[i], vx + 34 * k, ry + 29 * k, vf, Color.WHITE);
        }
        double iy = oy + labels.length * (rh + 8 * k) + 4 * k;
        int stops = settings.to - settings.from;
        String info = stops + (stops == 1 ? " station stop" : " station stops") + "   |   " + settings.difficulty.description();
        Theme.text(g, info, x + 4 * k, iy + 14 * k, Theme.font(Font.PLAIN, (float) (14 * k)), new Color(210, 224, 228));
        String from = route.station(settings.from).name(), to = route.station(settings.to).name();
        int best = app.highScores().best(from, to, settings.difficulty);
        String bestText = best >= 0 ? "Your best on this route: " + best + "  (grade " + app.highScores().bestGrade(from, to, settings.difficulty) + ")" : "No score on this route yet";
        Theme.text(g, bestText, x + 4 * k, iy + 38 * k, Theme.font(Font.BOLD, (float) (14 * k)), Theme.GOLD);

        // Buttons.
        double by = iy + 56 * k;
        startButton = new Rect(x, by, 300 * k, 56 * k);
        boolean sel = row == ROWS - 1;
        float pulse = (float) (0.5 + 0.5 * Math.sin(time * 4));
        g.setColor(sel ? new Color(85 + (int) (20 * pulse), 220, 234) : new Color(90, 211, 226, 215));
        g.fillRoundRect((int) startButton.x, (int) startButton.y, (int) startButton.w, (int) startButton.h, (int) (18 * k), (int) (18 * k));
        Theme.centered(g, "START SHIFT   ⏎", startButton.x + startButton.w / 2, by + 39 * k, Theme.font(Font.BOLD, (float) (20 * k)), Theme.INK_SOLID);
        quitButton = new Rect(x + 316 * k, by, 150 * k, 56 * k);
        g.setColor(new Color(255, 255, 255, 30));
        g.fillRoundRect((int) quitButton.x, (int) quitButton.y, (int) quitButton.w, (int) quitButton.h, (int) (18 * k), (int) (18 * k));
        Theme.centered(g, "Quit", quitButton.x + quitButton.w / 2, by + 35 * k, Theme.font(Font.BOLD, (float) (18 * k)), Color.WHITE);

        Theme.text(g, "↑ ↓ choose   ← → change   Enter start   |   In game: H for help",
                x, h - 30 * k, Theme.font(Font.PLAIN, (float) (13 * k)), new Color(200, 214, 218));
        Theme.right(g, "OOP mini project  |  Java " + System.getProperty("java.specification.version") + "  |  no external libraries",
                w - 30 * k, h - 18 * k, Theme.font(Font.PLAIN, (float) (12 * k)), new Color(200, 214, 218, 170));
    }

    private static void arrow(Graphics2D g, double cx, double cy, int dir, double k, boolean sel) {
        Path2D p = new Path2D.Double();
        p.moveTo(cx - dir * 5 * k, cy - 8 * k);
        p.lineTo(cx + dir * 6 * k, cy);
        p.lineTo(cx - dir * 5 * k, cy + 8 * k);
        p.closePath();
        g.setColor(sel ? Theme.MINT : new Color(255, 255, 255, 120));
        g.fill(p);
    }
}
