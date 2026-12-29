package in.mentor.focus;

import java.time.ZoneId;
import java.time.ZonedDateTime;

public class DayChangeTest {
    static int failed;

    static void check(String name, boolean want, boolean got) {
        if (want != got) failed++;
        System.out.println((want == got ? "PASS " : "FAIL ") + name);
    }

    static long at(ZoneId zone, int month, int day, int hour, int minute) {
        return ZonedDateTime.of(2026, month, day, hour, minute, 0, 0, zone).toInstant().toEpochMilli();
    }

    public static void main(String[] args) {
        ZoneId india = ZoneId.of("Asia/Kolkata"), utc = ZoneId.of("UTC");
        long late = at(india, 12, 28, 23, 59), midnight = at(india, 12, 29, 0, 0);
        check("23:59 to 00:01 is a new day", true, DayChange.between(late, at(india, 12, 29, 0, 1), india));
        check("midnight itself is a new day", true, DayChange.between(late, midnight, india));
        check("last moment before midnight is not", false, DayChange.between(late, midnight - 1, india));
        check("00:00 to 23:59 is one day", false, DayChange.between(midnight, at(india, 12, 29, 23, 59), india));
        check("same time next day is a new day", true, DayChange.between(late, late + 24 * 3600000L, india));
        check("clock set back a day is a change", true, DayChange.between(midnight, late, india));
        check("midnight follows the phone's zone", false, DayChange.between(late, midnight, utc));
        if (failed > 0) System.exit(1);
    }
}
