package metro.sim;

import metro.math.Vec3;
import java.util.List;
import java.util.function.DoubleUnaryOperator;

/**
 * The centre line of the viaduct, sampled every metre. Built from pieces of constant
 * curvature (straights and arcs), so heading changes smoothly.
 */
public final class TrackGeometry {
    private final double[] xs, zs, headings, heights, curvatures;
    private final double length;

    /** @param pieces list of {length, curvature} pairs; curvature = 1/radius, positive turns right. */
    public TrackGeometry(List<double[]> pieces, DoubleUnaryOperator deckHeight) {
        double total = 0;
        for (double[] p : pieces) total += p[0];
        int n = (int) Math.ceil(total) + 2;
        xs = new double[n]; zs = new double[n]; headings = new double[n];
        heights = new double[n]; curvatures = new double[n];
        double x = 0, z = 0, h = 0;
        int piece = 0;
        double pieceLeft = pieces.isEmpty() ? Double.MAX_VALUE : pieces.get(0)[0];
        for (int i = 0; i < n; i++) {
            while (pieceLeft <= 0 && piece < pieces.size() - 1) { piece++; pieceLeft += pieces.get(piece)[0]; }
            double k = pieces.isEmpty() ? 0 : pieces.get(piece)[1];
            xs[i] = x; zs[i] = z; headings[i] = h; curvatures[i] = k;
            heights[i] = deckHeight.applyAsDouble(i);
            h += k;
            x += Math.sin(h) * 1.0;
            z += Math.cos(h) * 1.0;
            pieceLeft -= 1.0;
        }
        length = total;
    }

    public double length() { return length; }

    private double sample(double[] a, double s) {
        if (s <= 0) return a[0];
        int i = (int) s;
        if (i >= a.length - 1) return a[a.length - 1];
        double t = s - i;
        return a[i] * (1 - t) + a[i + 1] * t;
    }

    public double heading(double s) { return sample(headings, s); }
    public double curvature(double s) { return sample(curvatures, Math.max(0, s)); }
    public double deckHeight(double s) { return sample(heights, s); }
    /** Rise over run at s (positive = uphill in the direction of increasing s). */
    public double grade(double s) { return (deckHeight(s + 2) - deckHeight(s - 2)) / 4.0; }

    /**
     * World position for a point at distance s along the track.
     * @param lateral metres to the right of the centre line
     * @param up metres above the deck surface
     */
    public Vec3 point(double s, double lateral, double up) {
        double cx, cz, h;
        if (s < 0) {
            h = headings[0];
            cx = xs[0] + Math.sin(h) * s; cz = zs[0] + Math.cos(h) * s;
        } else if (s > xs.length - 1) {
            int last = xs.length - 1;
            h = headings[last];
            double over = s - last;
            cx = xs[last] + Math.sin(h) * over; cz = zs[last] + Math.cos(h) * over;
        } else {
            cx = sample(xs, s); cz = sample(zs, s); h = sample(headings, s);
        }
        double rx = Math.cos(h), rz = -Math.sin(h);
        return new Vec3(cx + rx * lateral, deckHeight(s) + up, cz + rz * lateral);
    }

    /** Ground-level point (y = 0 + up) beside the track. */
    public Vec3 groundPoint(double s, double lateral, double up) {
        Vec3 p = point(s, lateral, 0);
        return new Vec3(p.x, up, p.z);
    }
}
