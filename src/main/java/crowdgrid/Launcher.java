package crowdgrid;

import crowdgrid.ui.MainApp;
import javafx.application.Application;

/**
 * Start here. This class does NOT extend Application on purpose: it avoids the
 * "JavaFX runtime components are missing" error when running from IntelliJ.
 */
public class Launcher {
    public static void main(String[] args) throws Exception {
        if (args.length > 0 && args[0].equals("--test")) {
            SelfTest.run();
        } else {
            Application.launch(MainApp.class, args);
        }
    }
}
