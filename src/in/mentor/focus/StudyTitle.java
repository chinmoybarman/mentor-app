package in.mentor.focus;

import java.util.regex.Pattern;

/** Decides from its title whether a calendar event is study time. Plain Java. */
final class StudyTitle {
    private static final Pattern STUDY = Pattern.compile(
            "\\b(study|studying|practicals?|gate|pyqs?|mocks?|block\\s*\\d+)\\b", Pattern.CASE_INSENSITIVE);
    /** Moved, gym and job events can mention study words without being study time. */
    private static final Pattern OTHER = Pattern.compile(
            "^\\s*(not done|gym|internship)\\b", Pattern.CASE_INSENSITIVE);

    static boolean matches(String title) {
        return STUDY.matcher(title).find() && !OTHER.matcher(title).find();
    }
}
