package metro.app;

import metro.audio.SoundEngine;
import metro.sim.HighScores;
import metro.ui.Theme;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.FocusAdapter;
import java.awt.event.FocusEvent;
import java.awt.event.KeyAdapter;
import java.awt.event.KeyEvent;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.event.MouseWheelEvent;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import javax.swing.Timer;

/** The window and the game loop. Owns the current screen and the shared services. */
public final class GameApp extends JPanel {
    private static final long serialVersionUID = 1L;
    public static final String TITLE = "Dubai Metro: Red Line Driver";

    private final JFrame frame;
    private final Settings settings = new Settings();
    private final Input input = new Input();
    private final SoundEngine sound = new SoundEngine();
    private final HighScores highScores = new HighScores();
    private Screen screen;
    private long last = System.nanoTime();
    private int lastX, lastY;
    private double fps;

    public GameApp() {
        setPreferredSize(new Dimension(1280, 760));
        setBackground(Color.BLACK);
        setFocusable(true);
        setDoubleBuffered(true);
        frame = new JFrame(TITLE);
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setContentPane(this);
        frame.pack();
        frame.setMinimumSize(new Dimension(960, 600));
        frame.setLocationRelativeTo(null);

        addKeyListener(new KeyAdapter() {
            @Override public void keyPressed(KeyEvent e) {
                boolean repeat = input.isDown(e.getKeyCode());
                input.press(e.getKeyCode());
                if (e.getKeyCode() == KeyEvent.VK_F11 || (e.getKeyCode() == KeyEvent.VK_F && e.isMetaDown())) { toggleFullScreen(); return; }
                if (!repeat || isRepeatable(e.getKeyCode())) screen.keyPressed(e);
            }
            @Override public void keyReleased(KeyEvent e) {
                input.release(e.getKeyCode());
                screen.keyReleased(e);
            }
        });
        MouseAdapter mouse = new MouseAdapter() {
            @Override public void mousePressed(MouseEvent e) { requestFocusInWindow(); lastX = e.getX(); lastY = e.getY(); screen.mousePressed(e.getX(), e.getY()); }
            @Override public void mouseReleased(MouseEvent e) { screen.mouseReleased(e.getX(), e.getY()); }
            @Override public void mouseDragged(MouseEvent e) { screen.mouseDragged(e.getX() - lastX, e.getY() - lastY); lastX = e.getX(); lastY = e.getY(); }
            @Override public void mouseMoved(MouseEvent e) { screen.mouseMoved(e.getX(), e.getY()); }
            @Override public void mouseWheelMoved(MouseWheelEvent e) { screen.mouseWheel(e.getPreciseWheelRotation()); }
        };
        addMouseListener(mouse);
        addMouseMotionListener(mouse);
        addMouseWheelListener(mouse);
        addFocusListener(new FocusAdapter() {
            @Override public void focusLost(FocusEvent e) { input.clear(); if (screen != null) screen.focusLost(); }
        });

        instance = this;
        showScreen(new MenuScreen(this));
        frame.setVisible(true);
        requestFocusInWindow();
        new Timer(15, e -> tick()).start();
    }

    private static boolean isRepeatable(int code) {
        return code == KeyEvent.VK_LEFT || code == KeyEvent.VK_RIGHT || code == KeyEvent.VK_UP || code == KeyEvent.VK_DOWN;
    }

    private void tick() {
        long now = System.nanoTime();
        double dt = Math.min(0.1, (now - last) / 1e9);
        last = now;
        if (dt > 0) fps = fps * 0.95 + (1 / dt) * 0.05;
        screen.update(dt);
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g0) {
        Graphics2D g = (Graphics2D) g0;
        Theme.smooth(g);
        screen.render(g, getWidth(), getHeight());
    }

    public void showScreen(Screen next) {
        if (screen != null) screen.onExit();
        screen = next;
        input.clear();
        screen.onEnter();
    }

    private void toggleFullScreen() {
        java.awt.GraphicsDevice dev = frame.getGraphicsConfiguration().getDevice();
        if (dev.getFullScreenWindow() == frame) dev.setFullScreenWindow(null);
        else if (dev.isFullScreenSupported()) dev.setFullScreenWindow(frame);
    }

    public void setCursorHidden(boolean hidden) {
        setCursor(hidden ? Cursor.getPredefinedCursor(Cursor.CROSSHAIR_CURSOR) : Cursor.getDefaultCursor());
    }

    public Settings settings() { return settings; }
    public Input input() { return input; }
    public SoundEngine sound() { return sound; }
    public HighScores highScores() { return highScores; }
    public double fps() { return fps; }
    /** The screen being shown (used by the automated UI test). */
    Screen current() { return screen; }
    /** Most recently created window (used by the automated UI test). */
    static volatile GameApp instance;

    public void quit() {
        sound.shutdown();
        frame.dispose();
        System.exit(0);
    }

    public static void launch() {
        System.setProperty("apple.awt.application.name", "Dubai Metro");
        SwingUtilities.invokeLater(GameApp::new);
    }
}
