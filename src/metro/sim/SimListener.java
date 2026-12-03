package metro.sim;

/** Observer for things that happen during a run. The HUD and the sound engine both listen. */
public interface SimListener {
    enum Level { INFO, GOOD, WARN, ALERT }

    default void message(String text, Level level) { }
    default void doorsOpening() { }
    default void doorsClosing() { }
    default void boardingComplete() { }
    default void signalCleared() { }
    default void atpWarning() { }
    default void emergency() { }
    default void arrived(StopRecord record) { }
    default void serviceComplete() { }
    default void horn() { }
}
