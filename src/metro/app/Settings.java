package metro.app;

import metro.sim.Difficulty;
import metro.sim.TimeOfDay;

/** Options chosen in the menu, shared by every screen. */
public final class Settings {
    public int from = 2;   // Emirates Towers
    public int to = 5;     // Business Bay
    public TimeOfDay time = TimeOfDay.DAY;
    public Difficulty difficulty = Difficulty.DRIVER;
    public boolean startOnFoot = true;
    public boolean highQuality = true;
    public boolean sound = true;
}
