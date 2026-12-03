package metro.app;

import java.util.HashSet;
import java.util.Set;

/** Keys currently held down. */
public final class Input {
    private final Set<Integer> down = new HashSet<>();

    public void press(int code) { down.add(code); }
    public void release(int code) { down.remove(code); }
    public boolean isDown(int code) { return down.contains(code); }
    public void clear() { down.clear(); }
}
