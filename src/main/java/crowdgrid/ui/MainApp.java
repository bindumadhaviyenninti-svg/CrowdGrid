package crowdgrid.ui;

import crowdgrid.db.Db;
import crowdgrid.engine.AppData;
import crowdgrid.engine.LiveTest;
import crowdgrid.engine.NotificationBoard;
import crowdgrid.exception.BookingException;
import crowdgrid.exception.InvalidProfileException;
import crowdgrid.model.Event;
import crowdgrid.model.Outcome;
import crowdgrid.model.ProfileOptions;
import crowdgrid.model.Student;
import crowdgrid.model.WaitEntry;
import crowdgrid.priority.BuiltInCriteria;
import crowdgrid.priority.PriorityCriterion;
import crowdgrid.priority.PriorityPolicy;
import crowdgrid.util.AppLog;
import crowdgrid.util.TextUtil;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.geometry.Insets;
import javafx.geometry.Pos;
import javafx.scene.Group;
import javafx.scene.Node;
import javafx.scene.image.Image;
import javafx.scene.image.ImageView;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.scene.paint.Color;
import javafx.scene.paint.CycleMethod;
import javafx.scene.paint.LinearGradient;
import javafx.scene.paint.Stop;
import javafx.scene.shape.Arc;
import javafx.scene.shape.ArcType;
import javafx.scene.shape.Circle;
import javafx.scene.shape.Line;
import javafx.scene.shape.Rectangle;
import javafx.scene.transform.Scale;
import javafx.scene.text.Font;
import javafx.scene.text.FontWeight;
import javafx.scene.text.Text;
import javafx.scene.text.TextAlignment;
import javafx.stage.Stage;
import javafx.util.StringConverter;

import java.sql.SQLException;
import java.time.format.DateTimeFormatter;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.Locale;
import java.util.stream.Collectors;

/**
 * CrowdGrid UI modelled on the Smart Event Booking web demo:
 * light shell, top nav, dashboard hero, metric cards, filter chips, event cards.
 */
public class MainApp extends Application {

    private static final String BG = "#f4f6fb";
    private static final String WHITE = "#ffffff";
    private static final String INK = "#0f172a";
    private static final String MUTED = "#64748b";
    private static final String LINE = "#e2e8f0";
    private static final String ACCENT = "#2563eb";
    private static final String TEAL = "#0d9488";
    private static final String NAVY = "#0b1220";

    private Db db;
    private AppData data;
    private final NotificationBoard board = new NotificationBoard();

    private Stage stage;
    private BorderPane root;
    private ComboBox<Student> who;
    private Label status = new Label("Ready");
    private String currentView = "dashboard";
    private String categoryFilter = "All";
    private Student currentUser = null;   // null = logged out
    private boolean organiserMode = false;  // true when signed in as organiser (Abir Sen)
    private HBox navLinks;
    private final java.util.Map<String, Button> navButtons = new java.util.HashMap<>();
    private MenuButton profileMenu;
    private boolean clashPromptOpen = false;
    private final Set<String> dismissedClashPrompts = new java.util.HashSet<>();

    private StackPane contentHost = new StackPane();
    private final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("EEE, d MMM yyyy", Locale.ENGLISH);
    private static final DateTimeFormatter DATE_PICKER_FORMAT =
            DateTimeFormatter.ofPattern("dd/MM/uuuu");

    private void setDatePickerFormat(DatePicker picker) {
        picker.setConverter(new StringConverter<LocalDate>() {
            @Override
            public String toString(LocalDate date) {
                return date == null ? "" : DATE_PICKER_FORMAT.format(date);
            }

            @Override
            public LocalDate fromString(String text) {
                if (text == null || text.isBlank()) {
                    return null;
                }
                return LocalDate.parse(text.trim(), DATE_PICKER_FORMAT);
            }
        });
        picker.setPromptText("DD/MM/YYYY");
    }

    /** Time range; shows the end day too when the event runs past midnight (e.g. the 24h hackathon). */
    private String range(Event e) {
        String from = e.getStart().format(HM);
        String to = e.getEnd().format(HM);
        if (e.getStart().toLocalDate().equals(e.getEnd().toLocalDate())) return from + " - " + to;
        return e.getStart().format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)) + " " + from
                + " - " + e.getEnd().format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)) + " " + to;
    }
    /** Consistent 12-hour display throughout the application. */
    private final DateTimeFormatter HM = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH);

    @Override
    public void start(Stage stage) throws Exception {
        this.stage = stage;
        db = new Db("crowdgrid.db");
        if (db.isEmpty()) db.seedDemoData();
        data = AppData.load(db, board);

        root = new BorderPane();
        root.setStyle("-fx-background-color: " + BG + ";");
        root.setTop(buildNav());
        root.setCenter(contentHost);
        root.setBottom(buildFooter());

        startNotificationThread();
        showLogin();

        Scene scene = new Scene(root, 1280, 820);
        stage.setTitle("CrowdGrid | Smart Event Booking & Scheduling");
        stage.setScene(scene);
        stage.setMinWidth(1100);
        stage.setMinHeight(700);
        stage.show();
        say("Please sign in to continue");
    }

    // ===================== NAV =====================

    private HBox buildNav() {
        HBox nav = new HBox(8);
        nav.setAlignment(Pos.CENTER_LEFT);
        nav.setPadding(new Insets(12, 28, 12, 28));
        nav.setStyle("-fx-background-color: " + WHITE + "; -fx-border-color: " + LINE + "; -fx-border-width: 0 0 1 0;");

        HBox brand = new HBox(12);
        brand.setAlignment(Pos.CENTER_LEFT);
        Node logoView = loadLogo(36);
        VBox brandText = new VBox(1);
        Label t1 = new Label("CrowdGrid");
        t1.setStyle("-fx-font-family: 'Georgia', 'Times New Roman', serif; -fx-font-weight: 800; -fx-font-size: 20px; -fx-text-fill: #0a1f5c;");
        Label t2 = new Label("High-Concurrency Event Scheduling");
        t2.setStyle("-fx-font-size: 11px; -fx-font-weight: 600; -fx-text-fill: #1e3a8a;");
        brandText.getChildren().addAll(t1, t2);
        brand.getChildren().addAll(logoView, brandText);

        Region spacer = new Region();
        HBox.setHgrow(spacer, Priority.ALWAYS);

        navLinks = new HBox(6);
        navLinks.setAlignment(Pos.CENTER);
        navButtons.clear();
        navLinks.getChildren().addAll(
                navBtn("Dashboard", "dashboard"),
                navBtn("Events", "events"),
                navBtn("My Bookings", "bookings"),
                navBtn("Waiting List", "wait"),
                navBtn("Suggestions", "suggest"),
                navBtn("Live Test", "test")
        );
        navLinks.setVisible(false);
        navLinks.setManaged(false);

        profileMenu = new MenuButton("Sign in");
        profileMenu.setStyle("-fx-background-color: #f1f5f9; -fx-font-weight: 700; -fx-font-size: 14px; "
                + "-fx-background-radius: 20; -fx-padding: 6 12;");
        MenuItem loginItem = new MenuItem("Sign in");
        loginItem.setOnAction(e -> showLogin());
        MenuItem logoutItem = new MenuItem("Sign out");
        logoutItem.setOnAction(e -> logout());
        profileMenu.getItems().setAll(loginItem);

        // keep combo for internal student pick when logged in as admin-style switch is not needed;
        // currentUser drives the session; who mirrors currentUser
        who = new ComboBox<>(FXCollections.observableArrayList(data.students));
        who.setVisible(false);
        who.setManaged(false);
        who.setOnAction(e -> {
            if (currentUser != null) {
                currentUser = currentUser;
                refreshCurrent();
            }
        });

        nav.getChildren().addAll(brand, spacer, navLinks, profileMenu);
        return nav;
    }

    private Button navBtn(String label, String view) {
        Button b = new Button(label);
        styleNavButton(b, view.equals(currentView));
        b.setOnAction(e -> {
            if (currentUser == null && !organiserMode) {
                showLogin();
                say("Please sign in first");
                return;
            }
            navigate(view);
        });
        navButtons.put(view, b);
        return b;
    }

    private void styleNavButton(Button b, boolean active) {
        if (active) {
            b.setStyle("-fx-background-color: " + NAVY + "; -fx-text-fill: white; -fx-font-size: 14.5px; "
                    + "-fx-font-weight: 800; -fx-background-radius: 8; -fx-cursor: hand; -fx-padding: 8 14;");
        } else {
            b.setStyle("-fx-background-color: transparent; -fx-text-fill: " + INK + "; -fx-font-size: 14.5px; "
                    + "-fx-font-weight: 700; -fx-background-radius: 8; -fx-cursor: hand; -fx-padding: 8 14;");
        }
        b.setOnMouseEntered(e -> {
            if (!b.getStyle().contains("-fx-text-fill: white")) {
                b.setStyle("-fx-background-color: #e8eef8; -fx-text-fill: " + INK + "; -fx-font-size: 14.5px; "
                        + "-fx-font-weight: 700; -fx-background-radius: 8; -fx-cursor: hand; -fx-padding: 8 14;");
            }
        });
        b.setOnMouseExited(e -> styleNavButton(b, currentView.equals(findViewForButton(b))));
    }

    private String findViewForButton(Button b) {
        for (var e : navButtons.entrySet()) if (e.getValue() == b) return e.getKey();
        return "";
    }

    private void refreshNavActive() {
        for (var e : navButtons.entrySet()) {
            styleNavButton(e.getValue(), e.getKey().equals(currentView));
        }
    }

    private void navigate(String view) {
        boolean organiserView = "organiser".equals(view) || "organiser-events".equals(view);
        if (!organiserMode && currentUser == null && !"login".equals(view)) {
            showLogin();
            return;
        }
        if (organiserMode && !organiserView && !"login".equals(view)) {
            // keep organiser in their area
            view = "organiser";
        }
        if (!organiserMode && organiserView) {
            showLogin();
            return;
        }
        currentView = view;
        refreshNavActive();
        switch (view) {
            case "dashboard" -> showDashboard();
            case "events" -> showEvents();
            case "bookings" -> showBookings();
            case "wait" -> showWaiting();
            case "suggest" -> showSuggestions();
            case "test" -> showLiveTest();
            case "profile" -> showProfile();
            case "login" -> showLogin();
            case "organiser" -> showOrganiserHome();
            case "organiser-events" -> showOrganiserEvents();
            default -> {
                if (organiserMode) showOrganiserHome();
                else showDashboard();
            }
        }
        if (!organiserMode && currentUser != null
                && ("dashboard".equals(currentView) || "events".equals(currentView) || "bookings".equals(currentView))) {
            Student viewedStudent = currentUser;
            Platform.runLater(() -> {
                if (currentUser == viewedStudent && !organiserMode) showRegisteredEventClashPrompt();
            });
        }
    }

    /**
     * Redraws the current page after a booking, cancel or filter change.
     * The page is rebuilt from scratch, so the scroll position is saved first and put back afterwards.
     */
    private void refreshCurrent() {
        if (!organiserMode && currentUser == null) { showLogin(); return; }
        ScrollPane before = currentScrollPane();
        double offset = before == null ? -1 : scrollOffset(before);
        navigate(currentView);
        ScrollPane after = currentScrollPane();
        if (offset > 0 && after != null) {
            contentHost.applyCss();
            contentHost.layout();                         // lay the new page out NOW, before a frame is drawn
            restoreScroll(after, offset);
        }
    }

    private ScrollPane currentScrollPane() {
        if (contentHost.getChildren().isEmpty()) return null;
        Node n = contentHost.getChildren().get(0);
        return n instanceof ScrollPane sp ? sp : null;
    }

    /** How many pixels the page is scrolled down. */
    private static double scrollOffset(ScrollPane sp) {
        Node content = sp.getContent();
        if (content == null) return 0;
        double range = content.getLayoutBounds().getHeight() - sp.getViewportBounds().getHeight();
        return range <= 0 ? 0 : sp.getVvalue() * range;
    }

    /** Scrolls a freshly built page back to the saved pixel offset once it has been laid out. */
    private static void restoreScroll(ScrollPane sp, double offset) {
        Runnable apply = () -> {
            sp.applyCss();
            sp.layout();
            Node content = sp.getContent();
            if (content == null) return;
            double range = content.getLayoutBounds().getHeight() - sp.getViewportBounds().getHeight();
            if (range > 0) sp.setVvalue(Math.min(1.0, offset / range));
        };
        apply.run();                                  // first pass immediately: no visible jump to the top
        Platform.runLater(apply);                     // safety pass in case wrapped text changed the height
    }

    private void loginAs(Student s) {
        organiserMode = false;
        currentUser = s;
        dismissedClashPrompts.clear();
        if (who != null) who.getSelectionModel().select(s);
        setStudentNav();
        profileMenu.setText(s.getName());
        MenuItem logoutItem = new MenuItem("Sign out");
        logoutItem.setOnAction(e -> logout());
        MenuItem switchHint = new MenuItem("Signed in as " + s.getId());
        switchHint.setDisable(true);
        MenuItem profileItem = new MenuItem("My profile");
        profileItem.setOnAction(e -> navigate("profile"));
        profileMenu.getItems().setAll(profileItem, switchHint, logoutItem);
        navigate("dashboard");
        say("Signed in as " + s.getName());
    }

    private void loginAsOrganiser() {
        organiserMode = true;
        currentUser = null;
        setOrganiserNav();
        profileMenu.setText("Abir Sen (Organiser)");
        MenuItem logoutItem = new MenuItem("Sign out");
        logoutItem.setOnAction(e -> logout());
        MenuItem roleHint = new MenuItem("Organiser — students cannot edit criteria");
        roleHint.setDisable(true);
        profileMenu.getItems().setAll(roleHint, logoutItem);
        navigate("organiser");
        say("Signed in as organiser Abir Sen");
    }

    private void setStudentNav() {
        navLinks.getChildren().setAll(
                navBtn("Dashboard", "dashboard"),
                navBtn("Events", "events"),
                navBtn("My Bookings", "bookings"),
                navBtn("Waiting List", "wait"),
                navBtn("Suggestions", "suggest"),
                navBtn("Live Test", "test")
        );
        navLinks.setVisible(true);
        navLinks.setManaged(true);
    }

    private void setOrganiserNav() {
        navLinks.getChildren().setAll(
                navBtn("Organiser", "organiser"),
                navBtn("Manage Events", "organiser-events")
        );
        navLinks.setVisible(true);
        navLinks.setManaged(true);
    }

    private void logout() {
        currentUser = null;
        organiserMode = false;
        navLinks.setVisible(false);
        navLinks.setManaged(false);
        profileMenu.setText("Sign in");
        MenuItem loginItem = new MenuItem("Sign in");
        loginItem.setOnAction(e -> showLogin());
        profileMenu.getItems().setAll(loginItem);
        showLogin();
        say("Signed out");
    }

    /** Demo credentials: full name + password 123. Organiser: Abir Sen / 123. */
    private void showLogin() {
        currentView = "login";
        organiserMode = false;
        currentUser = null;

        BorderPane page = new BorderPane();
        page.setStyle("-fx-background-color: " + BG + ";");

        // Top-right: Sign in as Student | Sign in as Organiser
        HBox topBar = new HBox(10);
        topBar.setAlignment(Pos.CENTER_RIGHT);
        topBar.setPadding(new Insets(16, 28, 0, 28));
        Button asStudent = new Button("Sign in as Student");
        asStudent.setStyle("-fx-background-color: " + WHITE + "; -fx-text-fill: " + INK
                + "; -fx-font-weight: 700; -fx-font-size: 13px; -fx-background-radius: 20; -fx-padding: 8 16; "
                + "-fx-border-color: " + LINE + "; -fx-border-radius: 20; -fx-cursor: hand;");
        Button asOrganiser = new Button("Sign in as Organiser");
        asOrganiser.setStyle("-fx-background-color: " + ACCENT + "; -fx-text-fill: white; -fx-font-weight: 700; "
                + "-fx-font-size: 13px; -fx-background-radius: 20; -fx-padding: 8 16; -fx-cursor: hand;");
        asStudent.setOnAction(e -> {
            // Focus student form (already shown)
            say("Sign in as a student (name + password 123)");
        });
        asOrganiser.setOnAction(e -> showOrganiserLogin());
        topBar.getChildren().addAll(asStudent, asOrganiser);
        page.setTop(topBar);

        VBox center = new VBox(22);
        center.setAlignment(Pos.CENTER);
        center.setPadding(new Insets(24, 48, 48, 48));

        Node bigLogo = loadLogo(56);
        Label brand = new Label("CrowdGrid");
        brand.setStyle("-fx-font-family: 'Georgia', 'Times New Roman', serif; -fx-font-size: 32px; -fx-font-weight: 800; -fx-text-fill: #0a1f5c;");
        Label brandSub = new Label("High-Concurrency Event Scheduling");
        brandSub.setStyle("-fx-font-size: 14px; -fx-text-fill: #1e3a8a; -fx-font-weight: 600;");
        VBox header = new VBox(8, bigLogo, brand, brandSub);
        header.setAlignment(Pos.CENTER);

        VBox card = new VBox(14);
        card.setMaxWidth(440);
        card.setPadding(new Insets(36, 40, 36, 40));
        card.setStyle("-fx-background-color: " + WHITE + "; -fx-background-radius: 16; "
                + "-fx-border-color: " + LINE + "; -fx-border-radius: 16; "
                + "-fx-effect: dropshadow(gaussian, rgba(15,23,42,0.08), 18, 0, 0, 4);");

        Label title = new Label("Student sign in");
        title.setStyle("-fx-font-size: 24px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        Label sub = new Label("Enter your name and password to continue. Organisers use the button at the top right.");
        sub.setWrapText(true);
        sub.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 13.5px;");

        TextField userField = new TextField();
        userField.setPromptText("Name or reg. no. (e.g. Asha, Aarav Sharma, S1)");
        userField.setStyle("-fx-padding: 12; -fx-font-size: 14px; -fx-background-radius: 8; -fx-border-color: " + LINE + "; -fx-border-radius: 8;");
        PasswordField passField = new PasswordField();
        passField.setPromptText("Password (demo: 123)");
        passField.setStyle("-fx-padding: 12; -fx-font-size: 14px; -fx-background-radius: 8; -fx-border-color: " + LINE + "; -fx-border-radius: 8;");

        Label err = new Label("");
        err.setStyle("-fx-text-fill: #ef4444; -fx-font-size: 13px;");

        Button loginBtn = solidBtn("Sign in", NAVY, WHITE);
        loginBtn.setMaxWidth(Double.MAX_VALUE);
        Runnable tryLogin = () -> {
            String id = userField.getText() == null ? "" : userField.getText().trim();
            String pw = passField.getText() == null ? "" : passField.getText();
            if (id.isEmpty()) {
                err.setText("Enter your name or reg. no. (S1, S2, …).");
                return;
            }
            if (!"123".equals(pw)) {
                err.setText("Incorrect password. Demo password is 123.");
                return;
            }
            // Organiser shortcut if they type Abir Sen here
            if (id.equalsIgnoreCase("Abir Sen") || id.equalsIgnoreCase("Abir") || id.equalsIgnoreCase("organiser")) {
                loginAsOrganiser();
                return;
            }
            String q = id.toLowerCase(Locale.ENGLISH);
            Student match = null;
            for (Student s : data.students) {
                if (s.getId().equalsIgnoreCase(id)) { match = s; break; }
            }
            if (match == null) {
                for (Student s : data.students) {
                    if (s.getName().equalsIgnoreCase(id)) { match = s; break; }
                }
            }
            if (match == null) {
                for (Student s : data.students) {
                    String first = s.getName().split("\\s+")[0];
                    if (first.equalsIgnoreCase(id)) { match = s; break; }
                }
            }
            if (match == null) {
                for (Student s : data.students) {
                    if (s.getName().toLowerCase(Locale.ENGLISH).contains(q)) { match = s; break; }
                }
            }
            if (match == null) {
                err.setText("No account found. Try Asha, Aarav, S1, or S2 (password 123).");
                return;
            }
            loginAs(match);
        };
        loginBtn.setOnAction(e -> tryLogin.run());
        passField.setOnAction(e -> tryLogin.run());

        Label nameLbl = new Label("Name");
        nameLbl.setStyle("-fx-font-size: 13px; -fx-font-weight: 700; -fx-text-fill: " + INK + ";");
        Label passLbl = new Label("Password");
        passLbl.setStyle("-fx-font-size: 13px; -fx-font-weight: 700; -fx-text-fill: " + INK + ";");

        card.getChildren().addAll(title, sub, nameLbl, userField, passLbl, passField, err, loginBtn);
        center.getChildren().addAll(header, card);
        page.setCenter(center);
        contentHost.getChildren().setAll(page);
    }

    /** Compact organiser credential form (Abir Sen / 123). */
    private void showOrganiserLogin() {
        currentView = "login";
        organiserMode = false;
        currentUser = null;

        BorderPane page = new BorderPane();
        page.setStyle("-fx-background-color: " + BG + ";");

        HBox topBar = new HBox(10);
        topBar.setAlignment(Pos.CENTER_RIGHT);
        topBar.setPadding(new Insets(16, 28, 0, 28));
        Button asStudent = new Button("Sign in as Student");
        asStudent.setStyle("-fx-background-color: " + WHITE + "; -fx-text-fill: " + INK
                + "; -fx-font-weight: 700; -fx-font-size: 13px; -fx-background-radius: 20; -fx-padding: 8 16; "
                + "-fx-border-color: " + LINE + "; -fx-border-radius: 20; -fx-cursor: hand;");
        Button asOrganiser = new Button("Sign in as Organiser");
        asOrganiser.setStyle("-fx-background-color: " + ACCENT + "; -fx-text-fill: white; -fx-font-weight: 700; "
                + "-fx-font-size: 13px; -fx-background-radius: 20; -fx-padding: 8 16; -fx-cursor: hand;");
        asStudent.setOnAction(e -> showLogin());
        asOrganiser.setOnAction(e -> showOrganiserLogin());
        topBar.getChildren().addAll(asStudent, asOrganiser);
        page.setTop(topBar);

        VBox center = new VBox(22);
        center.setAlignment(Pos.CENTER);
        center.setPadding(new Insets(24, 48, 48, 48));

        Node bigLogo = loadLogo(56);
        Label brand = new Label("CrowdGrid");
        brand.setStyle("-fx-font-family: 'Georgia', 'Times New Roman', serif; -fx-font-size: 32px; -fx-font-weight: 800; -fx-text-fill: #0a1f5c;");
        Label brandSub = new Label("Organiser console");
        brandSub.setStyle("-fx-font-size: 14px; -fx-text-fill: #1e3a8a; -fx-font-weight: 600;");
        VBox header = new VBox(8, bigLogo, brand, brandSub);
        header.setAlignment(Pos.CENTER);

        VBox card = new VBox(14);
        card.setMaxWidth(440);
        card.setPadding(new Insets(36, 40, 36, 40));
        card.setStyle("-fx-background-color: " + WHITE + "; -fx-background-radius: 16; "
                + "-fx-border-color: " + LINE + "; -fx-border-radius: 16; "
                + "-fx-effect: dropshadow(gaussian, rgba(15,23,42,0.08), 18, 0, 0, 4);");

        Label title = new Label("Organiser sign in");
        title.setStyle("-fx-font-size: 24px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        Label sub = new Label("Use the demo organiser account. Students cannot edit criteria or create events.");
        sub.setWrapText(true);
        sub.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 13.5px;");

        TextField userField = new TextField();
        userField.clear();
        userField.setPromptText("Enter organiser name (e.g. Abir Sen)");
        userField.setStyle("-fx-padding: 12; -fx-font-size: 14px; -fx-background-radius: 8; -fx-border-color: " + LINE + "; -fx-border-radius: 8;");
        PasswordField passField = new PasswordField();
        passField.setPromptText("Password (demo: 123)");
        passField.setStyle("-fx-padding: 12; -fx-font-size: 14px; -fx-background-radius: 8; -fx-border-color: " + LINE + "; -fx-border-radius: 8;");

        Label err = new Label("");
        err.setStyle("-fx-text-fill: #ef4444; -fx-font-size: 13px;");

        Button loginBtn = solidBtn("Sign in as organiser", ACCENT, WHITE);
        loginBtn.setMaxWidth(Double.MAX_VALUE);
        Runnable tryLogin = () -> {
            String id = userField.getText() == null ? "" : userField.getText().trim();
            String pw = passField.getText() == null ? "" : passField.getText();
            if (id.isEmpty()) {
                err.setText("Enter organiser name (Abir Sen).");
                return;
            }
            if (!"123".equals(pw)) {
                err.setText("Incorrect password. Demo password is 123.");
                return;
            }
            if (!(id.equalsIgnoreCase("Abir Sen") || id.equalsIgnoreCase("Abir") || id.equalsIgnoreCase("organiser"))) {
                err.setText("Unknown organiser. Demo account is Abir Sen.");
                return;
            }
            loginAsOrganiser();
        };
        loginBtn.setOnAction(e -> tryLogin.run());
        passField.setOnAction(e -> tryLogin.run());

        Label nameLbl = new Label("Organiser name");
        nameLbl.setStyle("-fx-font-size: 13px; -fx-font-weight: 700; -fx-text-fill: " + INK + ";");
        Label passLbl = new Label("Password");
        passLbl.setStyle("-fx-font-size: 13px; -fx-font-weight: 700; -fx-text-fill: " + INK + ";");

        card.getChildren().addAll(title, sub, nameLbl, userField, passLbl, passField, err, loginBtn);
        center.getChildren().addAll(header, card);
        page.setCenter(center);
        contentHost.getChildren().setAll(page);
    }

    /** Official logo mark (transparent PNG) — exact artwork, crisp scaling. */
    private Node loadLogo(double size) {
        ImageView iv = new ImageView();
        try {
            var url = getClass().getResource("/crowdgrid/logo.png");
            if (url == null) {
                java.io.File f = new java.io.File("src/main/resources/crowdgrid/logo.png");
                if (f.exists()) url = f.toURI().toURL();
            }
            if (url != null) {
                // load full resolution; ImageView scales smoothly
                Image img = new Image(url.toExternalForm(), 0, 0, true, true);
                iv.setImage(img);
            }
        } catch (Exception ignored) { }
        iv.setPreserveRatio(true);
        iv.setFitHeight(size);
        iv.setSmooth(true);
        return iv;
    }

    private void showDashboard() {
        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: " + BG + "; -fx-background-color: " + BG + ";");
        VBox page = new VBox(22);
        page.setPadding(new Insets(24, 36, 40, 36));

        page.getChildren().add(buildHero());
        page.getChildren().add(buildMetricRow());
        page.getChildren().add(sectionTitle("DISCOVER", "Upcoming Events",
                "Workshops, contests and campus festivals open for booking right now."));
        page.getChildren().add(buildFilterChips());
        page.getChildren().add(buildEventCardGrid(filteredEvents()));

        scroll.setContent(page);
        contentHost.getChildren().setAll(scroll);
    }

    private Node buildHero() {
        HBox hero = new HBox(24);
        hero.setPadding(new Insets(36, 40, 36, 40));
        // solid dark navy so text is always readable (gradient can fail on some themes)
        hero.setStyle(
                "-fx-background-color: linear-gradient(from 0% 0% to 100% 100%, #0b1220 0%, #132038 55%, #1a3358 100%);"
                + "-fx-background-radius: 20;");

        VBox left = new VBox(14);
        left.setMaxWidth(560);
        Label title = new Label("High-Concurrency\nEvent Scheduling");
        title.setStyle("-fx-text-fill: #ffffff; -fx-font-size: 40px; -fx-font-weight: 800; -fx-font-family: 'Georgia', 'Times New Roman', serif;");
        Label tag = new Label("Smart Booking. Fair Access. Zero Overbooking.");
        tag.setStyle("-fx-text-fill: #93c5fd; -fx-font-size: 17px; -fx-font-weight: 600;");
        Label body = new Label("CrowdGrid helps students book college events efficiently while preventing schedule conflicts, overbooking and unfair seat allocation.");
        body.setWrapText(true);
        body.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 14.5px;");
        body.setMaxWidth(480);

        Button explore = solidBtn("Explore Events", "#ffffff", "#0f172a");
        explore.setOnAction(e -> navigate("events"));
        Button live = new Button("Live Concurrent Test");
        live.setStyle("-fx-background-color: transparent; -fx-text-fill: #e2e8f0; -fx-border-color: #64748b; "
                + "-fx-border-radius: 10; -fx-background-radius: 10; -fx-padding: 10 16; -fx-font-weight: 700; -fx-cursor: hand;");
        live.setOnAction(e -> navigate("test"));
        HBox ctas = new HBox(12, explore, live);

        left.getChildren().addAll(title, tag, body, ctas);

        VBox next = new VBox(10);
        next.setPadding(new Insets(20));
        next.setPrefWidth(320);
        next.setStyle("-fx-background-color: rgba(15,23,42,0.55); -fx-background-radius: 16; -fx-border-color: #334155; -fx-border-radius: 16;");
        Label nextLbl = new Label("YOUR NEXT SESSION");
        nextLbl.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 10px; -fx-font-weight: 700;");
        Student s = currentUser;
        Event nextEv = (s != null && !s.getSchedule().isEmpty()) ? s.getSchedule().get(0) : null;
        if (nextEv == null) {
            Label none = new Label("No confirmed booking yet.\nPick an event to get started.");
            none.setStyle("-fx-text-fill: #e2e8f0; -fx-font-size: 13px;");
            none.setWrapText(true);
            next.getChildren().addAll(nextLbl, none);
        } else {
            Label nName = new Label(nextEv.getName());
            nName.setStyle("-fx-text-fill: #ffffff; -fx-font-size: 16px; -fx-font-weight: 700;");
            nName.setWrapText(true);
            Label nWhen = new Label(nextEv.getStart().format(DAY) + " | "
                    + range(nextEv));
            nWhen.setStyle("-fx-text-fill: #cbd5e1; -fx-font-size: 12px;");
            Label nVenue = new Label("Venue: " + (nextEv.getVenue().isBlank() ? "Campus" : nextEv.getVenue()));
            nVenue.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 12px;");
            next.getChildren().addAll(nextLbl, nName, nWhen, nVenue);
        }

        VBox features = new VBox(10);
        features.getChildren().addAll(
                featureRow("1", "Clash check", "Blocks overlapping sessions"),
                featureRow("2", "Capacity guard", "Never sells a seat twice"),
                featureRow("3", "Priority queue", "Configurable ranking rules")
        );
        next.getChildren().add(features);

        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        hero.getChildren().addAll(left, sp, next);
        return hero;
    }

    private HBox featureRow(String icon, String title, String sub) {
        Label i = new Label(icon);
        i.setStyle("-fx-font-size: 14px;");
        VBox t = new VBox(1);
        Label a = new Label(title);
        a.setStyle("-fx-text-fill: white; -fx-font-size: 12px; -fx-font-weight: 700;");
        Label b = new Label(sub);
        b.setStyle("-fx-text-fill: #94a3b8; -fx-font-size: 11px;");
        t.getChildren().addAll(a, b);
        HBox row = new HBox(10, i, t);
        row.setAlignment(Pos.CENTER_LEFT);
        return row;
    }

    private HBox buildMetricRow() {
        Student s = currentUser;
        int myConfirmed = s == null ? 0 : s.getSchedule().size();
        int myWait = 0;
        if (s != null) {
            for (Event e : data.events)
                if (e.getWaitlist().anyMatch(w -> w.getStudent() == s)) myWait++;
        }
        int open = data.events.stream().mapToInt(Event::seatsLeft).sum();
        int waitingTotal = data.events.stream().mapToInt(e -> e.getWaitlist().size()).sum();
        long fullEvents = data.events.stream().filter(e -> !e.hasFreeSeat()).count();

        HBox row = new HBox(14);
        row.getChildren().addAll(
                metricCard("📅", String.valueOf(data.events.size()), "Upcoming Events", "Across the next weeks"),
                metricCard("🎫", String.valueOf(myConfirmed + myWait), "My Bookings",
                        myConfirmed + " confirmed | " + myWait + " waitlisted"),
                metricCard("💺", String.valueOf(open), "Available Seats", "Free seats across all events"),
                metricCard("📋", String.valueOf(waitingTotal), "Waiting List", "Ranked by event policy"),
                metricCard("🔥", String.valueOf(fullEvents), "Sold Out", "Events at full capacity")
        );
        for (Node n : row.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);
        return row;
    }

    private VBox metricCard(String icon, String value, String title, String sub) {
        Label ic = new Label(icon);
        ic.setStyle("-fx-font-size: 18px;");
        Label v = new Label(value);
        v.setStyle("-fx-font-size: 32px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        Label t = new Label(title);
        t.setStyle("-fx-font-size: 14.5px; -fx-font-weight: 700; -fx-text-fill: " + INK + ";");
        Label s = new Label(sub);
        s.setStyle("-fx-font-size: 11px; -fx-text-fill: " + MUTED + ";");
        s.setWrapText(true);
        VBox box = new VBox(4, ic, v, t, s);
        box.setPadding(new Insets(16, 18, 16, 18));
        box.setStyle("-fx-background-color: " + WHITE + "; -fx-background-radius: 14; "
                + "-fx-border-color: " + LINE + "; -fx-border-radius: 14; -fx-effect: dropshadow(gaussian, rgba(15,23,42,0.06), 10, 0, 0, 2);");
        box.setPrefWidth(180);
        return box;
    }

    // ===================== EVENTS (cards) =====================

    private void showEvents() {
        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: " + BG + "; -fx-background-color: " + BG + ";");
        VBox page = new VBox(18);
        page.setPadding(new Insets(24, 36, 40, 36));
        page.getChildren().add(sectionTitle("CATALOGUE", "All Events", "Filter by category, then book or join a waiting list."));
        page.getChildren().add(buildFilterChips());
        page.getChildren().add(buildEventCardGrid(filteredEvents()));
        scroll.setContent(page);
        contentHost.getChildren().setAll(scroll);
    }

    private HBox buildFilterChips() {
        String[] cats = {"All", "Workshop", "Coding", "Security", "Hackathon", "Community", "Cultural", "Seminar", "Design"};
        HBox row = new HBox(8);
        row.setAlignment(Pos.CENTER_LEFT);
        for (String c : cats) {
            boolean on = c.equals(categoryFilter);
            Button chip = new Button(c);
            chip.setStyle(on
                    ? "-fx-background-color: " + INK + "; -fx-text-fill: white; -fx-background-radius: 20; -fx-font-weight: 700; -fx-padding: 7 14; -fx-cursor: hand;"
                    : "-fx-background-color: " + WHITE + "; -fx-text-fill: " + MUTED + "; -fx-background-radius: 20; -fx-border-color: " + LINE
                    + "; -fx-border-radius: 20; -fx-font-weight: 600; -fx-padding: 7 14; -fx-cursor: hand;");
            chip.setOnAction(e -> {
                categoryFilter = c;
                refreshCurrent();
            });
            row.getChildren().add(chip);
        }
        return row;
    }

    private List<Event> filteredEvents() {
        if ("All".equals(categoryFilter)) return data.events;
        return data.events.stream()
                .filter(e -> e.getCategory().equalsIgnoreCase(categoryFilter))
                .collect(Collectors.toList());
    }

    private FlowPane buildEventCardGrid(List<Event> events) {
        return buildEventCardGrid(events, null);
    }

    private FlowPane buildEventCardGrid(List<Event> events, Runnable afterBook) {
        FlowPane grid = new FlowPane(16, 16);
        grid.setPrefWrapLength(1180);
        for (Event e : events) grid.getChildren().add(eventCard(e, afterBook));
        if (events.isEmpty()) {
            Label empty = new Label("No events in this category.");
            empty.setStyle("-fx-text-fill: " + MUTED + ";");
            grid.getChildren().add(empty);
        }
        return grid;
    }

    private VBox eventCard(Event e) {
        return eventCard(e, null);
    }

    private VBox eventCard(Event e, Runnable afterBook) {
        VBox card = new VBox();
        card.setPrefWidth(340);
        card.setStyle("-fx-background-color: " + WHITE + "; -fx-background-radius: 16; "
                + "-fx-border-color: " + LINE + "; -fx-border-radius: 16; "
                + "-fx-effect: dropshadow(gaussian, rgba(15,23,42,0.07), 14, 0, 0, 3); -fx-cursor: hand;");

        // header strip
        HBox head = new HBox();
        head.setPadding(new Insets(14, 16, 14, 16));
        head.setAlignment(Pos.CENTER_LEFT);
        String headerColor = categoryColor(e.getCategory());
        head.setStyle("-fx-background-color: " + headerColor + "; -fx-background-radius: 16 16 0 0;");
        Label cat = new Label(e.getCategory().toUpperCase(Locale.ENGLISH));
        cat.setStyle("-fx-text-fill: rgba(255,255,255,0.9); -fx-font-size: 12px; -fx-font-weight: 800; -fx-letter-spacing: 1;");
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        int left = e.seatsLeft();
        Label seats = new Label(left == 0 ? "Full" : left + " seats left");
        seats.setStyle("-fx-background-color: rgba(255,255,255,0.18); -fx-text-fill: white; -fx-background-radius: 12; "
                + "-fx-padding: 3 10; -fx-font-size: 11px; -fx-font-weight: 700;");
        head.getChildren().addAll(cat, sp, seats);

        VBox body = new VBox(8);
        body.setPadding(new Insets(16, 18, 18, 18));
        Label name = new Label(e.getName());
        name.setStyle("-fx-font-size: 19px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        name.setWrapText(true);
        Label desc = new Label(e.getDescription().isBlank() ? e.getCategory() + " event on campus." : e.getDescription());
        desc.setWrapText(true);
        desc.setStyle("-fx-text-fill: #475569; -fx-font-size: 13.5px; -fx-font-weight: 600;");
        desc.setMaxHeight(48);

        Label date = new Label("📅  " + e.getStart().format(DAY));
        Label time = new Label("🕐  " + range(e));
        Label venue = new Label("📍  " + (e.getVenue().isBlank() ? "Campus" : e.getVenue()));
        Label club = new Label("👥  " + (e.getOrganizingClub().isBlank() ? "Organisers" : e.getOrganizingClub()));
        for (Label l : List.of(date, time, venue, club))
            l.setStyle("-fx-text-fill: #334155; -fx-font-size: 13px; -fx-font-weight: 600;");

        double ratio = e.fillRatio();
        Label fill = new Label(e.getBooked() + " / " + e.getCapacity() + " filled    "
                + Math.round((1 - ratio) * 100) + "% free");
        fill.setStyle("-fx-text-fill: #334155; -fx-font-size: 12.5px; -fx-font-weight: 700;");
        Node bar = buildProgressBar(ratio, 300);

        Student me = currentUser;
        boolean confirmed = me != null && me.getSchedule().contains(e);
        boolean waiting = me != null && e.getWaitlist().anyMatch(w -> w.getStudent() == me);

        Button action;
        Runnable bookThen = () -> {
            boolean ok = doBook(e);
            if (ok && afterBook != null) afterBook.run();
        };
        if (confirmed) {
            action = softBtn("Confirmed | in schedule");
            action.setDisable(true);
        } else if (waiting) {
            action = softBtn("Waitlisted | view rank");
            action.setOnAction(ev -> {
                if (afterBook != null) afterBook.run();
                navigate("wait");
            });
        } else if (left == 0) {
            action = solidBtn("Join Waiting List", INK, WHITE);
            action.setOnAction(ev -> bookThen.run());
        } else {
            action = solidBtn("Book Now", INK, WHITE);
            action.setOnAction(ev -> bookThen.run());
        }
        action.setMaxWidth(Double.MAX_VALUE);

        Label policy = new Label("Priority: " + e.getPriorityPolicy().summary());
        policy.setStyle("-fx-text-fill: #64748b; -fx-font-size: 11.5px; -fx-font-weight: 600;");
        policy.setWrapText(true);

        body.getChildren().addAll(name, desc, date, time, venue, club, fill, bar, policy, action);
        card.getChildren().addAll(head, body);

        card.setOnMouseClicked(ev -> {
            if (ev.getClickCount() == 2) openEventDetail(e);
        });
        return card;
    }


    /** Demo-style progress: gray track, proportional blue fill (not full-width). */
    private Node buildProgressBar(double ratio, double width) {
        ratio = Math.max(0, Math.min(1, ratio));
        String fillColor = ratio >= 0.95 ? "#ef4444" : ratio >= 0.70 ? "#f59e0b" : ratio > 0 ? "#3b82f6" : "transparent";
        double h = 7;

        HBox track = new HBox();
        track.setAlignment(Pos.CENTER_LEFT);
        track.setMinHeight(h);
        track.setPrefHeight(h);
        track.setMaxHeight(h);
        track.setMaxWidth(Double.MAX_VALUE);
        track.setStyle("-fx-background-color: #e5e7eb; -fx-background-radius: 999;");
        HBox.setHgrow(track, Priority.ALWAYS);

        if (ratio > 0) {
            // small fills still visible, but never force near-full
            double visual = Math.max(ratio, 0.02);
            Region fill = new Region();
            fill.setMinHeight(h);
            fill.setPrefHeight(h);
            fill.setMaxHeight(h);
            fill.setStyle("-fx-background-color: " + fillColor + "; -fx-background-radius: 999;");
            // width = visual * track width; use binding after layout
            fill.prefWidthProperty().bind(track.widthProperty().multiply(visual));
            fill.minWidthProperty().bind(fill.prefWidthProperty());
            fill.maxWidthProperty().bind(fill.prefWidthProperty());
            track.getChildren().add(fill);
        }
        return track;
    }

    private String categoryColor(String cat) {
        return switch (cat.toLowerCase(Locale.ENGLISH)) {
            case "workshop" -> "#1e3a5f";
            case "coding" -> "#14532d";
            case "security" -> "#4c1d95";
            case "hackathon" -> "#7c2d12";
            case "design" -> "#831843";
            case "community" -> "#164e63";
            case "cultural" -> "#5b21b6";
            default -> "#1e293b";
        };
    }

    private void openEventDetail(Event e) {
        Dialog<Void> d = new Dialog<>();
        d.setTitle(e.getName());
        d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);
        VBox box = new VBox(10);
        box.setPadding(new Insets(16));
        Label policyNote = new Label("Policy: " + e.getPriorityPolicy().summary());
        policyNote.setWrapText(true);
        policyNote.setStyle("-fx-text-fill: " + MUTED + ";");
        box.getChildren().addAll(
                new Label(e.getName()),
                new Label(e.getDescription()),
                new Label(e.getStart().format(DAY) + "  " + range(e)),
                new Label(e.getVenue()),
                new Label("Club: " + e.getOrganizingClub()),
                new Label("Seats: " + e.getBooked() + "/" + e.getCapacity()),
                policyNote
        );
        d.getDialogPane().setContent(box);
        d.showAndWait();
    }

    // ===================== BOOKINGS =====================

    private void showBookings() {
        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: " + BG + "; -fx-background-color: " + BG + ";");
        VBox page = new VBox(18);
        page.setPadding(new Insets(24, 36, 40, 36));

        Student s = currentUser;
        if (s == null) {
            page.getChildren().add(new Label("Sign in to view your schedule."));
            scroll.setContent(page);
            contentHost.getChildren().setAll(scroll);
            return;
        }

        // left: schedule timeline, right: engine verdict
        HBox split = new HBox(20);

        VBox schedule = new VBox(14);
        schedule.setPadding(new Insets(22));
        schedule.setStyle("-fx-background-color: " + WHITE + "; -fx-background-radius: 16; -fx-border-color: " + LINE + "; -fx-border-radius: 16;");
        HBox.setHgrow(schedule, Priority.ALWAYS);

        Label eye = new Label("THIS MONTH");
        eye.setStyle("-fx-text-fill: " + ACCENT + "; -fx-font-size: 12px; -fx-font-weight: 800;");
        Label title = new Label("My Schedule");
        title.setStyle("-fx-font-size: 26px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        Label sub = new Label("Every session you are registered for, in time order.");
        sub.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 13.5px;");

        List<Event> confirmed = new ArrayList<>(s.getSchedule());
        confirmed.sort((a, b) -> a.getStart().compareTo(b.getStart()));

        HBox head = new HBox();
        head.setAlignment(Pos.CENTER_LEFT);
        VBox headText = new VBox(4, eye, title, sub);
        Region sp = new Region();
        HBox.setHgrow(sp, Priority.ALWAYS);
        head.getChildren().addAll(headText, sp);
        schedule.getChildren().add(head);

        // confirmed rows
        for (Event e : confirmed) {
            schedule.getChildren().add(scheduleRow(e, "Confirmed", TEAL));
        }
        for (Event e : data.events) {
            if (e.getWaitlist().anyMatch(w -> w.getStudent() == s))
                schedule.getChildren().add(scheduleRow(e, "Waitlisted", "#d97706"));
        }
        if (confirmed.isEmpty() && schedule.getChildren().size() == 1) {
            Label empty = new Label("No bookings yet. Open Events and book a seat.");
            empty.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 14px;");
            schedule.getChildren().add(empty);
        }

        // engine verdict panel
        VBox verdict = new VBox(14);
        verdict.setPrefWidth(340);
        verdict.setPadding(new Insets(22));
        verdict.setStyle("-fx-background-color: " + WHITE + "; -fx-background-radius: 16; -fx-border-color: " + LINE + "; -fx-border-radius: 16;");
        Label vEye = new Label("ENGINE VERDICT");
        vEye.setStyle("-fx-text-fill: " + ACCENT + "; -fx-font-size: 12px; -fx-font-weight: 800;");
        Label vTitle = new Label("Booking Status");
        vTitle.setStyle("-fx-font-size: 22px; -fx-font-weight: 800;");
        Label vSub = new Label("Snapshot for your current schedule.");
        vSub.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 13px;");
        int waitN = 0;
        for (Event e : data.events)
            if (e.getWaitlist().anyMatch(w -> w.getStudent() == s)) waitN++;
        long seatsHeld = confirmed.stream().mapToLong(e -> 1).sum();
        long freeNearby = data.events.stream().filter(Event::hasFreeSeat).count();
        GridPane stats = new GridPane();
        stats.setHgap(10); stats.setVgap(10);
        stats.add(miniStat(String.format("%02d", confirmed.size()), "Confirmed", "Seat locked in", TEAL), 0, 0);
        stats.add(miniStat(String.format("%02d", waitN), "Waitlisted", "Priority ranked", "#d97706"), 1, 0);
        stats.add(miniStat(String.format("%02d", seatsHeld), "In schedule", "No overlaps allowed", ACCENT), 0, 1);
        stats.add(miniStat(String.format("%02d", freeNearby), "Open events", "Still bookable", MUTED), 1, 1);
        verdict.getChildren().addAll(vEye, vTitle, vSub, stats);

        split.getChildren().addAll(schedule, verdict);
        page.getChildren().add(split);
        scroll.setContent(page);
        contentHost.getChildren().setAll(scroll);
    }

    private HBox scheduleRow(Event e, String status, String color) {
        HBox row = new HBox(14);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(14));
        row.setStyle("-fx-background-color: #f8fafc; -fx-background-radius: 12; -fx-border-color: " + LINE + "; -fx-border-radius: 12;");

        VBox dateBox = new VBox(2);
        dateBox.setAlignment(Pos.CENTER);
        dateBox.setMinWidth(48);
        Label day = new Label(String.valueOf(e.getStart().getDayOfMonth()));
        day.setStyle("-fx-font-size: 20px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        Label mon = new Label(e.getStart().getMonth().name().substring(0, 3));
        mon.setStyle("-fx-font-size: 11px; -fx-font-weight: 700; -fx-text-fill: " + MUTED + ";");
        Label wd = new Label(e.getStart().getDayOfWeek().name().substring(0, 3));
        wd.setStyle("-fx-font-size: 11px; -fx-text-fill: " + MUTED + ";");
        dateBox.getChildren().addAll(day, mon, wd);

        VBox info = new VBox(4);
        HBox.setHgrow(info, Priority.ALWAYS);
        Label name = new Label(e.getName());
        name.setStyle("-fx-font-size: 15px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        Label meta = new Label(range(e)
                + "   " + (e.getVenue().isBlank() ? "Campus" : e.getVenue()));
        meta.setStyle("-fx-font-size: 12.5px; -fx-font-weight: 600; -fx-text-fill: #475569;");
        info.getChildren().addAll(name, meta);
        if ("Waitlisted".equals(status)) {
            Label rankHint = new Label("On priority waiting list - policy: " + e.getPriorityPolicy().summary());
            rankHint.setWrapText(true);
            rankHint.setStyle("-fx-text-fill: #d97706; -fx-font-size: 12px; -fx-font-weight: 600;");
            info.getChildren().add(rankHint);
        }

        Label badge = new Label("  " + status + "  ");
        badge.setStyle("-fx-background-color: " + color + "22; -fx-text-fill: " + color
                + "; -fx-background-radius: 12; -fx-font-weight: 800; -fx-font-size: 12px; -fx-padding: 5 8;");

        Button cancel = solidBtn("Cancel", "#ef4444", WHITE);
        cancel.setOnAction(ev -> doCancel(e, "Confirmed".equals(status) ? "CONFIRMED" : "WAITING"));

        row.getChildren().addAll(dateBox, info, badge, cancel);
        return row;
    }

    private VBox miniStat(String num, String title, String sub, String accent) {
        VBox box = new VBox(4);
        box.setPadding(new Insets(14));
        box.setStyle("-fx-background-color: #f8fafc; -fx-background-radius: 12; -fx-border-color: " + LINE + "; -fx-border-radius: 12;");
        Label n = new Label(num);
        n.setStyle("-fx-font-size: 26px; -fx-font-weight: 800; -fx-text-fill: " + accent + ";");
        Label t = new Label(title);
        t.setStyle("-fx-font-size: 13px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        Label s = new Label(sub);
        s.setStyle("-fx-font-size: 11.5px; -fx-text-fill: " + MUTED + ";");
        box.getChildren().addAll(n, t, s);
        box.setPrefWidth(140);
        return box;
    }

    private void showWaiting() {
        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: " + BG + "; -fx-background-color: " + BG + ";");
        VBox page = new VBox(16);
        page.setPadding(new Insets(24, 36, 40, 36));

        Label eye = new Label("FAIR ACCESS");
        eye.setStyle("-fx-text-fill: " + ACCENT + "; -fx-font-size: 12px; -fx-font-weight: 800;");
        Label title = new Label("Priority Waiting List");
        title.setStyle("-fx-font-size: 28px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        Label sub = new Label("When an event fills up, seats are released by the event policy - club, year, CGPA, then booking time.");
        sub.setWrapText(true);
        sub.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 14px;");
        page.getChildren().addAll(eye, title, sub);

        // chips of events that have waiters
        HBox chips = new HBox(8);
        chips.setAlignment(Pos.CENTER_LEFT);
        List<Event> waitingEvents = new ArrayList<>();
        for (Event e : data.events) {
            if (e.getWaitlist().size() > 0) waitingEvents.add(e);
        }
        if (waitingEvents.isEmpty()) {
            Label empty = new Label("No one is waiting yet. Fill a small event (HackNova has 2 seats) to demo ranking.");
            empty.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 14px;");
            page.getChildren().add(empty);
        } else {
            for (Event e : waitingEvents) {
                Button chip = new Button(e.getName() + "  " + e.getWaitlist().size());
                chip.setStyle("-fx-background-color: " + NAVY + "; -fx-text-fill: white; -fx-font-weight: 800; "
                        + "-fx-background-radius: 16; -fx-padding: 8 14; -fx-font-size: 13px;");
                chips.getChildren().add(chip);
            }
            page.getChildren().add(chips);
            for (Event e : waitingEvents) page.getChildren().add(waitTableCard(e));
        }

        scroll.setContent(page);
        contentHost.getChildren().setAll(scroll);
    }

    private VBox waitTableCard(Event e) {
        VBox box = new VBox(12);
        box.setPadding(new Insets(18));
        box.setStyle("-fx-background-color: " + WHITE + "; -fx-background-radius: 14; -fx-border-color: " + LINE + "; -fx-border-radius: 14;");

        Label head = new Label(e.getName() + "  ·  " + e.getBooked() + "/" + e.getCapacity()
                + " seats  ·  " + e.getWaitlist().size() + " waiting");
        head.setStyle("-fx-font-size: 15px; -fx-font-weight: 800;");
        Label pol = new Label("Policy: " + e.getPriorityPolicy().summary());
        pol.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 13px; -fx-font-weight: 600;");
        box.getChildren().addAll(head, pol);

        // Every row (the header too) is ONE HBox with the same fixed column widths and the cells
        // centred vertically, so the columns and the separator lines stay aligned even when a
        // "reason" wraps onto two lines.
        final double W_RANK = 44;
        final double W_YEAR = 56;
        final double W_CGPA = 64;
        final double W_STATUS = 96;

        VBox table = new VBox(0);
        String[] headers = {"#", "Student & reason", "Year", "CGPA", "Status"};
        Label[] head2 = new Label[headers.length];
        for (int i = 0; i < headers.length; i++) {
            head2[i] = new Label(headers[i]);
            head2[i].setStyle("-fx-font-size: 11px; -fx-font-weight: 800; -fx-text-fill: " + MUTED + ";");
        }
        table.getChildren().add(waitRow(head2[0], head2[1], head2[2], head2[3], head2[4],
                W_RANK, W_YEAR, W_CGPA, W_STATUS, true, false));

        int rank = 1;
        for (WaitEntry w : e.getWaitlist().sorted()) {
            Student st = w.getStudent();

            Label r = new Label(String.valueOf(rank));
            r.setStyle("-fx-font-weight: 800; -fx-font-size: 14px;"
                    + (rank == 1 ? " -fx-text-fill: " + TEAL + ";" : ""));

            VBox whoBox = new VBox(2);
            Label nm = new Label(st.getName() + "  ·  " + st.getId() + (currentUser == st ? "  (you)" : ""));
            nm.setStyle("-fx-font-weight: 800; -fx-font-size: 14px;");
            Label why = new Label(e.getPriorityPolicy().explain(st, e));
            why.setWrapText(true);
            why.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 12px; -fx-font-weight: 600;");
            whoBox.getChildren().addAll(nm, why);

            Label year = new Label(String.valueOf(st.getYear()));
            year.setStyle("-fx-font-weight: 700; -fx-font-size: 13px;");
            Label cgpa = new Label(String.format("%.2f", st.getCgpa()));
            cgpa.setStyle("-fx-font-weight: 700; -fx-font-size: 13px;");

            String statusText = rank == 1 ? "Next up" : "Waiting";
            String statusColor = rank == 1 ? TEAL : "#d97706";
            Label status = new Label(statusText);
            status.setPadding(new Insets(3, 12, 3, 12));
            status.setStyle("-fx-background-color: " + statusColor + "22; -fx-text-fill: " + statusColor
                    + "; -fx-background-radius: 12; -fx-font-weight: 800; -fx-font-size: 12px;");

            table.getChildren().add(waitRow(r, whoBox, year, cgpa, status,
                    W_RANK, W_YEAR, W_CGPA, W_STATUS, false, currentUser == st));
            rank++;
        }

        box.getChildren().add(table);
        // Priority policy is set by organisers / system — students cannot edit it from the app
        return box;
    }

    /** A fixed-width cell: its content is vertically centred and always the same width in every row. */
    private HBox waitCell(Node content, double width) {
        HBox cell = new HBox(content);
        cell.setAlignment(Pos.CENTER_LEFT);
        cell.setMinWidth(width);
        cell.setPrefWidth(width);
        cell.setMaxWidth(width);
        return cell;
    }

    /** One row of the waiting-list table (header or data). */
    private HBox waitRow(Node rank, Node who, Node year, Node cgpa, Node status,
                         double wRank, double wYear, double wCgpa, double wStatus,
                         boolean header, boolean mine) {
        HBox row = new HBox(14);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(header ? 8 : 11, 8, header ? 8 : 11, 8));
        String line = header ? "" : " -fx-border-color: " + LINE + "; -fx-border-width: 1 0 0 0;";
        String hilite = mine ? " -fx-background-color: #fef9c3;" : "";
        row.setStyle(line + hilite);

        if (who instanceof Region rg) {
            rg.setMinWidth(180);
            rg.setPrefWidth(320);
            rg.setMaxWidth(Double.MAX_VALUE);
        }
        HBox.setHgrow(who, Priority.ALWAYS);
        row.getChildren().addAll(waitCell(rank, wRank), who, waitCell(year, wYear),
                waitCell(cgpa, wCgpa), waitCell(status, wStatus));
        return row;
    }

    private void showSuggestions() {
        VBox page = new VBox(16);
        page.setPadding(new Insets(24, 36, 40, 36));
        page.getChildren().add(sectionTitle("SMART ALTERNATIVES", "Suggestions",
                "Events with free seats and no clash with your timetable."));
        Student s = currentUser;
        if (s == null || s.getSchedule().isEmpty()) {
            page.getChildren().add(new Label("Book something first, or pick any event as a reference."));
            FlowPane grid = buildEventCardGrid(data.events.stream().filter(Event::hasFreeSeat).limit(6).collect(Collectors.toList()));
            page.getChildren().add(grid);
        } else {
            Event ref = s.getSchedule().get(0);
            List<Event> alts = data.engine.suggest(s, ref, data.events);
            page.getChildren().add(new Label("Based around: " + ref.getName()));
            page.getChildren().add(buildEventCardGrid(alts.isEmpty()
                    ? data.events.stream().filter(Event::hasFreeSeat).limit(3).collect(Collectors.toList())
                    : alts));
        }
        ScrollPane scroll = new ScrollPane(page);
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: " + BG + "; -fx-background-color: " + BG + ";");
        contentHost.getChildren().setAll(scroll);
    }

    // ===================== LIVE TEST =====================

    // ===================== PROFILE =====================

    /** Lets the signed-in student edit the details that the waiting-list rules use. */
    private void showProfile() {
        Student s = currentUser;
        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: " + BG + "; -fx-background-color: " + BG + ";");
        VBox page = new VBox(18);
        page.setPadding(new Insets(24, 36, 40, 36));
        page.getChildren().add(sectionTitle("ACCOUNT", "My Profile",
                "Username is fixed. You can edit your name, contact details, year, CGPA and clubs — these affect waiting-list rank."));

        // Username is the system id (S1, S2, …) and cannot be changed
        Label regLabel = new Label(s.getId());
        regLabel.setStyle("-fx-font-size: 13px; -fx-font-weight: 800; -fx-text-fill: " + MUTED
                + "; -fx-background-color: #f1f5f9; -fx-background-radius: 8; -fx-padding: 6 12;");

        TextField nameField = new TextField(s.getName());
        nameField.setPromptText("Full name");
        TextField emailField = new TextField(s.getEmail() == null ? "" : s.getEmail());
        emailField.setPromptText("name@college.edu (optional)");
        TextField phoneField = new TextField(s.getPhone() == null ? "" : s.getPhone());
        phoneField.setPromptText("Phone (optional)");

        ComboBox<String> branch = new ComboBox<>(FXCollections.observableArrayList(ProfileOptions.BRANCHES));
        branch.setValue(s.getBranch());
        ComboBox<Integer> year = new ComboBox<>(FXCollections.observableArrayList(ProfileOptions.YEARS));
        year.setValue(s.getYear());
        TextField cgpa = new TextField(String.valueOf(s.getCgpa()));
        cgpa.setPromptText("e.g. 8.7");
        for (Control c : List.of(nameField, emailField, phoneField, branch, year, cgpa)) c.setPrefWidth(280);

        FlowPane clubBox = new FlowPane(14, 10);
        List<CheckBox> boxes = new ArrayList<>();
        for (String club : ProfileOptions.CLUBS) {
            CheckBox cb = new CheckBox(club);
            cb.setSelected(s.isMemberOf(club));
            boxes.add(cb);
            clubBox.getChildren().add(cb);
        }

        Label score = new Label();
        score.setStyle("-fx-background-color: #eef2ff; -fx-background-radius: 10; -fx-padding: 10 14; -fx-text-fill: #3730a3;");
        Runnable updateScore = () -> {
            try {
                double g = Double.parseDouble(cgpa.getText().trim());
                int y = year.getValue() == null ? 0 : year.getValue();
                score.setText(String.format("Year × 10 + CGPA = %.1f   (used by events that rank seniors first)", y * 10 + g));
            } catch (NumberFormatException ex) {
                score.setText("Enter your CGPA as a number to see your score");
            }
        };
        updateScore.run();
        cgpa.textProperty().addListener((o, a, b) -> updateScore.run());
        year.setOnAction(e -> updateScore.run());

        Label message = new Label(" ");
        Button save = solidBtn("Save profile", ACCENT, "#ffffff");
        save.setOnAction(e -> {
            try {
                double g = Double.parseDouble(cgpa.getText().trim());
                s.updateProfile(
                        nameField.getText(),
                        year.getValue() == null ? 0 : year.getValue(),
                        g,
                        branch.getValue(),
                        emailField.getText(),
                        phoneField.getText());
                Set<String> chosen = new LinkedHashSet<>();
                for (CheckBox cb : boxes) if (cb.isSelected()) chosen.add(cb.getText());
                s.setClubs(chosen);
                db.updateProfile(s);
                if (profileMenu != null) profileMenu.setText(s.getName());
                message.setStyle("-fx-text-fill: #15803d; -fx-font-weight: 700;");
                message.setText("Profile saved. Waiting lists now rank you with these details.");
                say("Profile updated for " + s.getName() + " (" + s.getId() + ")");
            } catch (NumberFormatException ex) {
                message.setStyle("-fx-text-fill: #dc2626; -fx-font-weight: 700;");
                message.setText("CGPA must be a number such as 8.7");
            } catch (InvalidProfileException ex) {
                message.setStyle("-fx-text-fill: #dc2626; -fx-font-weight: 700;");
                message.setText(ex.getMessage());
            } catch (SQLException ex) {
                message.setStyle("-fx-text-fill: #dc2626; -fx-font-weight: 700;");
                message.setText("Database error: " + ex.getMessage());
            } finally {
                updateScore.run();
            }
        });

        GridPane form = new GridPane();
        form.setHgap(18);
        form.setVgap(14);
        form.addRow(0, formLabel("Username"), regLabel);
        form.addRow(1, formLabel("Full name"), nameField);
        form.addRow(2, formLabel("Email"), emailField);
        form.addRow(3, formLabel("Phone"), phoneField);
        form.addRow(4, formLabel("Branch"), branch);
        form.addRow(5, formLabel("Year of study"), year);
        form.addRow(6, formLabel("CGPA (0 – 10)"), cgpa);
        form.addRow(7, formLabel("Clubs enrolled"), clubBox);
        GridPane.setValignment(clubBox, javafx.geometry.VPos.TOP);

        VBox card = new VBox(16, form, score, new HBox(16, save, message));
        ((HBox) card.getChildren().get(2)).setAlignment(Pos.CENTER_LEFT);
        card.setMaxWidth(780);
        card.setPadding(new Insets(28));
        card.setStyle("-fx-background-color: " + WHITE + "; -fx-background-radius: 16; -fx-border-color: " + LINE
                + "; -fx-border-radius: 16; -fx-effect: dropshadow(gaussian, rgba(15,23,42,0.06), 14, 0, 0, 3);");
        page.getChildren().add(card);
        scroll.setContent(page);
        contentHost.getChildren().setAll(scroll);
    }

    private Label formLabel(String text) {
        Label l = new Label(text);
        l.setMinWidth(120);
        l.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-weight: 700;");
        return l;
    }

    private StackPane makeSeatCell(int number, double size, String bg, String border, String textColor) {
        Label num = new Label(number > 0 ? String.valueOf(number) : "");
        num.setStyle("-fx-font-size: " + (size >= 36 ? "11" : "9") + "px; -fx-font-weight: 800; -fx-text-fill: " + textColor + ";");
        StackPane cell = new StackPane(num);
        cell.setMinSize(size, size);
        cell.setPrefSize(size, size);
        cell.setMaxSize(size, size);
        cell.setStyle("-fx-background-color: " + bg + "; -fx-background-radius: 6; -fx-border-color: " + border
                + "; -fx-border-radius: 6; -fx-border-width: 1;");
        return cell;
    }

    private void paintSeat(StackPane cell, String fill, boolean taken) {
        cell.setStyle("-fx-background-color: " + fill + "; -fx-background-radius: 6; -fx-border-color: " + fill
                + "; -fx-border-radius: 6; -fx-border-width: 1;");
        if (!cell.getChildren().isEmpty() && cell.getChildren().get(0) instanceof Label num) {
            num.setStyle(num.getStyle().replaceAll("-fx-text-fill:[^;]+;", "")
                    + " -fx-text-fill: " + (taken ? "#ffffff" : MUTED) + ";");
        }
    }

    private void showLiveTest() {
        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: " + BG + "; -fx-background-color: " + BG + ";");

        VBox page = new VBox(18);
        page.setPadding(new Insets(24, 36, 40, 36));
        page.getChildren().add(sectionTitle("TESTING MODE", "Live Concurrent Booking",
                "Watch a 10×10 seat map fill under concurrent threads. Teal/amber = valid seats · Red = only the overbooked extras."));

        Label totalReq = bigMetric("0");
        Label okBook = bigMetric("0");
        Label waitCnt = bigMetric("0");
        Label overbook = bigMetric("0");
        HBox metrics = new HBox(14,
                counterCard("Total Requests", totalReq),
                counterCard("Successful Bookings", okBook),
                counterCard("Waiting List", waitCnt),
                counterCard("Overbooked Seats", overbook));
        for (javafx.scene.Node n : metrics.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);

        // ---- 10×10 seat map (main visual) ----
        final int GRID = 10;
        final int MAP_CAP = GRID * GRID; // 100
        Label seatTitle = new Label("Seat map  ·  0 / 100 allocated");
        seatTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");

        GridPane seatGrid = new GridPane();
        seatGrid.setHgap(5);
        seatGrid.setVgap(5);
        StackPane[] seats = new StackPane[MAP_CAP];
        for (int i = 0; i < MAP_CAP; i++) {
            seats[i] = makeSeatCell(i + 1, 34, "#e2e8f0", LINE, MUTED);
            seatGrid.add(seats[i], i % GRID, i / GRID);
        }

        // Fill progress bar
        ProgressBar fillBar = new ProgressBar(0);
        fillBar.setPrefWidth(GRID * 39);
        fillBar.setPrefHeight(10);
        fillBar.setStyle("-fx-accent: " + TEAL + ";");
        Label fillPct = new Label("0%");
        fillPct.setStyle("-fx-font-weight: 800; -fx-text-fill: " + MUTED + "; -fx-font-size: 12px;");
        HBox fillRow = new HBox(10, fillBar, fillPct);
        fillRow.setAlignment(Pos.CENTER_LEFT);

        Label legend = new Label("Gray free  ·  Teal booked (safe)  ·  Amber booked (race)  ·  Red = overbooked only (row below)");
        legend.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 12px; -fx-font-weight: 600;");
        legend.setWrapText(true);

        Label overLabel = new Label("Overbooked seats (beyond capacity)");
        overLabel.setStyle("-fx-font-size: 13px; -fx-font-weight: 700; -fx-text-fill: #dc2626;");
        overLabel.setVisible(false);
        overLabel.setManaged(false);
        FlowPane overRow = new FlowPane(6, 6);
        overRow.setAlignment(Pos.CENTER_LEFT);

        Label overflow = new Label(" ");
        overflow.setStyle("-fx-text-fill: #dc2626; -fx-font-weight: 800; -fx-font-size: 13px;");

        // Request log
        Label logTitle = new Label("Request log");
        logTitle.setStyle("-fx-font-size: 15px; -fx-font-weight: 800;");
        ListView<String> log = new ListView<>();
        log.setPrefHeight(360);
        log.setMinHeight(280);
        log.setStyle("-fx-background-radius: 12; -fx-border-color: " + LINE + "; -fx-border-radius: 12; "
                + "-fx-font-family: 'Consolas', 'Monaco', monospace; -fx-font-size: 12px;");
        log.getItems().add("Choose a run mode. Seats light up as threads confirm.");

        TextArea summary = new TextArea();
        summary.setEditable(false);
        summary.setPrefRowCount(3);
        summary.setWrapText(true);
        summary.setStyle("-fx-font-family: monospace; -fx-font-size: 12px;");
        summary.setText("Real Java threads hitting the same allocator.\n"
                + "SAFE = synchronized → capacity filled once, rest waitlisted.\n"
                + "UNSAFE = race → extra confirms beyond capacity (red tiles only).\n");

        Button runSafe = solidBtn("Run SAFE · 200×100", TEAL, "#ffffff");
        Button runUnsafe = solidBtn("Run UNSAFE · 200×100", "#ef4444", "#ffffff");
        Button quickSafe = solidBtn("Quick SAFE · 20×10", "#0f766e", "#ffffff");
        Button quickUnsafe = solidBtn("Quick UNSAFE · 20×10", "#b91c1c", "#ffffff");
        Button reset = solidBtn("Reset", "#64748b", "#ffffff");

        final boolean[] busy = {false};

        java.util.function.Consumer<String> setSeatIdle = (ignored) -> {
            for (int i = 0; i < MAP_CAP; i++) {
                seats[i].setStyle("-fx-background-color: #e2e8f0; -fx-background-radius: 6; -fx-border-color: " + LINE
                        + "; -fx-border-radius: 6; -fx-border-width: 1;");
                if (!seats[i].getChildren().isEmpty() && seats[i].getChildren().get(0) instanceof Label num) {
                    num.setStyle("-fx-font-size: 9px; -fx-font-weight: 800; -fx-text-fill: " + MUTED + ";");
                }
            }
        };

        Runnable resetAll = () -> {
            setSeatIdle.accept("");
            overRow.getChildren().clear();
            overLabel.setVisible(false);
            overLabel.setManaged(false);
            totalReq.setText("0");
            okBook.setText("0");
            waitCnt.setText("0");
            overbook.setText("0");
            overflow.setText(" ");
            fillBar.setProgress(0);
            fillPct.setText("0%");
            for (StackPane sp : seats) { sp.setVisible(true); sp.setManaged(true); }
            seatTitle.setText("Seat map  ·  0 / 100 allocated");
            log.getItems().clear();
            log.getItems().add("Choose a run mode. Seats light up as threads confirm.");
        };
        reset.setOnAction(e -> resetAll.run());

        java.util.function.BiConsumer<Boolean, int[]> runSim = (useSafe, scale) -> {
            if (busy[0]) return;
            busy[0] = true;
            final int users = scale[0];
            final int capacity = scale[1];
            resetAll.run();
            seatTitle.setText("Seat map  ·  0 / " + capacity + " allocated");
            for (int i = 0; i < MAP_CAP; i++) {          // hide seats that do not exist in this test
                boolean exists = i < capacity;
                seats[i].setVisible(exists);
                seats[i].setManaged(exists);
            }
            summary.appendText("\n─── " + (useSafe ? "SAFE" : "UNSAFE") + "  " + users + " users × " + capacity + " seats ───\n");

            new Thread(() -> {
                try {
                    Event ev = new Event(99, "Live Demo Event", "Test",
                            java.time.LocalDateTime.of(2026, 12, 1, 10, 0),
                            java.time.LocalDateTime.of(2026, 12, 1, 12, 0), capacity);
                    crowdgrid.engine.Engine engine = new crowdgrid.engine.Engine(null);
                    java.util.concurrent.atomic.AtomicInteger confirmed = new java.util.concurrent.atomic.AtomicInteger();
                    java.util.concurrent.atomic.AtomicInteger waiting = new java.util.concurrent.atomic.AtomicInteger();
                    java.util.concurrent.atomic.AtomicInteger resolved = new java.util.concurrent.atomic.AtomicInteger();
                    java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
                    java.util.List<Thread> threads = new java.util.ArrayList<>();

                    for (int i = 1; i <= users; i++) {
                        final int idx = i;
                        Student st = new Student("T" + i, "User" + i, 1 + i % 4, 7 + (i % 30) / 10.0);
                        Thread t = new Thread(() -> {
                            try {
                                start.await();
                                Outcome o = useSafe ? engine.bookSafe(st, ev) : engine.bookUnsafe(st, ev);
                                int done = resolved.incrementAndGet();
                                if (o == Outcome.CONFIRMED) {
                                    int c = confirmed.incrementAndGet();
                                    int w = waiting.get();
                                    final int seatIdx = c - 1; // 0-based among confirms
                                    Platform.runLater(() -> {
                                        // Only paint seats within capacity on the 10×10 map
                                        if (seatIdx >= 0 && seatIdx < Math.min(capacity, MAP_CAP)) {
                                            String fill = useSafe ? TEAL : "#f59e0b";
                                            paintSeat(seats[seatIdx], fill, true);
                                        }
                                        totalReq.setText(String.valueOf(c + w));
                                        okBook.setText(String.valueOf(c));
                                        waitCnt.setText(String.valueOf(w));
                                        int overNow = Math.max(0, c - capacity);
                                        overbook.setText(String.valueOf(overNow));
                                        double prog = capacity == 0 ? 0 : Math.min(1.0, (double) Math.min(c, capacity) / capacity);
                                        fillBar.setProgress(prog);
                                        fillPct.setText(Math.round(prog * 100) + "%");
                                        fillBar.setStyle("-fx-accent: " + (useSafe ? TEAL : "#f59e0b") + ";");
                                        seatTitle.setText("Seat map  ·  " + Math.min(c, capacity) + " / " + capacity + " allocated");
                                        logTitle.setText("Request log  ·  " + done + " / " + users);
                                        if (users <= 40 || c <= 20 || c % 25 == 0)
                                            log.getItems().add(0, String.format("User%-3d → CONFIRMED  #%d", idx, c));
                                    });
                                } else {
                                    int w = waiting.incrementAndGet();
                                    int c = confirmed.get();
                                    Platform.runLater(() -> {
                                        totalReq.setText(String.valueOf(c + w));
                                        waitCnt.setText(String.valueOf(w));
                                        logTitle.setText("Request log  ·  " + done + " / " + users);
                                        if (users <= 40 || w <= 12 || w % 25 == 0)
                                            log.getItems().add(0, String.format("User%-3d → WAITLIST  ~%d", idx, w));
                                    });
                                }
                            } catch (Exception ignored) { }
                        });
                        threads.add(t);
                        t.start();
                    }
                    start.countDown();
                    for (Thread t : threads) t.join();

                    int finalC = confirmed.get();
                    int finalW = waiting.get();
                    int over = Math.max(0, finalC - capacity);
                    String report = String.format("%s | users=%d seats=%d | confirmed=%d waiting=%d | overbooked=%d",
                            useSafe ? "WITH synchronized" : "WITHOUT synchronized", users, capacity, finalC, finalW, over);

                    Platform.runLater(() -> {
                        totalReq.setText(String.valueOf(finalC + finalW));
                        okBook.setText(String.valueOf(finalC));
                        waitCnt.setText(String.valueOf(finalW));
                        overbook.setText(String.valueOf(over));
                        seatTitle.setText("Seat map  ·  " + Math.min(finalC, capacity) + " / " + capacity + " allocated");
                        logTitle.setText("Request log  ·  " + users + " / " + users);
                        double prog = capacity == 0 ? 0 : Math.min(1.0, (double) Math.min(finalC, capacity) / capacity);
                        fillBar.setProgress(prog);
                        fillPct.setText(Math.round(prog * 100) + "%");

                        // Capacity seats: teal or amber — never red
                        String fillOk = useSafe ? TEAL : "#f59e0b";
                        int show = Math.min(capacity, MAP_CAP);
                        for (int i = 0; i < MAP_CAP; i++) {
                            if (i < show && i < finalC) {
                                paintSeat(seats[i], fillOk, true);
                            } else if (i < show) {
                                seats[i].setStyle("-fx-background-color: #e2e8f0; -fx-background-radius: 6; -fx-border-color: " + LINE
                                        + "; -fx-border-radius: 6; -fx-border-width: 1;");
                            }
                        }

                        // Red only for overbooked extras
                        overRow.getChildren().clear();
                        if (over > 0) {
                            overLabel.setVisible(true);
                            overLabel.setManaged(true);
                            int showOver = Math.min(over, 20);
                            for (int i = 0; i < showOver; i++) {
                                overRow.getChildren().add(makeSeatCell(capacity + 1 + i, 28, "#ef4444", "#ef4444", "#ffffff"));
                            }
                            if (over > showOver) {
                                Label more = new Label("+" + (over - showOver) + " more");
                                more.setStyle("-fx-text-fill: #dc2626; -fx-font-weight: 800; -fx-padding: 6 4;");
                                overRow.getChildren().add(more);
                            }
                            overflow.setText("+" + over + " beyond capacity — only these red seats are overbooked");
                        } else {
                            overLabel.setVisible(false);
                            overLabel.setManaged(false);
                            overflow.setText(" ");
                        }

                        log.getItems().add(0, "DONE  confirmed=" + finalC + "  waiting=" + finalW + "  overbooked=" + over);
                        summary.appendText(report + "\n");
                        if (useSafe)
                            summary.appendText("Safe: zero overbooking. Map seats = valid confirms only.\n");
                        else
                            summary.appendText("Unsafe: race claimed " + over + " extra seat(s) — shown in red below the map.\n");
                        busy[0] = false;
                    });
                } catch (Exception ex) {
                    Platform.runLater(() -> {
                        summary.appendText("Error: " + ex.getMessage() + "\n");
                        busy[0] = false;
                    });
                }
            }, "live-sim").start();
        };

        runSafe.setOnAction(e -> runSim.accept(true, new int[]{200, 100}));
        runUnsafe.setOnAction(e -> runSim.accept(false, new int[]{200, 100}));
        quickSafe.setOnAction(e -> runSim.accept(true, new int[]{20, 10}));
        quickUnsafe.setOnAction(e -> runSim.accept(false, new int[]{20, 10}));

        HBox actions = new HBox(10, runSafe, runUnsafe, quickSafe, quickUnsafe, reset);
        actions.setAlignment(Pos.CENTER_LEFT);

        // Left: map + progress · Right: log  (side-by-side reads better)
        VBox mapCol = new VBox(10, seatTitle, seatGrid, fillRow, legend, overLabel, overRow, overflow);
        mapCol.setMinWidth(400);
        VBox logCol = new VBox(8, logTitle, log, summary);
        HBox.setHgrow(logCol, Priority.ALWAYS);
        logCol.setMinWidth(320);
        HBox body = new HBox(24, mapCol, logCol);

        VBox visualCard = new VBox(16, body);
        visualCard.setPadding(new Insets(20));
        visualCard.setStyle("-fx-background-color: " + WHITE + "; -fx-background-radius: 16; -fx-border-color: " + LINE
                + "; -fx-border-radius: 16; -fx-effect: dropshadow(gaussian, rgba(15,23,42,0.06), 14, 0, 0, 3);");

        page.getChildren().addAll(metrics, actions, visualCard);
        scroll.setContent(page);
        contentHost.getChildren().setAll(scroll);
    }

    private Label bigMetric(String v) {
        Label l = new Label(v);
        l.setStyle("-fx-font-size: 28px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        return l;
    }

    private VBox counterCard(String title, Label value) {
        Label t = new Label(title);
        t.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 12px; -fx-font-weight: 600;");
        VBox box = new VBox(4, t, value);
        box.setPadding(new Insets(16));
        box.setStyle("-fx-background-color: " + WHITE + "; -fx-background-radius: 14; -fx-border-color: " + LINE
                + "; -fx-border-radius: 14;");
        return box;
    }

    // ===================== ACTIONS =====================

    /** @return true if booking confirmed or waitlisted */
    private boolean doBook(Event e) {
        return doBook(e, true);
    }

    /**
     * @param interactive true for a normal click: confirmation pop-ups and the clash dialog are shown.
     *                    false inside the suggestions dialog: nothing pops up, the dialog shows the result itself.
     */
    private boolean doBook(Event e, boolean interactive) {
        Student s = currentUser;
        if (s == null) { say("Select a student first"); return false; }
        try {
            Outcome o = data.engine.bookSafe(s, e);
            db.saveBooking(s.getId(), e.getId(), o == Outcome.CONFIRMED ? "CONFIRMED" : "WAITING");
            say(s.getName() + " -> " + o + " : " + e.getName());
            if (interactive) {
                if (o == Outcome.WAITLISTED) {
                    alert(Alert.AlertType.INFORMATION, "Added to waiting list",
                            e.getName() + " is full.\n\nYou are on the priority waiting list.\n"
                            + "Policy: " + e.getPriorityPolicy().summary()
                            + "\n\nOpen Waiting List to see your rank.");
                } else {
                    alert(Alert.AlertType.INFORMATION, "Booking confirmed",
                            s.getName() + " is registered for:\n" + e.getName()
                            + "\n" + e.getStart().format(DAY) + "  "
                            + range(e));
                }
            }
            refreshCurrent();
            return true;
        } catch (crowdgrid.exception.SessionClashException ex) {
            say("CLASH: " + ex.getMessage());
            if (interactive) showClashWithSuggestions(ex.getMessage(), e);
            refreshCurrent();
            return false;
        } catch (BookingException ex) {
            say("REJECTED: " + ex.getMessage());
            if (interactive) {
                if (data.engine.suggest(s, e, data.events).isEmpty()) {
                    alert(Alert.AlertType.WARNING, "Booking rejected", ex.getMessage());
                } else {
                    showClashWithSuggestions(ex.getMessage(), e);
                }
            }
            refreshCurrent();
            return false;
        } catch (SQLException ex) {
            say("DB error: " + ex.getMessage());
            refreshCurrent();
            return false;
        }
    }

    /** True if the student holds a seat or a place on the waiting list of x. */
    private boolean isMine(Student s, Event x) {
        return s.getSchedule().contains(x) || x.getWaitlist().anyMatch(w -> w.getStudent() == s);
    }

    /**
     * Event card for the suggestions dialog. Book Now / Join Waiting List book silently (no pop-ups),
     * then afterBook redraws the dialog's cards. The dialog itself is never closed by a booking.
     */
    private Event cascadeWanted;       // the event that was blocked; suggestions are explained relative to it

    /** The suggestion card with a one-line reason above it ("Same category, similar topic"). */
    private VBox cascadeEventCard(Event e, Runnable afterBook) {
        VBox card = cascadeEventCardCore(e, afterBook);
        if (cascadeWanted == null) return card;
        Label why = new Label("Why: " + crowdgrid.engine.Engine.why(cascadeWanted, e));
        why.setStyle("-fx-text-fill: #4f46e5; -fx-font-weight: 700; -fx-font-size: 12px;");
        return new VBox(6, why, card);
    }

    private VBox cascadeEventCardCore(Event e, Runnable afterBook) {
        VBox card = eventCard(e, null);
        // structure: [head, body]; the action button is the last node in the body
        if (card.getChildren().size() < 2) return card;
        Node bodyNode = card.getChildren().get(1);
        if (!(bodyNode instanceof VBox body) || body.getChildren().isEmpty()) return card;
        Node last = body.getChildren().get(body.getChildren().size() - 1);
        if (!(last instanceof Button btn)) return card;
        if (btn.isDisabled()) return card;                       // already confirmed: nothing to press
        String txt = btn.getText() == null ? "" : btn.getText();
        if (!(txt.contains("Book") || txt.contains("Waiting List"))) return card;

        btn.setOnAction(ev -> {
            doBook(e, false);
            afterBook.run();
        });
        return card;
    }

    /**
     * Clash / reject dialog with suggested alternatives. Booking from it keeps the dialog open:
     * the event you booked turns to "Confirmed", options that now overlap are replaced by new ones,
     * and you close the window yourself.
     */
    private void showClashWithSuggestions(String reason, Event wanted) {
        final Student s = currentUser;
        cascadeWanted = wanted;
        Dialog<Void> d = new Dialog<>();
        d.setTitle("Booking blocked");
        d.getDialogPane().getButtonTypes().add(ButtonType.CLOSE);

        VBox box = new VBox(14);
        box.setPadding(new Insets(16));
        box.setPrefWidth(720);

        Label head = new Label("This booking was blocked");
        head.setStyle("-fx-font-size: 18px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        Label why = new Label(reason + "\nOverlapping sessions are not allowed — pick an alternative below.");
        why.setWrapText(true);
        why.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 13px;");

        // green banner: what you booked from this window
        Label bookedBanner = new Label();
        bookedBanner.setWrapText(true);
        bookedBanner.setStyle("-fx-background-color: #dcfce7; -fx-text-fill: #166534; -fx-font-weight: 800; "
                + "-fx-font-size: 13px; -fx-background-radius: 10; -fx-padding: 9 13;");
        bookedBanner.setVisible(false);
        bookedBanner.setManaged(false);
        Label note = new Label();
        note.setWrapText(true);
        note.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 12px; -fx-font-weight: 600;");
        note.setVisible(false);
        note.setManaged(false);

        Label sug = new Label("Cascade suggestions — free seats, no clash with your timetable");
        sug.setStyle("-fx-font-size: 14px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");

        ScrollPane sp = new ScrollPane();
        sp.setFitToWidth(true);
        sp.setPrefHeight(400);
        sp.setStyle("-fx-background: transparent; -fx-background-color: transparent;");

        final List<Event> shown = new ArrayList<>(data.engine.suggest(s, wanted, data.events, 6));
        final java.util.Set<Event> mineAtStart = new java.util.HashSet<>();
        for (Event x : data.events) if (isMine(s, x)) mineAtStart.add(x);

        final Runnable[] rebuild = new Runnable[1];
        rebuild[0] = () -> {
            double offset = scrollOffset(sp);                    // keep the dialog's own scroll position

            // keep what was booked from here and anything still bookable; drop the rest
            List<Event> next = new ArrayList<>();
            int dropped = 0;
            for (Event x : shown) {
                if (isMine(s, x) || (x.hasFreeSeat() && data.engine.findClash(s, x) == null)) next.add(x);
                else dropped++;
            }
            for (Event x : data.engine.suggest(s, wanted, data.events, 12)) {   // top up with fresh options
                if (next.size() >= 6) break;
                if (!next.contains(x)) next.add(x);
            }
            shown.clear();
            shown.addAll(next);

            List<String> done = new ArrayList<>();
            for (Event x : shown) {
                if (isMine(s, x) && !mineAtStart.contains(x)) {
                    done.add((s.getSchedule().contains(x) ? "Confirmed: " : "Waitlisted: ") + x.getName());
                }
            }
            bookedBanner.setText("✔  " + String.join("     ·     ", done));
            bookedBanner.setVisible(!done.isEmpty());
            bookedBanner.setManaged(!done.isEmpty());
            note.setText(dropped + (dropped == 1 ? " option was" : " options were")
                    + " replaced because they now overlap with what you booked or are full. You can keep booking, or close this window.");
            note.setVisible(dropped > 0);
            note.setManaged(dropped > 0);

            FlowPane grid = new FlowPane(16, 16);
            grid.setPrefWrapLength(680);
            for (Event x : shown) grid.getChildren().add(cascadeEventCard(x, rebuild[0]));
            if (shown.isEmpty()) {
                Label none = new Label("No alternative free events found right now.");
                none.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-weight: 700;");
                grid.getChildren().add(none);
            }
            sp.setContent(grid);
            if (offset > 0) restoreScroll(sp, offset);
        };
        rebuild[0].run();

        box.getChildren().addAll(head, why, bookedBanner, note, sug, sp);
        d.getDialogPane().setContent(box);
        d.getDialogPane().setPrefWidth(760);
        d.showAndWait();
    }

    /** Shows an actionable warning when an organiser edit makes two existing registrations overlap. */
    private void showRegisteredEventClashPrompt() {
        if (clashPromptOpen || currentUser == null || organiserMode) return;
        List<Event[]> clashes = data.engine.findRegisteredOrganiserClashes(currentUser, data.events);
        Event[] pair = clashes.stream().filter(p -> !dismissedClashPrompts.contains(clashSignature(p[0], p[1])))
                .findFirst().orElse(null);
        if (pair == null) return;

        Event first = pair[0], second = pair[1];
        String signature = clashSignature(first, second);
        String firstStatus = currentUser.getSchedule().contains(first) ? "CONFIRMED" : "WAITING";
        String secondStatus = currentUser.getSchedule().contains(second) ? "CONFIRMED" : "WAITING";
        ButtonType cancelFirst = new ButtonType("Cancel " + first.getName(), ButtonBar.ButtonData.LEFT);
        ButtonType cancelSecond = new ButtonType("Cancel " + second.getName(), ButtonBar.ButtonData.LEFT);
        ButtonType later = new ButtonType("Decide later", ButtonBar.ButtonData.CANCEL_CLOSE);

        Alert warning = new Alert(Alert.AlertType.WARNING);
        warning.setTitle("Your registered events now clash");
        warning.setHeaderText("An organiser changed an event schedule");
        warning.setContentText("These registrations now overlap:\n\n"
                + first.getName() + "  ·  " + first.getStart().format(DAY) + "  " + range(first)
                + "\n\n" + second.getName() + "  ·  " + second.getStart().format(DAY) + "  " + range(second)
                + "\n\nPlease cancel one registration to resolve the clash.");
        warning.getButtonTypes().setAll(cancelFirst, cancelSecond, later);
        clashPromptOpen = true;
        boolean cancelled = false;
        try {
            ButtonType choice = warning.showAndWait().orElse(later);
            if (choice == cancelFirst) {
                doCancel(first, firstStatus);
                cancelled = true;
            } else if (choice == cancelSecond) {
                doCancel(second, secondStatus);
                cancelled = true;
            } else {
                dismissedClashPrompts.add(signature);
            }
        } finally {
            clashPromptOpen = false;
        }
        if (cancelled) Platform.runLater(this::showRegisteredEventClashPrompt);
    }

    private String clashSignature(Event a, Event b) {
        Event first = a.getId() <= b.getId() ? a : b;
        Event second = first == a ? b : a;
        return currentUser.getId() + ":" + first.getId() + ":" + first.getStart() + ":" + first.getEnd()
                + ":" + second.getId() + ":" + second.getStart() + ":" + second.getEnd();
    }

    private void doCancel(Event e, String status) {
        Student s = currentUser;
        if (s == null) return;
        try {
            if ("CONFIRMED".equals(status)) {
                Student promoted = data.engine.cancel(s, e);
                db.deleteBooking(s.getId(), e.getId());
                if (promoted != null) {
                    db.saveBooking(promoted.getId(), e.getId(), "CONFIRMED");
                    say("Cancelled. Promoted: " + promoted.getName());
                } else say("Cancelled.");
            } else {
                data.engine.leaveWaitlist(s, e);
                db.deleteBooking(s.getId(), e.getId());
                say("Left waiting list for " + e.getName());
            }
        } catch (SQLException ex) {
            say("DB error: " + ex.getMessage());
        }
        refreshCurrent();
    }


    // ===================== ORGANISER =====================

    private void showOrganiserHome() {
        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: " + BG + "; -fx-background-color: " + BG + ";");
        VBox page = new VBox(22);
        page.setPadding(new Insets(24, 36, 40, 36));

        page.getChildren().add(sectionTitle("ORGANISER", "Welcome, Abir Sen",
                "Create events and set priority order. Students see new events on their dashboard and can book them immediately."));

        HBox metrics = new HBox(14);
        int open = data.events.stream().mapToInt(Event::seatsLeft).sum();
        long full = data.events.stream().filter(e -> !e.hasFreeSeat()).count();
        metrics.getChildren().addAll(
                metricCard("📅", String.valueOf(data.events.size()), "Events", "Live in the student catalogue"),
                metricCard("💺", String.valueOf(open), "Open seats", "Across all events"),
                metricCard("🔥", String.valueOf(full), "Sold out", "At capacity")
        );
        for (Node n : metrics.getChildren()) HBox.setHgrow(n, Priority.ALWAYS);
        page.getChildren().add(metrics);

        HBox actions = new HBox(12);
        Button create = solidBtn("Create event", ACCENT, WHITE);
        create.setOnAction(e -> showCreateEventDialog());
        Button manage = solidBtn("Manage events & priority", NAVY, WHITE);
        manage.setOnAction(e -> navigate("organiser-events"));
        actions.getChildren().addAll(create, manage);
        page.getChildren().add(actions);

        Label eventsHeading = new Label("Your events");
        eventsHeading.setStyle("-fx-font-size: 19px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        page.getChildren().add(eventsHeading);
        FlowPane cards = new FlowPane(14, 14);
        cards.setPrefWrapLength(900);
        List<Event> owned = data.events.stream().filter(x -> "ABIR_SEN".equals(x.getCreatedBy()))
                .sorted((a, b) -> a.getStart().compareTo(b.getStart())).collect(Collectors.toList());
        for (Event event : owned) cards.getChildren().add(organiserEventCard(event));
        if (owned.isEmpty()) {
            Label empty = new Label("No events created yet. Select Create event to add one.");
            empty.setStyle("-fx-text-fill: " + MUTED + ";");
            cards.getChildren().add(empty);
        }
        page.getChildren().add(cards);

        Label note = new Label("Students cannot edit criteria or create events — that is reserved for the organiser role.");
        note.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 13px;");
        note.setWrapText(true);
        page.getChildren().add(note);

        scroll.setContent(page);
        contentHost.getChildren().setAll(scroll);
    }

    private void showOrganiserEvents() {
        ScrollPane scroll = new ScrollPane();
        scroll.setFitToWidth(true);
        scroll.setStyle("-fx-background: " + BG + "; -fx-background-color: " + BG + ";");
        VBox page = new VBox(18);
        page.setPadding(new Insets(24, 36, 40, 36));
        page.getChildren().add(sectionTitle("MANAGE", "Events & priority order",
                "Edit priority order for any event. New events you create appear on every student dashboard."));

        HBox bar = new HBox(12);
        Button create = solidBtn("Create event", ACCENT, WHITE);
        create.setOnAction(e -> showCreateEventDialog());
        bar.getChildren().add(create);
        page.getChildren().add(bar);

        VBox list = new VBox(12);
        List<Event> myEvents = data.events.stream()
                .filter(e -> "ABIR_SEN".equals(e.getCreatedBy()))
                .sorted((a, b) -> a.getStart().compareTo(b.getStart()))
                .collect(Collectors.toList());
        for (Event e : myEvents) {
            list.getChildren().add(organiserEventRow(e));
        }
        if (myEvents.isEmpty()) {
            Label empty = new Label("You have not created any events yet. Use Create event to add your first one.");
            empty.setStyle("-fx-text-fill: " + MUTED + ";");
            list.getChildren().add(empty);
        }
        page.getChildren().add(list);
        scroll.setContent(page);
        contentHost.getChildren().setAll(scroll);
    }

    private HBox organiserEventRow(Event e) {
        HBox row = new HBox(14);
        row.setAlignment(Pos.CENTER_LEFT);
        row.setPadding(new Insets(14, 16, 14, 16));
        row.setStyle("-fx-background-color: " + WHITE + "; -fx-background-radius: 12; -fx-border-color: " + LINE
                + "; -fx-border-radius: 12;");

        VBox info = new VBox(4);
        Label name = new Label(e.getName());
        name.setStyle("-fx-font-size: 15px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        Label meta = new Label(e.getCategory() + " · " + range(e)
                + " · " + e.seatsLeft() + "/" + e.getCapacity() + " seats"
                + (e.getOrganizingClub().isBlank() ? "" : " · " + e.getOrganizingClub()));
        meta.setStyle("-fx-font-size: 12px; -fx-text-fill: " + MUTED + ";");
        Label policy = new Label("Priority: " + e.getPriorityPolicy().summary());
        policy.setStyle("-fx-font-size: 12px; -fx-text-fill: " + ACCENT + "; -fx-font-weight: 600;");
        info.getChildren().addAll(name, meta, policy);
        HBox.setHgrow(info, Priority.ALWAYS);

        Button details = solidBtn("Edit details", ACCENT, WHITE);
        details.setOnAction(ev -> editEventDetails(e));
        Button edit = solidBtn("Priority", NAVY, WHITE);
        edit.setOnAction(ev -> editPolicy(e));
        Button cancel = solidBtn("Cancel event", "#b91c1c", WHITE);
        cancel.setOnAction(ev -> cancelOrganiserEvent(e));
        row.getChildren().addAll(info, details, edit, cancel);
        return row;
    }

    private VBox organiserEventCard(Event e) {
        VBox card = new VBox(9);
        card.setPadding(new Insets(16));
        card.setPrefWidth(390);
        card.setStyle("-fx-background-color: " + WHITE + "; -fx-background-radius: 14; -fx-border-color: " + LINE + "; -fx-border-radius: 14;");
        Label title = new Label(e.getName());
        title.setWrapText(true);
        title.setStyle("-fx-font-size: 16px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        Label when = new Label(e.getStart().format(DAY) + " · " + range(e));
        Label club = new Label("👥 " + (e.getOrganizingClub().isBlank() ? "Club not set" : e.getOrganizingClub()));
        Label venue = new Label("📍 " + (e.getVenue().isBlank() ? "Venue not set" : e.getVenue()));
        Label seats = new Label(e.seatsLeft() + " / " + e.getCapacity() + " seats available");
        for (Label label : List.of(when, club, venue, seats)) label.setStyle("-fx-font-size: 12px; -fx-text-fill: " + MUTED + ";");
        Button details = solidBtn("Edit details", ACCENT, WHITE);
        details.setOnAction(ev -> editEventDetails(e));
        Button cancel = solidBtn("Cancel event", "#b91c1c", WHITE);
        cancel.setOnAction(ev -> cancelOrganiserEvent(e));
        card.getChildren().addAll(title, when, club, venue, seats, new HBox(8, details, cancel));
        return card;
    }

    private void editEventDetails(Event event) {
        Dialog<Boolean> dialog = new Dialog<>();
        dialog.setTitle("Edit event details");
        dialog.setHeaderText("Update event information and schedule. Changes appear on student dashboards.");
        GridPane form = new GridPane();
        form.setHgap(12); form.setVgap(10); form.setPadding(new Insets(12));

        TextField name = new TextField(event.getName());
        ComboBox<String> category = new ComboBox<>(FXCollections.observableArrayList(
                "Workshop", "Coding", "Security", "Hackathon", "Community", "Cultural", "Seminar", "Design"));
        if (!category.getItems().contains(event.getCategory())) category.getItems().add(event.getCategory());
        category.setValue(event.getCategory());
        DatePicker startDate = new DatePicker(event.getStart().toLocalDate());
        DatePicker endDate = new DatePicker(event.getEnd().toLocalDate());
        startDate.setPromptText("Start date");
        endDate.setPromptText("End date");
        setDatePickerFormat(startDate);
        setDatePickerFormat(endDate);
        startDate.setDayCellFactory(picker -> new DateCell() {
            @Override public void updateItem(LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                setDisable(empty || item.isBefore(LocalDate.now()));
            }
        });
        endDate.setDayCellFactory(picker -> new DateCell() {
            @Override public void updateItem(LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                LocalDate min = startDate.getValue() == null ? LocalDate.now() : startDate.getValue();
                setDisable(empty || item.isBefore(min));
            }
        });
        startDate.valueProperty().addListener((obs, oldDate, newDate) -> {
            if (newDate != null && (endDate.getValue() == null || endDate.getValue().isBefore(newDate)))
                endDate.setValue(newDate);
        });
        TimePickerField start = new TimePickerField(event.getStart().toLocalTime());
        TimePickerField end = new TimePickerField(event.getEnd().toLocalTime());
        TextField club = new TextField(event.getOrganizingClub());
        club.setPromptText("e.g. Coding Club");
        TextField venue = new TextField(event.getVenue());
        venue.setPromptText("Venue");
        TextArea description = new TextArea(event.getDescription());
        description.setPrefRowCount(3);

        form.add(new Label("Name"), 0, 0); form.add(name, 1, 0);
        form.add(new Label("Category"), 0, 1); form.add(category, 1, 1);
        form.add(new Label("Start date"), 0, 2); form.add(startDate, 1, 2);
        form.add(new Label("Start time"), 0, 3); form.add(start, 1, 3);
        form.add(new Label("End date"), 0, 4); form.add(endDate, 1, 4);
        form.add(new Label("End time"), 0, 5); form.add(end, 1, 5);
        form.add(new Label("Club"), 0, 6); form.add(club, 1, 6);
        form.add(new Label("Venue"), 0, 7); form.add(venue, 1, 7);
        form.add(new Label("Description"), 0, 8); form.add(description, 1, 8);
        dialog.getDialogPane().setContent(form);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.setResultConverter(bt -> {
            if (bt != ButtonType.OK) return false;
            try {
                if (name.getText() == null || name.getText().isBlank())
                    throw new IllegalArgumentException("Enter an event name.");
                if (category.getValue() == null || category.getValue().isBlank())
                    throw new IllegalArgumentException("Choose an event category.");
                if (startDate.getValue() == null || startDate.getValue().isBefore(LocalDate.now()))
                    throw new IllegalArgumentException("Choose a start date that is today or later.");
                if (endDate.getValue() == null || endDate.getValue().isBefore(startDate.getValue()))
                    throw new IllegalArgumentException("The end date cannot be before the start date.");
                LocalDateTime newStart = LocalDateTime.of(startDate.getValue(), start.getTime());
                LocalDateTime newEnd = LocalDateTime.of(endDate.getValue(), end.getTime());
                if (newStart.toLocalDate().equals(LocalDate.now()) && !newStart.isAfter(LocalDateTime.now()))
                    throw new IllegalArgumentException("The start time must be in the future.");
                if (!newEnd.isAfter(newStart))
                    throw new IllegalArgumentException("The event end date and time must be after its start date and time.");
                event.setName(name.getText());
                event.setCategory(category.getValue());
                event.setTimes(newStart, newEnd);
                event.setOrganizingClub(club.getText());
                event.setVenue(venue.getText());
                event.setDescription(description.getText());
                return true;
            } catch (Exception ex) {
                alert(Alert.AlertType.WARNING, "Invalid event details",
                        ex.getMessage() == null ? "Please check the event details." : ex.getMessage());
                return false;
            }
        });
        dialog.showAndWait().filter(Boolean::booleanValue).ifPresent(ok -> {
            try {
                db.updateEventDetails(event);
                data.events.sort((a, b) -> a.getStart().compareTo(b.getStart()));
                say("Updated event details: " + event.getName());
                refreshCurrent();
            } catch (SQLException ex) {
                alert(Alert.AlertType.ERROR, "Could not update event", ex.getMessage());
                // Reload from SQLite so the in-memory view cannot disagree with the saved record.
                try {
                    Event saved = db.events().stream().filter(e -> e.getId() == event.getId()).findFirst().orElse(null);
                    if (saved != null) {
                        event.setName(saved.getName()); event.setCategory(saved.getCategory());
                        event.setTimes(saved.getStart(), saved.getEnd());
                        event.setOrganizingClub(saved.getOrganizingClub()); event.setVenue(saved.getVenue());
                        event.setDescription(saved.getDescription());
                    }
                } catch (Exception reloadError) { AppLog.write("Could not reload event after failed update: " + reloadError); }
                refreshCurrent();
            }
        });
    }

    private void cancelOrganiserEvent(Event event) {
        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Cancel '" + event.getName() + "'? It will be removed from student dashboards and all bookings and waitlist entries for it will be deleted.",
                ButtonType.CANCEL, ButtonType.OK);
        confirm.setTitle("Cancel event");
        confirm.setHeaderText("This action cannot be undone.");
        confirm.showAndWait().filter(bt -> bt == ButtonType.OK).ifPresent(bt -> {
            try {
                db.deleteEvent(event.getId());
                for (Student student : data.students) student.getSchedule().removeIf(x -> x.getId() == event.getId());
                event.getWaitlist().removeIf(x -> true);
                data.events.removeIf(x -> x.getId() == event.getId());
                say("Cancelled event: " + event.getName());
                refreshCurrent();
            } catch (SQLException ex) {
                alert(Alert.AlertType.ERROR, "Could not cancel event", ex.getMessage());
            }
        });
    }

    private void showCreateEventDialog() {
        Dialog<Event> dialog = new Dialog<>();
        dialog.setTitle("Create event");
        dialog.setHeaderText("New events appear on the student dashboard and can be booked immediately.");

        GridPane form = new GridPane();
        form.setHgap(12);
        form.setVgap(10);
        form.setPadding(new Insets(12));

        TextField nameF = new TextField();
        nameF.setPromptText("e.g. AI Workshop");
        ComboBox<String> catF = new ComboBox<>(FXCollections.observableArrayList(
                "Workshop", "Coding", "Security", "Hackathon", "Community", "Cultural", "Seminar", "Design"));
        catF.getSelectionModel().select("Workshop");
        TextField clubF = new TextField();
        clubF.setPromptText("e.g. Coding Club");
        TextField seatsF = new TextField("30");
        seatsF.setPromptText("Seats");
        DatePicker startDateF = new DatePicker(LocalDate.now().plusDays(1));
        DatePicker endDateF = new DatePicker(LocalDate.now().plusDays(1));
        startDateF.setPromptText("Start date");
        endDateF.setPromptText("End date");
        setDatePickerFormat(startDateF);
        setDatePickerFormat(endDateF);
        startDateF.setDayCellFactory(picker -> new DateCell() {
            @Override public void updateItem(LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                setDisable(empty || item.isBefore(LocalDate.now()));
            }
        });
        endDateF.setDayCellFactory(picker -> new DateCell() {
            @Override public void updateItem(LocalDate item, boolean empty) {
                super.updateItem(item, empty);
                LocalDate min = startDateF.getValue() == null ? LocalDate.now() : startDateF.getValue();
                setDisable(empty || item.isBefore(min));
            }
        });
        startDateF.valueProperty().addListener((obs, oldDate, newDate) -> {
            if (newDate != null && (endDateF.getValue() == null || endDateF.getValue().isBefore(newDate)))
                endDateF.setValue(newDate);
        });
        TimePickerField startF = new TimePickerField(LocalTime.of(10, 0));
        TimePickerField endF = new TimePickerField(LocalTime.of(11, 0));
        TextField venueF = new TextField();
        venueF.setPromptText("Venue (optional)");
        TextArea descF = new TextArea();
        descF.setPromptText("Short description (optional)");
        descF.setPrefRowCount(2);

        form.add(new Label("Name"), 0, 0); form.add(nameF, 1, 0);
        form.add(new Label("Category"), 0, 1); form.add(catF, 1, 1);
        form.add(new Label("Club"), 0, 2); form.add(clubF, 1, 2);
        form.add(new Label("Seats"), 0, 3); form.add(seatsF, 1, 3);
        form.add(new Label("Start date"), 0, 4); form.add(startDateF, 1, 4);
        form.add(new Label("Start time"), 0, 5); form.add(startF, 1, 5);
        form.add(new Label("End date"), 0, 6); form.add(endDateF, 1, 6);
        form.add(new Label("End time"), 0, 7); form.add(endF, 1, 7);
        form.add(new Label("Venue"), 0, 8); form.add(venueF, 1, 8);
        form.add(new Label("Description"), 0, 9); form.add(descF, 1, 9);
        nameF.setPrefWidth(280);

        dialog.getDialogPane().setContent(form);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.setResultConverter(bt -> {
            if (bt != ButtonType.OK) return null;
            String name = nameF.getText() == null ? "" : nameF.getText().trim();
            if (name.isEmpty()) {
                alert(Alert.AlertType.WARNING, "Missing name", "Please enter an event name.");
                return null;
            }
            int seats;
            try {
                seats = Integer.parseInt(seatsF.getText().trim());
                if (seats < 1) throw new NumberFormatException();
            } catch (NumberFormatException ex) {
                alert(Alert.AlertType.WARNING, "Invalid seats", "Seats must be a positive whole number.");
                return null;
            }
            if (startDateF.getValue() == null || startDateF.getValue().isBefore(LocalDate.now())) {
                alert(Alert.AlertType.WARNING, "Invalid start date", "Choose a start date that is today or later.");
                return null;
            }
            if (endDateF.getValue() == null || endDateF.getValue().isBefore(startDateF.getValue())) {
                alert(Alert.AlertType.WARNING, "Invalid end date", "The end date cannot be before the start date.");
                return null;
            }
            LocalDateTime start = LocalDateTime.of(startDateF.getValue(), startF.getTime());
            LocalDateTime end = LocalDateTime.of(endDateF.getValue(), endF.getTime());
            if (start.toLocalDate().equals(LocalDate.now()) && !start.isAfter(LocalDateTime.now())) {
                alert(Alert.AlertType.WARNING, "Invalid time", "For events starting today, choose a start time later than the current time.");
                return null;
            }
            if (!end.isAfter(start)) {
                alert(Alert.AlertType.WARNING, "Invalid end time", "The event end date and time must be after its start date and time.");
                return null;
            }
            int id = nextEventId();
            Event ev = new Event(id, name, catF.getValue() == null ? "Workshop" : catF.getValue(), start, end, seats);
            ev.setCreatedBy("ABIR_SEN");
            ev.setOrganizingClub(clubF.getText());
            ev.setVenue(venueF.getText());
            ev.setDescription(descF.getText());
            ev.setPriorityPolicy(PriorityPolicy.defaultPolicy());
            return ev;
        });

        dialog.showAndWait().ifPresent(ev -> {
            try {
                db.addEvent(ev);
                data.events.add(ev);
                // keep list roughly ordered by start
                data.events.sort((a, b) -> a.getStart().compareTo(b.getStart()));
                say("Created event: " + ev.getName() + " — visible on student dashboard");
                refreshCurrent();
            } catch (SQLException ex) {
                alert(Alert.AlertType.ERROR, "Could not save event", ex.getMessage());
            }
        });
    }

    /** 12-hour AM/PM clock control; values are converted to LocalTime for storage. */
    private static final class TimePickerField extends HBox {
        private final Spinner<Integer> hour;
        private final Spinner<Integer> minute;
        private final ComboBox<String> meridiem;

        TimePickerField(LocalTime initial) {
            super(5);
            setAlignment(Pos.CENTER_LEFT);
            Label clock = new Label("◷");
            clock.setStyle("-fx-font-size: 17px; -fx-text-fill: #475569;");
            int h = initial.getHour();
            hour = new Spinner<>(new SpinnerValueFactory.IntegerSpinnerValueFactory(1, 12, h % 12 == 0 ? 12 : h % 12));
            minute = new Spinner<>(new SpinnerValueFactory.IntegerSpinnerValueFactory(0, 59, initial.getMinute()));
            hour.setEditable(false); minute.setEditable(false);
            hour.setPrefWidth(68); minute.setPrefWidth(68);
            Label colon = new Label(":");
            colon.setStyle("-fx-font-size: 16px; -fx-font-weight: bold;");
            meridiem = new ComboBox<>(FXCollections.observableArrayList("AM", "PM"));
            meridiem.setValue(h < 12 ? "AM" : "PM");
            meridiem.setPrefWidth(76);
            getChildren().addAll(clock, hour, colon, minute, meridiem);
        }

        LocalTime getTime() {
            int h = hour.getValue() % 12;
            if ("PM".equals(meridiem.getValue())) h += 12;
            return LocalTime.of(h, minute.getValue());
        }
    }

    private int nextEventId() {
        int max = 0;
        for (Event e : data.events) if (e.getId() > max) max = e.getId();
        return max + 1;
    }

    private void editPolicy(Event e) {
        Dialog<PriorityPolicy> dialog = new Dialog<>();
        dialog.setTitle("Priority policy - " + e.getName());
        dialog.setHeaderText("Order matters. First criterion that differs decides rank.");

        VBox body = new VBox(10);
        body.setPadding(new Insets(12));
        TextField clubField = new TextField(e.getOrganizingClub());
        ListView<PriorityCriterion> available = new ListView<>(FXCollections.observableArrayList(BuiltInCriteria.all()));
        available.setPrefHeight(130);
        available.setCellFactory(lv -> new ListCell<>() {
            @Override protected void updateItem(PriorityCriterion c, boolean empty) {
                super.updateItem(c, empty);
                setText(empty || c == null ? null : c.displayName() + " - " + c.description());
            }
        });
        ListView<PriorityCriterion> chosen = new ListView<>();
        chosen.getItems().addAll(e.getPriorityPolicy().criteria());
        chosen.setPrefHeight(130);
        chosen.setCellFactory(available.getCellFactory());

        Button add = new Button("Add");
        Button remove = new Button("← Remove");
        Button up = new Button("Up");
        Button down = new Button("Down");
        add.setOnAction(ev -> {
            PriorityCriterion c = available.getSelectionModel().getSelectedItem();
            if (c != null && !chosen.getItems().contains(c)) chosen.getItems().add(c);
        });
        remove.setOnAction(ev -> {
            PriorityCriterion c = chosen.getSelectionModel().getSelectedItem();
            if (c != null) chosen.getItems().remove(c);
        });
        up.setOnAction(ev -> {
            int i = chosen.getSelectionModel().getSelectedIndex();
            if (i > 0) {
                PriorityCriterion c = chosen.getItems().remove(i);
                chosen.getItems().add(i - 1, c);
                chosen.getSelectionModel().select(i - 1);
            }
        });
        down.setOnAction(ev -> {
            int i = chosen.getSelectionModel().getSelectedIndex();
            if (i >= 0 && i < chosen.getItems().size() - 1) {
                PriorityCriterion c = chosen.getItems().remove(i);
                chosen.getItems().add(i + 1, c);
                chosen.getSelectionModel().select(i + 1);
            }
        });
        body.getChildren().addAll(
                new Label("Organising club:"), clubField,
                new Label("Available:"), available,
                new HBox(8, add, remove, up, down),
                new Label("Active policy (top = highest priority):"), chosen);

        dialog.getDialogPane().setContent(body);
        dialog.getDialogPane().getButtonTypes().addAll(ButtonType.OK, ButtonType.CANCEL);
        dialog.setResultConverter(bt -> {
            if (bt != ButtonType.OK) return null;
            List<PriorityCriterion> list = new ArrayList<>(chosen.getItems());
            if (list.isEmpty()) list = BuiltInCriteria.defaultPolicy();
            return new PriorityPolicy(list);
        });
        dialog.showAndWait().ifPresent(policy -> {
            e.setPriorityPolicy(policy);
            e.setPersistedPolicy(true);
            e.setOrganizingClub(clubField.getText());
            try { db.updateEventPolicy(e); } catch (SQLException ex) {
                alert(Alert.AlertType.ERROR, "Could not save priority order", ex.getMessage());
                return;
            }
            List<WaitEntry> snap = new ArrayList<>();
            e.getWaitlist().forEach(snap::add);
            e.getWaitlist().removeIf(w -> true);
            snap.forEach(w -> e.getWaitlist().add(new WaitEntry(w.getStudent(), w.getOrder(), e)));
            say("Policy updated: " + policy.summary());
            refreshCurrent();
        });
    }

    // ===================== HELPERS =====================

    private VBox sectionTitle(String eyebrow, String title, String sub) {
        Label eye = new Label(eyebrow);
        eye.setStyle("-fx-text-fill: " + ACCENT + "; -fx-font-size: 12px; -fx-font-weight: 800; -fx-letter-spacing: 1;");
        Label t = new Label(title);
        t.setStyle("-fx-font-size: 28px; -fx-font-weight: 800; -fx-text-fill: " + INK + ";");
        Label s = new Label(sub);
        s.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 13px;");
        s.setWrapText(true);
        return new VBox(4, eye, t, s);
    }

    private Button solidBtn(String text, String bg, String fg) {
        Button b = new Button(text);
        b.setStyle("-fx-background-color: " + bg + "; -fx-text-fill: " + fg
                + "; -fx-font-weight: 800; -fx-font-size: 14px; -fx-background-radius: 10; -fx-padding: 11 18; -fx-cursor: hand;");
        return b;
    }

    private Button softBtn(String text) {
        Button b = new Button(text);
        b.setStyle("-fx-background-color: #f1f5f9; -fx-text-fill: " + MUTED
                + "; -fx-font-weight: 700; -fx-background-radius: 10; -fx-padding: 10 16;");
        return b;
    }

    private Button ghostBtn(String text) {
        Button b = new Button(text);
        b.setStyle("-fx-background-color: transparent; -fx-text-fill: white; -fx-border-color: rgba(255,255,255,0.35); "
                + "-fx-border-radius: 10; -fx-background-radius: 10; -fx-padding: 10 16; -fx-font-weight: 700; -fx-cursor: hand;");
        return b;
    }

    private HBox buildFooter() {
        status.setStyle("-fx-text-fill: " + MUTED + "; -fx-font-size: 12px;");
        HBox bar = new HBox(status);
        bar.setPadding(new Insets(8, 28, 10, 28));
        bar.setStyle("-fx-background-color: " + WHITE + "; -fx-border-color: " + LINE + "; -fx-border-width: 1 0 0 0;");
        return bar;
    }

    private void startNotificationThread() {
        Thread t = new Thread(() -> {
            try {
                while (true) {
                    String message = board.take();
                    Platform.runLater(() -> say(message));
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }, "notification-consumer");
        t.setDaemon(true);
        t.start();
    }

    private void say(String msg) {
        status.setText(msg);
        AppLog.write(msg);
    }

    private void alert(Alert.AlertType type, String title, String content) {
        Alert a = new Alert(type);
        a.setTitle(title);
        a.setHeaderText(title);
        a.setContentText(content);
        a.showAndWait();
    }
}
