package crowdgrid.util;

import java.util.List;
import java.util.stream.Collectors;

public final class TextUtil {
    private TextUtil() { }

    /** Unit 5: generic method. Turns any list into one line per item (uses a stream). */
    public static <T> String lines(List<T> items) {
        return items.stream().map(Object::toString).collect(Collectors.joining("\n"));
    }
}
