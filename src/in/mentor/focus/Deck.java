package in.mentor.focus;

import java.util.ArrayDeque;
import java.util.Collection;

/** A finite pile of cards: done takes one away, later puts it at the back. Plain Java. */
final class Deck<T> {
    private final ArrayDeque<T> cards;

    Deck(Collection<T> cards) {
        this.cards = new ArrayDeque<>(cards);
    }

    /** The card on top, or null when none are left. */
    T top() {
        return cards.peekFirst();
    }

    int size() {
        return cards.size();
    }

    T done() {
        return cards.pollFirst();
    }

    void later() {
        T card = cards.pollFirst();
        if (card != null) cards.addLast(card);
    }
}
