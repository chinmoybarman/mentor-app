package in.mentor.focus;

public class LimitRuleTest {
    static int failed;

    static void check(String name, boolean want, boolean got) {
        if (want != got) failed++;
        System.out.println((want == got ? "PASS " : "FAIL ") + name);
    }

    public static void main(String[] args) {
        String today = "2027-01-02", yesterday = "2027-01-01";
        check("below three quarters is quiet", false, LimitRule.warnEarly(33, 45, true, "", today));
        check("three quarters warns", true, LimitRule.warnEarly(34, 45, true, "", today));
        check("one minute left warns", true, LimitRule.warnEarly(44, 45, true, "", today));
        check("the limit has its own warning", false, LimitRule.warnEarly(45, 45, true, "", today));
        check("past the limit has its own warning", false, LimitRule.warnEarly(90, 45, true, "", today));
        check("warned today stays quiet, also after a restart", false,
                LimitRule.warnEarly(40, 45, true, today, today));
        check("a new day warns again", true, LimitRule.warnEarly(40, 45, true, yesterday, today));
        check("a broken count is quiet", false, LimitRule.warnEarly(40, 45, false, "", today));
        check("no reels is quiet", false, LimitRule.warnEarly(0, 45, true, "", today));
        check("a zero limit is quiet", false, LimitRule.warnEarly(0, 0, true, "", today));

        check("the text gives the minutes left", true, Vibe.limitNear(34, 45).startsWith("11 minutes left"));
        check("one minute is singular", true, Vibe.limitNear(44, 45).startsWith("1 minute left"));
        if (failed > 0) System.exit(1);
    }
}
