package metro.app;

import metro.sim.*;
import java.awt.*;
import java.awt.event.KeyEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;

/** Captures every camera view, an adjusted angle and the help screen. */
public final class CameraShots {
    static GameApp app;
    static void edt(Runnable r) throws Exception { SwingUtilities.invokeAndWait(r); }
    static void key(int code) throws Exception {
        edt(() -> {
            app.dispatchEvent(new KeyEvent(app, KeyEvent.KEY_PRESSED, System.currentTimeMillis(), 0, code, KeyEvent.CHAR_UNDEFINED));
            app.dispatchEvent(new KeyEvent(app, KeyEvent.KEY_RELEASED, System.currentTimeMillis(), 0, code, KeyEvent.CHAR_UNDEFINED));
        });
    }
    static void snap(String dir, String name) throws Exception {
        edt(() -> {
            BufferedImage img = new BufferedImage(app.getWidth(), app.getHeight(), BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics(); app.paint(g); g.dispose();
            try { ImageIO.write(img, "png", new File(dir, name + ".png")); } catch (Exception e) { throw new RuntimeException(e); }
        });
    }
    static void ff(double s) throws Exception { edt(() -> { for (double t = 0; t < s; t += 0.05) app.current().update(0.05); }); }

    public static void main(String[] a) throws Exception {
        String dir = a[0];
        SwingUtilities.invokeAndWait(() -> new GameApp());
        app = GameApp.instance;
        edt(() -> { app.settings().startOnFoot = false; app.settings().time = TimeOfDay.valueOf(a.length > 1 ? a[1] : "DAY"); });
        Thread.sleep(1500);
        key(KeyEvent.VK_ENTER);
        Thread.sleep(800);
        DriveScreen ds = (DriveScreen) app.current();
        AutoPilot ap = new AutoPilot();
        edt(() -> { for (int i = 0; i < 20 * 75; i++) { ap.operate(ds.session(), 0.05); app.current().update(0.05); } });
        int[] keys = { KeyEvent.VK_1, KeyEvent.VK_2, KeyEvent.VK_3, KeyEvent.VK_4, KeyEvent.VK_5, KeyEvent.VK_6 };
        for (int i = 0; i < keys.length; i++) {
            key(keys[i]);
            edt(() -> { for (int j = 0; j < 20 * 4; j++) { ap.operate(ds.session(), 0.05); app.current().update(0.05); } });
            snap(dir, "cam" + (i + 1) + "_" + ds.rig().mode().label);
        }
        key(KeyEvent.VK_2);
        edt(() -> { ds.rig().drag(400, -60); ds.rig().zoom(-3); });
        ff(0.1);
        snap(dir, "cam2_adjusted");
        key(KeyEvent.VK_1);
        edt(() -> ds.rig().drag(-260, 40));
        ff(0.1);
        snap(dir, "cam1_look_left");
        key(KeyEvent.VK_H);
        snap(dir, "help");
        System.exit(0);
    }
}
