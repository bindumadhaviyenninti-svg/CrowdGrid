package crowdgrid.util;

import java.io.FileWriter;
import java.io.IOException;
import java.time.LocalDateTime;

/** Unit 3: file I/O. Appends every action to crowdgrid.log. */
public final class AppLog {
    private AppLog() { }

    public static synchronized void write(String text) {
        FileWriter w = null;
        try {
            w = new FileWriter("crowdgrid.log", true);
            w.write(LocalDateTime.now() + "  " + text + "\n");
        } catch (IOException ignored) {
            // logging must never crash the app
        } finally {
            if (w != null) {
                try { w.close(); } catch (IOException ignored) { }
            }
        }
    }
}
