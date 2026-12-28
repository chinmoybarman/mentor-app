package in.mentor.focus;

public class StudyTitleTest {
    static int failed;

    static void check(String title, boolean want) {
        boolean ok = StudyTitle.matches(title) == want;
        if (!ok) failed++;
        System.out.println((ok ? "PASS " : "FAIL ") + (want ? "study: " : "not study: ") + title);
    }

    public static void main(String[] args) {
        check("Block 1: PYQs, chapter one", true);
        check("Block 12: any topic", true);
        check("PYQ set", true);
        check("Full mock test", true);
        check("Study: chapter two", true);
        check("STUDY", true);
        check("Practical, 10:30", true);
        check("Lab practicals", true);
        check("GATE-2027 paper", true);
        check("gate exam", true);

        check("Not done, moved: block 1", false);
        check("Internship: apply for study role", false);
        check("Gym: block 2", false);
        check("Investigate laptop noise", false);
        check("Block the calendar", false);
        check("Call about hammock", false);
        check("Plan tomorrow", false);
        check("", false);
        if (failed > 0) System.exit(1);
    }
}
