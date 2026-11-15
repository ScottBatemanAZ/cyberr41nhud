package io.github.scottbatemanaz.cyberr41nhud.scores;

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.List;

import org.junit.Test;

/** The panel holds five rows: the pinned first row stays, the rest page in fours every 15 s. */
public class ScorePagerTest {
    private static List<String[]> rows(int n) {
        List<String[]> r = new ArrayList<>();
        for (int i = 0; i < n; i++) r.add(new String[]{"L", "T" + i, ""});
        return r;
    }

    private static String ids(List<String[]> page) {
        StringBuilder b = new StringBuilder();
        for (String[] r : page) b.append(r[1].substring(1));
        return b.toString();
    }

    @Test
    public void ninePinnedRowsPageInFours() {
        ScorePager p = new ScorePager(rows(9), true);
        assertEquals("01234", ids(p.page(0)));
        assertEquals("01234", ids(p.page(14_999)));
        assertEquals("05678", ids(p.page(15_000)));
        assertEquals("01234", ids(p.page(30_000)));
    }

    @Test
    public void lastPageMayBeShort() {
        ScorePager p = new ScorePager(rows(7), true);
        assertEquals("01234", ids(p.page(0)));
        assertEquals("056", ids(p.page(15_000)));
    }

    @Test
    public void fewRowsNeverPage() {
        ScorePager p = new ScorePager(rows(3), true);
        assertEquals("012", ids(p.page(0)));
        assertEquals("012", ids(p.page(45_000)));
    }

    @Test
    public void unpinnedPagesInFives() {
        ScorePager p = new ScorePager(rows(7), false);
        assertEquals("01234", ids(p.page(0)));
        assertEquals("56", ids(p.page(15_000)));
    }

    @Test
    public void emptyIsEmpty() {
        assertEquals(0, new ScorePager(new ArrayList<>(), true).page(0).size());
    }
}
