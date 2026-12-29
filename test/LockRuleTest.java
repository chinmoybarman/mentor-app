package in.mentor.focus;

public class LockRuleTest {
    static int failed;

    static void check(String name, boolean want, boolean got) {
        if (want != got) failed++;
        System.out.println((want == got ? "PASS " : "FAIL ") + name);
    }

    public static void main(String[] args) {
        check("fresh start is locked", true, LockRule.locked(true, true, false));
        check("unlocked stays open", false, LockRule.locked(true, true, true));
        check("switched off is open", false, LockRule.locked(false, true, false));
        check("phone without a screen lock is open", false, LockRule.locked(true, false, false));

        long left = 100000;
        check("never left does not lock again", false, LockRule.expired(0, left));
        check("a quick return stays open", false, LockRule.expired(left, left + 5000));
        check("just inside the grace time stays open", false, LockRule.expired(left, left + LockRule.GRACE_MS));
        check("a long absence locks again", true, LockRule.expired(left, left + LockRule.GRACE_MS + 1));
        check("a clock that went backwards locks", true, LockRule.expired(left, left - 1));
        if (failed > 0) System.exit(1);
    }
}
