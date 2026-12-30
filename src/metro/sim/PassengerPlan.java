package metro.sim;

import java.util.Random;

/** How many passengers alight and board at each station of a run. */
public final class PassengerPlan {
    private final int[] alighting;
    private final int[] boarding;

    public PassengerPlan(Route route, int from, int to, long seed) {
        int n = route.stationCount();
        alighting = new int[n];
        boarding = new int[n];
        Random rnd = new Random(seed);
        int onboard = 0;
        for (int i = from; i <= to; i++) {
            double pop = route.station(i).popularity();
            int off = i == from ? 0 : (i == to ? onboard : (int) Math.round(onboard * (0.12 + 0.3 * pop + rnd.nextDouble() * 0.08)));
            int on = i == to ? 0 : (int) Math.round(30 + pop * 120 + rnd.nextInt(30));
            alighting[i] = off;
            boarding[i] = on;
            onboard += on - off;
        }
    }

    public int alighting(int station) { return alighting[station]; }
    public int boarding(int station) { return boarding[station]; }

    public static final double ALIGHT_RATE = 9.0; // passengers per second, all doors together
    public static final double BOARD_RATE = 8.0;

    /** Expected door-open time for the passenger exchange at a station. */
    public double exchangeTime(int station) {
        return alighting[station] / ALIGHT_RATE + boarding[station] / BOARD_RATE;
    }
}
