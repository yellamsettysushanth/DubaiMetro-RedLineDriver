package metro.app;

import metro.sim.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

public final class UiSmokeTest {
    static GameApp app;
    static String dir;

    static void edt(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }

    static void key(int code) throws Exception {
        edt(() -> {
            app.dispatchEvent(new KeyEvent(app, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, code, KeyEvent.CHAR_UNDEFINED));
            app.dispatchEvent(new KeyEvent(app, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), 0, code, KeyEvent.CHAR_UNDEFINED));
        });
    }

    static void snap(String name) throws Exception {
        Thread.sleep(150);
        edt(() -> {
            BufferedImage img = new BufferedImage(app.getWidth(), app.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            app.paint(g);
            g.dispose();
            try { ImageIO.write(img, "png", new File(dir, name + ".png")); } catch (Exception e) { throw new RuntimeException(e); }
        });
        System.out.println("snap " + name + "  screen=" + app.current().getClass().getSimpleName());
    }

    /** Fast-forwards the current screen by simulated time. */
    static void ff(double seconds) throws Exception {
        edt(() -> { for (double t = 0; t < seconds; t += 0.05) app.current().update(0.05); });
    }

    public static void main(String[] args) throws Exception {
        dir = args[0];
        String tod = args.length > 1 ? args[1] : "SUNSET";
        SwingUtilities.invokeAndWait(() -> new GameApp());
        app = GameApp.instance;
        edt(() -> app.settings().time = TimeOfDay.valueOf(tod));
        Thread.sleep(2500);
        snap("01_menu_" + tod);
        key(KeyEvent.VK_ENTER);
        Thread.sleep(1500);
        snap("02_walk_" + tod);
        // walk toward the cab for a while (hold W)
        edt(() -> app.input().press(KeyEvent.VK_W));
        edt(() -> app.input().press(KeyEvent.VK_SHIFT));
        ff(9);
        edt(() -> { app.input().release(KeyEvent.VK_W); app.input().release(KeyEvent.VK_SHIFT); });
        DriveScreen ds = (DriveScreen) app.current();
        System.out.println("distance to cab after walking: " + (ds.walker() == null ? -1 : ds.walker().distanceToCab()));
        snap("03_walk_near_cab_" + tod);
        key(KeyEvent.VK_ENTER); // skip / board
        ff(0.5);
        snap("04_cab_boarding_" + tod);
        ff(40);
        key(KeyEvent.VK_D);
        ff(8);
        snap("05_cab_doors_closed_" + tod);
        DriveSession s = ds.session();
        for (int i = 0; i < 8; i++) key(KeyEvent.VK_W);
        ff(12);
        ff(22);
        System.out.printf("after 25 s power: %.1f km/h at %.0f m, phase %s%n", s.train().speedKmh(), s.train().front(), s.phase());
        snap("06_cab_running_" + tod);
        key(KeyEvent.VK_C);
        ff(0.2);
        snap("07_chase_" + tod);
        key(KeyEvent.VK_C);
        ff(3);
        snap("08_trackside_" + tod);
        key(KeyEvent.VK_C);
        key(KeyEvent.VK_M);
        snap("09_map_" + tod);
        key(KeyEvent.VK_M);
        // Let the autopilot finish the run.
        AutoPilot ap = new AutoPilot();
        edt(() -> {
            for (int i = 0; i < 20 * 900 && s.phase() != Phase.COMPLETE; i++) {
                ap.operate(s, 0.05);
                app.current().update(0.05);
                if (Math.abs(s.distanceToStop()) < 400 && s.phase() == Phase.RUNNING && s.train().speedKmh() < 45 && s.train().speedKmh() > 40) {
                    // nothing, just a hook
                }
            }
        });
        System.out.println("phase " + s.phase() + " score " + s.score().total() + " grade " + s.score().grade());
        snap("10_final_platform_" + tod);
        ff(4);
        snap("11_results_" + tod);
        key(KeyEvent.VK_ESCAPE);
        Thread.sleep(800);
        snap("12_back_to_menu_" + tod);
        System.exit(0);
    }
}
