package metro.world;

import metro.render.Palette;
import metro.sim.DriveSession;

/** What the world needs to know each frame to draw the moving parts. */
public final class SceneState {
    public DriveSession session;      // may be null (e.g. a preview)
    public Palette palette;
    public double time;               // seconds, for animation
    public boolean hidePlayerTrain;   // true in the cab view
    public boolean onFoot;            // the player is walking on the platform

    public SceneState(Palette palette) { this.palette = palette; }
}
