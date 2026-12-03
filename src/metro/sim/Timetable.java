package metro.sim;

/** Scheduled arrival and departure clock times for the stations of a run. */
public final class Timetable {
    private final double[] arrival;
    private final double[] departure;

    public Timetable(Route route, int from, int to, double startClock, PassengerPlan plan) {
        int n = route.stationCount();
        arrival = new double[n];
        departure = new double[n];
        arrival[from] = startClock;
        departure[from] = startClock + dwell(plan, from);
        for (int i = from + 1; i <= to; i++) {
            double run = AutoPilot.estimateRunTime(route, route.station(i - 1).stopPosition(), route.station(i).stopPosition());
            arrival[i] = departure[i - 1] + roundUp5(run * 1.04 + 4);
            departure[i] = arrival[i] + dwell(plan, i);
        }
    }

    private static double dwell(PassengerPlan plan, int i) {
        double t = Doors.OPEN_TIME + plan.exchangeTime(i) + Doors.CLOSE_TIME + 6;
        return Math.max(20, roundUp5(t));
    }

    private static double roundUp5(double s) { return Math.ceil(s / 5.0) * 5.0; }

    public double arrival(int station) { return arrival[station]; }
    public double departure(int station) { return departure[station]; }
}
