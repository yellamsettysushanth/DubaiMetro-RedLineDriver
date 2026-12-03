package metro.render;

/** A pinhole camera: world position, heading (yaw) and pitch, plus the screen projection. */
public final class Camera {
    public static final double NEAR = 0.25;

    public double x, y, z;
    public double roll;
    public double yaw;    // radians, 0 = looking along +z, positive turns right
    public double pitch;  // radians, positive looks up
    public double hfovDeg = 74;

    private double sinY, cosY, sinP, cosP, sinR, cosR;
    double focal, cx, cy;
    int width, height;

    public void set(double x, double y, double z, double yaw, double pitch) {
        this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.pitch = pitch;
    }

    void setup(int w, int h) {
        sinR=Math.sin(roll); cosR=Math.cos(roll);
        width = w; height = h;
        sinY = Math.sin(yaw); cosY = Math.cos(yaw);
        sinP = Math.sin(pitch); cosP = Math.cos(pitch);
        focal = (w * 0.5) / Math.tan(Math.toRadians(hfovDeg) / 2);
        cx = w * 0.5; cy = h * 0.5;
    }

    /** World point -> camera space. out = {right, up, forward}. */
    void toCamera(double wx, double wy, double wz, double[] out) {
        double rx = wx - x, ry = wy - y, rz = wz - z;
        double right = rx * cosY - rz * sinY;
        double fwd = rx * sinY + rz * cosY;
        double up=ry*cosP-fwd*sinP;
        out[0]=right*cosR+up*sinR;
        out[1]=up*cosR-right*sinR;
        out[2] = ry * sinP + fwd * cosP;
    }

    double screenX(double right, double depth) { return cx + focal * right / depth; }
    double screenY(double up, double depth) { return cy - focal * up / depth; }

    /** Screen row of the horizon (where a level ray meets the far distance). */
    public double horizonY() { return cy + focal * Math.tan(pitch); }
    public double focal() { return focal; }
    public int width() { return width; }
    public int height() { return height; }
}
