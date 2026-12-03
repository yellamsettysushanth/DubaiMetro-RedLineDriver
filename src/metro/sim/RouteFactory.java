package metro.sim;

import java.util.ArrayList;
import java.util.List;

/**
 * Builds the Dubai Metro Red Line between Max and Mall of the Emirates, along
 * Sheikh Zayed Road. Distances and curves are simplified for gameplay.
 */
public final class RouteFactory {
    private RouteFactory() { }

    private static final String[] NAMES = {
        "Max", "World Trade Centre", "Emirates Towers", "Financial Centre",
        "Burj Khalifa / Dubai Mall", "Business Bay", "Garmin", "Equiti", "Mall of the Emirates"
    };
    private static final double[] POPULARITY = { 0.45, 0.55, 0.6, 0.65, 1.0, 0.75, 0.4, 0.45, 0.95 };
    /** Distance (m) from each station to the next. */
    private static final double[] GAPS = { 1250, 1100, 1150, 1350, 1400, 1800, 1600, 1750 };
    /** Total turning angle (degrees) of the curve in each section. Positive = right. */
    private static final double[] TURNS = { 6, -14, 19, -7, 24, -11, 15, -17 };
    /** Hump/dip of the viaduct in each section (metres). */
    private static final double[] HUMPS = { 3, -2, 4, 2, -2.5, 5, 2, 3.5 };

    public static final double LEAD_IN = 500;
    public static final double TAIL = 800;
    public static final double DECK_HEIGHT = 10.0;

    public static Route redLine() {
        List<Station> stations = new ArrayList<>();
        List<double[]> pieces = new ArrayList<>();
        List<SpeedZone> zones = new ArrayList<>();

        double s = LEAD_IN;
        for (int i = 0; i < NAMES.length; i++) {
            stations.add(new Station(NAMES[i], s, POPULARITY[i], false));
            if (i < GAPS.length) s += GAPS[i];
        }

        // Track pieces: lead-in plus the first straight-out, then per section straight / curve / straight.
        pieces.add(new double[] { LEAD_IN + 200, 0 });
        for (int i = 0; i < GAPS.length; i++) {
            double gap = GAPS[i];
            double straightOut = 200, straightIn = 260;
            double curveLen = Math.min(700, gap - 200 - 260 - 120);
            double middle = gap - curveLen;
            double before = (i == 0 ? 0 : straightOut) + (middle - straightOut - straightIn) / 2.0;
            double after = middle - straightOut - straightIn - (middle - straightOut - straightIn) / 2.0 + straightIn;
            double angle = Math.toRadians(TURNS[i]);
            if (i > 0) pieces.add(new double[] { straightOut, 0 });
            pieces.add(new double[] { before, 0 });
            pieces.add(new double[] { curveLen, angle / curveLen });
            pieces.add(new double[] { after, 0 });

            double sectionStart = stations.get(i).stopPosition();
            double curveStart = sectionStart + 200 + before;
            double radius = curveLen / Math.abs(angle);
            if (radius < 2200) {
                double limit = radius < 1800 ? 65 : 70;
                zones.add(new SpeedZone(curveStart - 30, curveStart + curveLen + 30, limit, "Curve"));
            }
        }
        pieces.add(new double[] { TAIL, 0 });

        // Platform approach restriction at every station.
        for (Station st : stations) {
            zones.add(new SpeedZone(st.platformStart() - 20, st.platformEnd() + 25, 60, "Platform"));
        }

        final List<Station> fs = stations;
        TrackGeometry geometry = new TrackGeometry(pieces, d -> deckHeight(fs, d));
        return new Route("Red Line", stations, geometry, zones, 80);
    }

    private static double deckHeight(List<Station> stations, double s) {
        for (int i = 0; i < stations.size() - 1; i++) {
            double a = stations.get(i).stopPosition() + 160;
            double b = stations.get(i + 1).stopPosition() - 230;
            if (s > a && s < b) {
                double u = (s - a) / (b - a);
                double bump = Math.sin(Math.PI * u);
                return DECK_HEIGHT + HUMPS[i] * bump * bump;
            }
        }
        return DECK_HEIGHT;
    }
}
