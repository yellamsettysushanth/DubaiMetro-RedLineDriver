package metro.world;

import metro.render.Renderer3D;

/** Anything that can be drawn in the 3D scene. */
public abstract class WorldObject {
    protected double cx, cy, cz, radius;
    protected double maxDistance = 1e9;

    /** Bounding sphere used to skip objects that are behind the camera or too far away. */
    protected void setBounds(double cx, double cy, double cz, double radius) {
        this.cx = cx; this.cy = cy; this.cz = cz; this.radius = radius;
    }

    public final void draw(Renderer3D r, SceneState state) {
        double far = Math.min(maxDistance, r.drawDistance() * (radius > 300 ? 4 : 1));
        if (!r.visible(cx, cy, cz, radius, far)) return;
        render(r, state);
    }

    protected abstract void render(Renderer3D r, SceneState state);
}
