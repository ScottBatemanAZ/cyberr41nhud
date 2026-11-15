package io.github.scottbatemanaz.cyberr41nhud.scores;

import java.util.ArrayList;
import java.util.List;

/** The ENGAGEMENTS panel shows five rows; with a pinned first row the others page four at a time. */
public final class ScorePager {
    static final int ROWS = 5;
    static final long PAGE_MS = 15_000;

    private final List<String[]> rows;
    private final boolean pinned;

    public ScorePager(List<String[]> rows, boolean firstPinned) {
        this.rows = rows;
        this.pinned = firstPinned;
    }

    public List<String[]> page(long elapsedMs) {
        if (rows.size() <= ROWS) return rows;
        List<String[]> out = new ArrayList<>(ROWS);
        int from = pinned ? 1 : 0, per = pinned ? ROWS - 1 : ROWS;
        int pages = (rows.size() - from + per - 1) / per;
        int p = (int) ((elapsedMs / PAGE_MS) % pages);
        if (pinned) out.add(rows.get(0));
        int start = from + p * per;
        for (int i = start; i < Math.min(rows.size(), start + per); i++) out.add(rows.get(i));
        return out;
    }
}
