package metro.app;

import metro.audio.SoundEngine;
import metro.math.MathUtil;
import metro.math.Vec3;
import metro.render.Camera;
import metro.render.FrameTarget;
import metro.render.Palette;
import metro.render.Renderer3D;
import metro.render.SkyRenderer;
import metro.sim.Atp;
import metro.sim.DriveSession;
import metro.sim.Phase;
import metro.sim.Route;
import metro.sim.RouteFactory;
import metro.sim.SimListener;
import metro.sim.Train;
import metro.ui.CabDashboard;
import metro.ui.Hud;
import metro.ui.LineMap;
import metro.ui.Theme;
import metro.ui.Toasts;
import metro.world.SceneState;
import metro.world.World;

import java.awt.AlphaComposite;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.MultipleGradientPaint;
import java.awt.RadialGradientPaint;
import java.awt.RenderingHints;
import java.awt.event.KeyEvent;
import java.awt.geom.Point2D;
import java.awt.image.BufferedImage;

/** The main game screen: walking to the cab, then driving the service. */
public final class DriveScreen implements Screen {
    private static Route sharedRoute;

    private final GameApp app;
    private final Settings settings;
    private final Route route;
    private final DriveSession session;
    private final World world;
    private final Palette palette;
    private final SkyRenderer sky;
    private final Renderer3D renderer = new Renderer3D();
    private final SceneState state;
    private final CameraRig rig = new CameraRig();
    private final Toasts toasts = new Toasts();
    private final SoundEngine sound;
    private Walker walker;
    private double boarding = -1;
    private double lastCameraTime;
    private final CameraRig seat=new CameraRig();
    private final Camera seatCamera=new Camera();

    private double time;
    private boolean paused, help, map, showFps;
    private int pauseIndex;
    private double completeTimer;
    private double repeatTimer;
    private double leverShown = -4;
    private int repeatDir;
    private final FrameTarget frame = new FrameTarget();
    private BufferedImage vignette;
    private double renderScale = 1.0;
    private double frameMs = 16;
    private double scaleCooldown = 2;
    private Rect[] pauseButtons = new Rect[0];

    private static final String[] PAUSE_ITEMS = { "Resume", "Restart run", "End run and see score", "Main menu", "Quit game" };

    static Route route() {
        if (sharedRoute == null) sharedRoute = RouteFactory.redLine();
        return sharedRoute;
    }

    public DriveScreen(GameApp app) {
        this.app = app;
        this.settings = app.settings();
        this.route = route();
        this.palette = Palette.of(settings.time);
        this.session = new DriveSession(route, settings.from, settings.to, settings.difficulty, settings.time, System.nanoTime());
        this.world = new World(route, palette);
        this.sky = new SkyRenderer(palette);
        this.state = new SceneState(palette);
        this.state.session = session;
        this.sound = app.sound();
        renderer.setHighQuality(settings.highQuality);
        if (settings.startOnFoot) walker = new Walker(route, route.station(settings.from));
        session.addListener(toasts);
        session.addListener(sound);
        session.addListener(new SimListener() {
            @Override public void serviceComplete() { completeTimer = 0.001; }
        });
    }

    @Override
    public void onEnter() {
        sound.setEnabled(settings.sound);
        sound.start();
        if (walker != null) {
            toasts.message("Your shift starts at " + route.station(settings.from).name() + ". Walk to the front of the train.", SimListener.Level.INFO);
        } else {
            toasts.message("Passengers are boarding. Close the doors with D when boarding finishes.", SimListener.Level.INFO);
        }
    }

    @Override
    public void onExit() { sound.idle(); }

    private boolean frozen() { return paused || help || map; }

    // ------------------------------------------------------------------ update

    @Override
    public void update(double dt) {
        if (frozen()) { sound.idle(); return; }
        time += dt;
        state.time = time;
        toasts.update(dt);
        Train train = session.train();
        if (walker != null) {
            if (boarding < 0) walker.update(dt, app.input());
            else {
                boarding += dt / 1.3;
                if (boarding >= 1) {
                    walker = null;
                    boarding = -1;
                    toasts.message("In the cab. Wait for boarding to finish, then press D to close the doors.", SimListener.Level.GOOD);
                }
            }
            world.update(dt, train.front());
            sound.setTrain(0, 0, 0, false);
            return;
        }
        // Held handle keys repeat.
        Input in = app.input();
        int dir = (in.isDown(KeyEvent.VK_W) || in.isDown(KeyEvent.VK_UP)) ? 1 : ((in.isDown(KeyEvent.VK_S) || in.isDown(KeyEvent.VK_DOWN)) ? -1 : 0);
        if (dir != 0 && dir == repeatDir) {
            repeatTimer -= dt;
            if (repeatTimer <= 0) { step(dir); repeatTimer = 0.16; }
        } else {
            repeatDir = 0;
        }
        // Camera angle and zoom from the keyboard (held keys).
        if (in.isDown(KeyEvent.VK_LEFT) || in.isDown(KeyEvent.VK_Q)) rig.turn(-dt * 1.4);
        if (in.isDown(KeyEvent.VK_RIGHT) || in.isDown(KeyEvent.VK_E)) rig.turn(dt * 1.4);
        if (in.isDown(KeyEvent.VK_X)) rig.tilt(dt * 0.9);
        if (in.isDown(KeyEvent.VK_Z)) rig.tilt(-dt * 0.9);
        if (in.isDown(KeyEvent.VK_EQUALS) || in.isDown(KeyEvent.VK_PLUS) || in.isDown(KeyEvent.VK_ADD)) rig.zoom(-dt * 6);
        if (in.isDown(KeyEvent.VK_MINUS) || in.isDown(KeyEvent.VK_SUBTRACT)) rig.zoom(dt * 6);

        session.update(dt);
        world.update(dt, train.front());
        leverShown += (train.controller().notch() - leverShown) * Math.min(1, dt * 14);
        Atp.Status atp = session.atp().status();
        sound.setAlarm(atp != Atp.Status.NORMAL && session.phase() == Phase.RUNNING);
        sound.setTrain(train.speed(), train.tractionInterlock() ? 0 : train.controller().powerFraction(),
                train.controller().isEmergency() || train.isAtpBraking() ? 1 : train.controller().brakeFraction(),
                rig.mode() == CameraRig.Mode.CAB);
        if (completeTimer > 0) {
            completeTimer += dt;
            if (completeTimer > 3.0) finish();
        }
    }

    private void step(int dir) {
        if (dir > 0) session.notchUp(); else session.notchDown();
        sound.click();
    }

    private void finish() {
        sound.idle();
        app.showScreen(new ResultScreen(app, session, frame.snapshot()));
    }

    // ------------------------------------------------------------------ input

    @Override
    public void keyPressed(KeyEvent e) {
        int k = e.getKeyCode();
        if (paused) { pauseKey(k); return; }
        if (help) { if (k == KeyEvent.VK_H || k == KeyEvent.VK_ESCAPE || k == KeyEvent.VK_ENTER) help = false; return; }
        if (map) { if (k == KeyEvent.VK_M || k == KeyEvent.VK_ESCAPE) map = false; return; }
        switch (k) {
            case KeyEvent.VK_ESCAPE: case KeyEvent.VK_P: paused = true; pauseIndex = 0; return;
            case KeyEvent.VK_H: help = true; return;
            case KeyEvent.VK_M: map = true; return;
            case KeyEvent.VK_F3: showFps = !showFps; return;
            case KeyEvent.VK_G:
                settings.highQuality = !settings.highQuality;
                renderer.setHighQuality(settings.highQuality);
                toasts.message("Graphics: " + (settings.highQuality ? "High (smooth edges)" : "Fast"), SimListener.Level.INFO);
                return;
            case KeyEvent.VK_V:
                settings.sound = !settings.sound;
                sound.setEnabled(settings.sound);
                toasts.message("Sound " + (settings.sound ? "on" : "off"), SimListener.Level.INFO);
                return;
            default: break;
        }
        if (walker != null) {
            if (boarding >= 0) return;
            if (k == KeyEvent.VK_E && walker.canBoard()) { boarding = 0; sound.click(); }
            else if (k == KeyEvent.VK_E) toasts.message("Get closer to the cab door at the front of the train", SimListener.Level.INFO);
            else if (k == KeyEvent.VK_ENTER) { walker = null; boarding = -1; }
            return;
        }
        switch (k) {
            case KeyEvent.VK_W: case KeyEvent.VK_UP: step(1); repeatDir = 1; repeatTimer = 0.35; break;
            case KeyEvent.VK_S: case KeyEvent.VK_DOWN: step(-1); repeatDir = -1; repeatTimer = 0.35; break;
            case KeyEvent.VK_SPACE: session.emergencyBrake(); break;
            case KeyEvent.VK_N: if (session.phase() != Phase.COMPLETE) { session.train().controller().set(0); sound.click(); } break;
            case KeyEvent.VK_D: session.toggleDoors(); break;
            case KeyEvent.VK_R: session.toggleReverser(); break;
            case KeyEvent.VK_B: session.horn(); break;
            case KeyEvent.VK_C: rig.next(); cameraToast(); break;
            case KeyEvent.VK_1: case KeyEvent.VK_NUMPAD1: rig.setMode(CameraRig.Mode.CAB); cameraToast(); break;
            case KeyEvent.VK_2: case KeyEvent.VK_NUMPAD2: rig.setMode(CameraRig.Mode.CHASE); cameraToast(); break;
            case KeyEvent.VK_3: case KeyEvent.VK_NUMPAD3: rig.setMode(CameraRig.Mode.SIDE); cameraToast(); break;
            case KeyEvent.VK_4: case KeyEvent.VK_NUMPAD4: rig.setMode(CameraRig.Mode.FRONT); cameraToast(); break;
            case KeyEvent.VK_5: case KeyEvent.VK_NUMPAD5: rig.setMode(CameraRig.Mode.DRONE); cameraToast(); break;
            case KeyEvent.VK_6: case KeyEvent.VK_NUMPAD6: rig.setMode(CameraRig.Mode.TRACKSIDE); cameraToast(); break;
            case KeyEvent.VK_0: case KeyEvent.VK_NUMPAD0: case KeyEvent.VK_HOME:
                rig.reset();
                toasts.message("Camera angle reset", SimListener.Level.INFO);
                break;
            default: break;
        }
    }

    private void cameraToast() {
        CameraRig.Mode m = rig.mode();
        toasts.message("Camera " + m.key + "/6: " + m.label + "  -  drag or Q/E turn, Z/X tilt, scroll or +/- zoom, 0 reset",
                SimListener.Level.INFO);
    }

    private void pauseKey(int k) {
        if (k == KeyEvent.VK_ESCAPE || k == KeyEvent.VK_P) { paused = false; return; }
        if (k == KeyEvent.VK_UP || k == KeyEvent.VK_W) pauseIndex = (pauseIndex + PAUSE_ITEMS.length - 1) % PAUSE_ITEMS.length;
        if (k == KeyEvent.VK_DOWN || k == KeyEvent.VK_S) pauseIndex = (pauseIndex + 1) % PAUSE_ITEMS.length;
        if (k == KeyEvent.VK_ENTER || k == KeyEvent.VK_SPACE) choosePause(pauseIndex);
    }

    private void choosePause(int i) {
        switch (i) {
            case 0: paused = false; break;
            case 1: app.showScreen(new DriveScreen(app)); break;
            case 2: finish(); break;
            case 3: app.showScreen(new MenuScreen(app)); break;
            default: app.quit();
        }
    }

    @Override
    public void mousePressed(int x, int y) {
        if (paused) {
            for (int i = 0; i < pauseButtons.length; i++) if (pauseButtons[i] != null && pauseButtons[i].contains(x, y)) choosePause(i);
            return;
        }
        if (map) map = false;
        if (help) help = false;
    }

    @Override
    public void mouseMoved(int x, int y) {
        if (paused) for (int i = 0; i < pauseButtons.length; i++) if (pauseButtons[i] != null && pauseButtons[i].contains(x, y)) pauseIndex = i;
    }

    @Override
    public void mouseDragged(int dx, int dy) {
        if (frozen()) return;
        if (walker != null && boarding < 0) walker.look(dx, dy);
        else rig.drag(dx, dy);
    }

    @Override public void mouseWheel(double amount) { rig.zoom(amount); }
    @Override public void focusLost() { if (walker == null && session.phase() != Phase.COMPLETE) paused = true; }

    // ------------------------------------------------------------------ render

    private boolean reportedError;

    @Override
    public void render(Graphics2D g, int w, int h) {
        try {
            renderFrame(g, w, h);
        } catch (RuntimeException e) {
            // Never leave the window blank: show the last good frame and report the problem once.
            if (!reportedError) { reportedError = true; e.printStackTrace(); }
            if (frame.count() > 0) frame.drawTo(g, w, h);
        }
    }

    private void renderFrame(Graphics2D g, int w, int h) {
        long t0 = System.nanoTime();
        int sw = Math.max(320, (int) (w * renderScale)), sh = Math.max(200, (int) (h * renderScale));
        frame.ensure(sw, sh, Renderer3D.bandCount());
        Camera cam = renderer.camera();
        Train train = session.train();
        double cameraDt=Math.max(0,time-lastCameraTime);
        lastCameraTime=time;
        double cockpitOpacity=0;
        state.onFoot=walker!=null;
        if (walker != null && boarding < 0) {
            walker.apply(cam);
            rig.seed(cam);
            state.hidePlayerTrain = false;
        } else if (walker != null) {
            // Glide from the platform into the driver's seat.
            seat.apply(seatCamera,route,train,time,cameraDt);
            Vec3 to=new Vec3(seatCamera.x,seatCamera.y,seatCamera.z);
            double toYaw=seatCamera.yaw,toPitch=seatCamera.pitch;
            Vec3 from = walker.eye();
            double t = MathUtil.smoothstep(0, 1, boarding);
            double yawFrom = walker.yawWorld();
            double dyaw = Math.atan2(Math.sin(toYaw - yawFrom), Math.cos(toYaw - yawFrom));
            cam.set(MathUtil.lerp(from.x, to.x, t), MathUtil.lerp(from.y, to.y, t) + Math.sin(t * Math.PI) * 0.4, MathUtil.lerp(from.z, to.z, t),
                    yawFrom + dyaw * t, MathUtil.lerp(walker.pitch(), toPitch, t));
            rig.seed(cam);
            state.hidePlayerTrain = CameraMotion.inBody(cam,route,train.front());
        } else {
            rig.apply(cam,route,train,time,cameraDt);
            boolean inCab = rig.mode() == CameraRig.Mode.CAB;
            state.hidePlayerTrain=CameraMotion.inBody(cam,route,train.front());
            if(inCab) {
                Vec3 eye=route.track().point(train.front()-1.05,Route.PLAYER_TRACK,2.95);
                double distance=Math.sqrt(Math.pow(cam.x-eye.x,2)+Math.pow(cam.y-eye.y,2)+Math.pow(cam.z-eye.z,2));
                cockpitOpacity=1-MathUtil.smoothstep(.16,1.35,distance);
            }
        }
        renderer.begin(sw, sh, palette); // camera set above; re-run setup with final pose
        palette.setElapsed(time);
        sky.setTime(time);
        sky.prepare(cam);
        ensureVignette(sw, sh);
        world.render(renderer, state);
        renderer.flush(frame, bg -> sky.draw(bg, cam), fx -> postEffects(fx, sw, sh));
        frame.drawTo(g, w, h);
        Theme.smooth(g);

        double k = Hud.scale(w, h);
        if (walker != null) {
            if (boarding < 0) Hud.walkCard(g, route.station(settings.from), walker.distanceToCab(), walker.canBoard(), w, h, time);
        } else {
            boolean cabView = rig.mode() == CameraRig.Mode.CAB;
            if(cabView && cockpitOpacity>0) {
                java.awt.Composite saved=g.getComposite();
                g.setComposite(AlphaComposite.SrcOver.derive((float)cockpitOpacity));
                CabDashboard.draw(g,w,h,session,rig.lookYaw(),rig.lookPitch(),leverShown,time,palette.night);
                g.setComposite(saved);
            }
            Hud.draw(g, session, w, h, rig.mode().label, time, cabView);
            if (session.atp().status() == Atp.Status.INTERVENTION || train.controller().isEmergency() && !train.isStopped()) {
                g.setColor(new Color(255, 40, 40, (int) (40 + 30 * Math.sin(time * 10))));
                g.setStroke(new java.awt.BasicStroke((float) (10 * k)));
                g.drawRect(0, 0, w, h);
            }
        }
        toasts.draw(g, w, walker != null ? 130 * k : 150 * k, k);
        if (map) LineMap.full(g, route, settings.from, settings.to, train.front(), w, h, k);
        if (help) drawHelp(g, w, h, k);
        if (paused) drawPause(g, w, h, k);
        if (completeTimer > 0) {
            float a = (float) Math.min(0.7, completeTimer / 3.0);
            g.setComposite(AlphaComposite.SrcOver.derive(a));
            g.setColor(Color.BLACK);
            g.fillRect(0, 0, w, h);
            g.setComposite(AlphaComposite.SrcOver);
        }
        if (showFps) {
            Theme.text(g, String.format("%.0f fps  |  %.1f ms  |  %d polys  |  scale %.2f", app.fps(), frameMs, renderer.lastPolyCount(), renderScale),
                    10, h - 30 * k, Theme.font(Font.PLAIN, 12), Color.WHITE);
        }
        adaptResolution((System.nanoTime() - t0) / 1e6);
    }

    /** Keeps the frame rate up on slower machines by lowering the 3D resolution a little. */
    private void adaptResolution(double ms) {
        frameMs = frameMs * 0.92 + ms * 0.08;
        scaleCooldown -= ms / 1000.0 + 1 / 60.0;
        if (scaleCooldown > 0) return;
        // Change in steps of 0.1 at most every 3 seconds, so the picture does not flicker between sizes.
        if (frameMs > 17.2 && renderScale > 0.6) { renderScale = Math.max(0.6, renderScale - 0.1); scaleCooldown = 3; }
        else if (frameMs < 11.8 && renderScale < 1.0) { renderScale = Math.min(1.0, renderScale + 0.1); scaleCooldown = 3; }
    }

    private void ensureVignette(int w, int h) {
        if (vignette == null || vignette.getWidth() != w || vignette.getHeight() != h) {
            vignette = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
            Graphics2D vg = vignette.createGraphics();
            float r = (float) Math.hypot(w, h) * 0.62f;
            vg.setPaint(new RadialGradientPaint(new Point2D.Double(w / 2.0, h * 0.45), r, new float[] { 0.55f, 1f },
                    new Color[] { new Color(0, 0, 0, 0), new Color(0, 0, 0, 120) }, MultipleGradientPaint.CycleMethod.NO_CYCLE));
            vg.fillRect(0, 0, w, h);
            vg.dispose();
        }
    }

    private void postEffects(Graphics2D g, int w, int h) {
        g.drawImage(vignette, 0, 0, null);
        if (palette.time == metro.sim.TimeOfDay.SUNSET) {
            g.setColor(new Color(255, 140, 60, 18));
            g.fillRect(0, 0, w, h);
        } else if (palette.night) {
            g.setColor(new Color(40, 60, 140, 16));
            g.fillRect(0, 0, w, h);
        }
    }

    private void drawHelp(Graphics2D g, int w, int h, double k) {
        g.setColor(new Color(0, 0, 0, 150));
        g.fillRect(0, 0, w, h);
        double pw = 880 * k, ph = 680 * k, x = (w - pw) / 2, y = (h - ph) / 2;
        Theme.panel(g, x, y, pw, ph, 24 * k);
        Theme.text(g, "How to drive", x + 32 * k, y + 52 * k, Theme.font(Font.BOLD, (float) (28 * k)), Color.WHITE);
        String[][] rows = {
            { "W / ↑", "Move the handle one notch toward power (P1-P4)" },
            { "S / ↓", "Move the handle toward brake (B1-B7). Hold to keep moving" },
            { "N", "Handle to neutral (coast)" },
            { "Space", "Emergency brake (costs comfort points)" },
            { "D", "Open the doors when stopped on the marker / close them after boarding" },
            { "R", "Reverser (only when stopped) - back up if you overrun" },
            { "B", "Horn" },
            { "1-6  /  C", "Camera: Cab, Chase, Side, Front, Drone, Trackside  /  next camera" },
            { "Drag  Q/E  Z/X", "Change the viewing angle: turn left/right, tilt up/down" },
            { "Wheel  +/-   0", "Zoom in/out   -   reset the angle" },
            { "M  /  G  /  V", "Line map  /  graphics quality  /  sound on-off" },
        };
        double ry = y + 100 * k;
        for (String[] r : rows) {
            Theme.text(g, r[0], x + 40 * k, ry, Theme.font(Font.BOLD, (float) (16 * k)), Theme.MINT);
            Theme.text(g, r[1], x + 230 * k, ry, Theme.font(Font.PLAIN, (float) (16 * k)), Color.WHITE);
            ry += 32 * k;
        }
        ry += 10 * k;
        String[] tips = {
            "1. When boarding is complete, close the doors and wait for the green signal.",
            "2. Accelerate, keep under the speed limit (ATP brakes the train if you go 7 km/h over).",
            "3. Brake early. Ease off the brake in the last few metres for a smooth stop.",
            "4. Stop with the front of the train on the yellow STOP board, then press D.",
            "Score per station: accuracy + punctuality + comfort (100 each) minus penalties.",
        };
        for (String t : tips) {
            Theme.text(g, t, x + 40 * k, ry, Theme.font(Font.PLAIN, (float) (15 * k)), Theme.MUTED);
            ry += 26 * k;
        }
        Theme.centered(g, "Press H to continue", w / 2.0, y + ph - 22 * k, Theme.font(Font.BOLD, (float) (14 * k)), Theme.MINT);
    }

    private void drawPause(Graphics2D g, int w, int h, double k) {
        g.setColor(new Color(0, 0, 0, 140));
        g.fillRect(0, 0, w, h);
        double pw = 420 * k, ph = (110 + PAUSE_ITEMS.length * 56) * k, x = (w - pw) / 2, y = (h - ph) / 2;
        Theme.panel(g, x, y, pw, ph, 24 * k);
        Theme.centered(g, "Paused", w / 2.0, y + 56 * k, Theme.font(Font.BOLD, (float) (30 * k)), Color.WHITE);
        pauseButtons = new Rect[PAUSE_ITEMS.length];
        for (int i = 0; i < PAUSE_ITEMS.length; i++) {
            double by = y + (86 + i * 56) * k;
            Rect r = new Rect(x + 30 * k, by, pw - 60 * k, 44 * k);
            pauseButtons[i] = r;
            boolean sel = i == pauseIndex;
            g.setColor(sel ? new Color(120, 232, 206, 60) : new Color(255, 255, 255, 14));
            g.fillRoundRect((int) r.x, (int) r.y, (int) r.w, (int) r.h, (int) (14 * k), (int) (14 * k));
            if (sel) {
                g.setColor(Theme.MINT);
                g.drawRoundRect((int) r.x, (int) r.y, (int) r.w, (int) r.h, (int) (14 * k), (int) (14 * k));
            }
            Theme.centered(g, PAUSE_ITEMS[i], w / 2.0, by + 29 * k, Theme.font(Font.BOLD, (float) (17 * k)), sel ? Color.WHITE : Theme.MUTED);
        }
    }

    // For automated checks.
    DriveSession session() { return session; }
    boolean onFoot() { return walker != null; }
    Walker walker() { return walker; }
    CameraRig rig() { return rig; }
}
