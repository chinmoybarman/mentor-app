package in.mentor.focus;

import java.util.List;

public class DeckTest {
    static int failed;

    static void check(String name, Object want, Object got) {
        boolean ok = want == null ? got == null : want.equals(got);
        if (!ok) failed++;
        System.out.println((ok ? "PASS " : "FAIL ") + name + (ok ? "" : ": want " + want + ", got " + got));
    }

    public static void main(String[] args) {
        Deck<String> d = new Deck<>(List.of("a", "b", "c"));
        check("first card is on top", "a", d.top());
        d.later();
        check("later shows the next card", "b", d.top());
        check("later keeps the card", 3, d.size());
        check("done removes the top card", "b", d.done());
        check("then the next one", "c", d.top());
        d.done();
        check("a later card comes back", "a", d.top());
        d.later();
        check("the only card stays after later", "a", d.top());
        d.done();
        check("empty deck has no top", null, d.top());
        check("done on an empty deck is safe", null, d.done());
        d.later();
        check("later on an empty deck is safe", 0, d.size());

        check("under the limit", Vibe.GOOD, Vibe.verdict(0, 45));
        check("just under three quarters", Vibe.GOOD, Vibe.verdict(33, 45));
        check("three quarters is close", Vibe.CLOSE, Vibe.verdict(34, 45));
        check("one minute left is close", Vibe.CLOSE, Vibe.verdict(44, 45));
        check("at the limit is over", Vibe.OVER, Vibe.verdict(45, 45));
        check("past the limit is over", Vibe.OVER, Vibe.verdict(300, 45));
        check("a warning gives the figure", true, Vibe.limitHit(50, true).contains("50 minutes"));
        check("a broken count gives no figure", false, Vibe.limitHit(43320, false).matches(".*\\d.*"));
        check("short story text is large", 44, Vibe.storySize("3 of 5 done"));
        check("a long word gets smaller text", 28, Vibe.storySize("Electromagnetics"));
        check("a long title gets smaller text", 28, Vibe.storySize("Block 2: signals and systems"));
        check("empty story text is safe", 44, Vibe.storySize(""));
        check("the limit comes first", true, Vibe.OVER.startsWith("Limit hit"));
        for (int h = 0; h < 24; h++) if (Vibe.greeting(h).isEmpty()) failed++;
        check("night greeting says sleep", true, Vibe.greeting(2).contains("bed"));
        if (failed > 0) System.exit(1);
    }
}
