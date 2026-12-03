package metro.test;

import metro.math.Vec3;
import metro.render.*;
import metro.sim.*;
import metro.world.*;

import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import javax.imageio.ImageIO;

/** Renders a few still frames to PNG files (for checking the 3D scene without a window). */
public final class RenderPreview {
    public static void main(String[] args) throws Exception {
        String dir = args.length > 0 ? args[0] : ".";
        Route route = RouteFactory.redLine();
        for (TimeOfDay tod : TimeOfDay.values()) {
            Palette pal = Palette.of(tod);
            long t0 = System.nanoTime();
            World world = new World(route, pal);
            System.out.printf("%s world built in %d ms, %d static polys%n", tod, (System.nanoTime() - t0) / 1000000, world.staticPolyCount());
            SkyRenderer sky = new SkyRenderer(pal);
            Renderer3D r = new Renderer3D();
            DriveSession session = new DriveSession(route, 2, 5, Difficulty.DRIVER, tod, 3);
            SceneState st = new SceneState(pal);
            st.session = session;
            TrackGeometry tr = route.track();
            double[][] views = {
                // s, lateral, up, yawOffset, pitch, hide train
                { session.train().front() - 1.2, Route.PLAYER_TRACK, 2.85, 0, -0.03, 1 },
                { session.train().front() - 60, 7.5, Route.PLATFORM_HEIGHT + 1.65, 0.25, -0.02, 0 },
                { session.train().front() + 600, Route.PLAYER_TRACK, 2.85, 0, -0.02, 1 },
                { route.station(4).stopPosition() - 900, Route.PLAYER_TRACK, 2.85, 0, 0.02, 1 },
                { session.train().front() - 130, Route.PLAYER_TRACK - 14, 16, 0.18, -0.12, 0 },
            };
            int idx = 0;
            for (double[] v : views) {
                int w = 1280, h = 720;
                BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
                Graphics2D g = img.createGraphics();
                Vec3 p = tr.point(v[0], v[1], v[2]);
                Camera cam = r.camera();
                cam.set(p.x, p.y, p.z, tr.heading(v[0]) + v[3], v[4]);
                st.hidePlayerTrain = v[5] > 0;
                long a = System.nanoTime();
                r.begin(w, h, pal);
                sky.draw(g, cam);
                world.render(r, st);
                r.flush(g);
                long ms = (System.nanoTime() - a) / 1000000;
                g.dispose();
                ImageIO.write(img, "png", new File(dir, "view_" + tod.name().toLowerCase() + "_" + idx + ".png"));
                System.out.printf("  view %d: %d polys, %d ms%n", idx, r.lastPolyCount(), ms);
                idx++;
            }
        }
    }
}
