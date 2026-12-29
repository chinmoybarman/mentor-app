package in.mentor.focus;

import java.time.Instant;
import java.time.ZoneId;

/** Tells when figures read earlier belong to another day. Plain Java. */
final class DayChange {
    static boolean between(long before, long now, ZoneId zone) {
        return !Instant.ofEpochMilli(before).atZone(zone).toLocalDate()
                .equals(Instant.ofEpochMilli(now).atZone(zone).toLocalDate());
    }
}
