package metro.app;

/** A clickable rectangle on screen. */
final class Rect {
    final double x, y, w, h;
    Rect(double x, double y, double w, double h) { this.x = x; this.y = y; this.w = w; this.h = h; }
    boolean contains(double px, double py) { return px >= x && px <= x + w && py >= y && py <= y + h; }
}
