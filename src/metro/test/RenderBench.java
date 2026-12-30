package metro.test;

import metro.math.Vec3;
import metro.render.*;
import metro.sim.*;
import metro.world.*;
import java.awt.*;
import java.awt.image.BufferedImage;

/** Times rendering of the cab view (frames per second estimate). */
public final class RenderBench {
    public static void main(String[] args) {
        Route route = RouteFactory.redLine();
        Palette pal = Palette.of(TimeOfDay.valueOf(args.length > 0 ? args[0] : "DAY"));
        World world = new World(route, pal);
        SkyRenderer sky = new SkyRenderer(pal);
        Renderer3D r = new Renderer3D();
        DriveSession session = new DriveSession(route, 2, 5, Difficulty.DRIVER, pal.time, 3);
        SceneState st = new SceneState(pal);
        st.session = session; st.hidePlayerTrain = true;
        BufferedImage img = new BufferedImage(1280, 720, BufferedImage.TYPE_INT_RGB);
        FrameTarget frame = new FrameTarget();
        frame.ensure(1280, 720, Renderer3D.bandCount());
        for (int mode = 0; mode < 2; mode++) {
            boolean hq = true;
            boolean parallel = mode == 1;
            r.setHighQuality(hq);
            long sky0 = 0, build = 0, flush = 0;
            int frames = 60;
            for (int i = 0; i < frames + 10; i++) {
                double s = session.train().front() + i * 15;
                Vec3 p = route.track().point(s, Route.PLAYER_TRACK, 2.85);
                Graphics2D g = img.createGraphics();
                long a = System.nanoTime();
                r.camera().set(p.x, p.y, p.z, route.track().heading(s), -0.03);
                r.begin(1280, 720, pal);
                sky.prepare(r.camera());
                if (!parallel) sky.draw(g, r.camera());
                long b = System.nanoTime();
                world.render(r, st);
                long c = System.nanoTime();
                if (parallel) r.flush(frame, bg -> sky.draw(bg, r.camera()), null); else r.flush(g);
                long d = System.nanoTime();
                g.dispose();
                if (i >= 10) { sky0 += b - a; build += c - b; flush += d - c; }
            }
            System.out.printf("%s parallel=%b (%d bands)  sky %.1f ms  scene %.1f ms  draw %.1f ms  polys %d%n", pal.time, parallel, Renderer3D.bandCount(),
                    sky0 / 1e6 / frames, build / 1e6 / frames, flush / 1e6 / frames, r.lastPolyCount());
        }
    }
}
