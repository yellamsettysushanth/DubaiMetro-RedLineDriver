package metro.app;

import java.awt.Graphics2D;
import java.awt.event.KeyEvent;

/** One state of the game (menu, driving, results). The app forwards input and frames to it. */
public interface Screen {
    void update(double dt);
    void render(Graphics2D g, int width, int height);

    default void onEnter() { }
    default void onExit() { }
    default void keyPressed(KeyEvent e) { }
    default void keyReleased(KeyEvent e) { }
    default void mousePressed(int x, int y) { }
    default void mouseReleased(int x, int y) { }
    default void mouseDragged(int dx, int dy) { }
    default void mouseMoved(int x, int y) { }
    default void mouseWheel(double amount) { }
    /** Called when the window loses focus; screens pause or release held keys. */
    default void focusLost() { }
}
