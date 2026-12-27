package crowdgrid.model;

import java.util.List;

/** The choices offered in the profile drop-downs. */
public final class ProfileOptions {
    private ProfileOptions() { }

    public static final List<String> BRANCHES =
            List.of("CSE", "AI & ML", "Data Science", "ECE", "EEE", "Mechanical", "Civil");
    public static final List<Integer> YEARS = List.of(1, 2, 3, 4);
    public static final List<String> CLUBS = List.of(
            "Coding Club", "GDG On Campus", "IEEE Student Branch", "InfoSec Club", "Design Cell", "Sports Club", "Movie Club");
}
