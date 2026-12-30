package metro.sim;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDate;
import java.util.Properties;

/** Best score per route and difficulty, saved in a small file in the user's home folder. */
public final class HighScores {
    private final Path file;
    private final Properties data = new Properties();

    public HighScores() { this(Paths.get(System.getProperty("user.home"), ".dubai-metro-redline-scores.properties")); }

    public HighScores(Path file) {
        this.file = file;
        if (Files.exists(file)) {
            try (Reader r = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                data.load(r);
            } catch (IOException | IllegalArgumentException e) {
                // A damaged score file is not worth crashing the game over; start fresh.
                data.clear();
            }
        }
    }

    private static String key(String from, String to, Difficulty d) {
        return (from + ">" + to + "|" + d.name()).replace(' ', '_');
    }

    /** Best score for this route, or -1 if it has never been completed. */
    public int best(String from, String to, Difficulty d) {
        String v = data.getProperty(key(from, to, d));
        if (v == null) return -1;
        try { return Integer.parseInt(v.split(";")[0]); } catch (NumberFormatException e) { return -1; }
    }

    public String bestGrade(String from, String to, Difficulty d) {
        String v = data.getProperty(key(from, to, d));
        if (v == null || v.split(";").length < 2) return "-";
        return v.split(";")[1];
    }

    /** Records a score; returns true if it beat the previous best. */
    public boolean submit(String from, String to, Difficulty d, int score, Grade grade) {
        if (score <= best(from, to, d)) return false;
        data.setProperty(key(from, to, d), score + ";" + grade.name() + ";" + LocalDate.now());
        try (Writer w = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
            data.store(w, "Dubai Metro: Red Line Driver - best scores");
        } catch (IOException e) {
            System.err.println("Could not save high scores: " + e.getMessage());
        }
        return true;
    }
}
