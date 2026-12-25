package io.github.scottbatemanaz.cyberr41nhud.draw;

import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;

import io.github.scottbatemanaz.cyberr41nhud.Weather;

/**
 * The Tactical HUD panels. Glass, borders and headers are static; the live text is drawn each
 * frame with a soft shadow glow (cheap, unlike blur).
 */
public final class Panels {
    public static final RectF TSTAMP = new RectF(100, 80, 560, 268);
    public static final RectF ATMOS = new RectF(100, 316, 680, 560);
    public static final RectF ENGAGE = new RectF(100, 600, 760, 900);
    public static final RectF NET = new RectF(1500, 80, 1840, 268);
    public static final RectF CAMERA = new RectF(1334, 744, 1824, 1034);

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("h:mm", Locale.US);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("EEE '·' d MMM yyyy", Locale.US);

    private final Paint time, date, tempC, tempF, cond, warn, league, row, rowRight, net, dim;

    public Panels(Fonts f) {
        time = text(f.display, 76, Palette.CYAN, 9, 700);
        date = text(f.ui, 30, Palette.TEXT, 0, 0);
        date.setLetterSpacing(0.3f);
        tempC = text(f.display, 104, Palette.CYAN, 11, 600);
        tempF = text(f.display, 48, Palette.AMBER, 7, 400);
        cond = text(f.ui, 24, Palette.TEXT, 0, 0);
        cond.setLetterSpacing(0.25f);
        cond.setAlpha(217);
        warn = text(f.ui, 24, Palette.AMBER, 5, 0);
        warn.setLetterSpacing(0.25f);
        league = text(f.mono, 16, Palette.AMBER, 0, 0);
        league.setLetterSpacing(0.1f);
        row = text(f.ui, 26, Palette.TEXT, 0, 0);
        rowRight = text(f.mono, 24, Palette.TEXT, 0, 0);
        rowRight.setTextAlign(Paint.Align.RIGHT);
        net = text(f.mono, 20, Palette.TEXT, 0, 0);
        net.setAlpha(230);
        dim = text(f.mono, 24, Palette.TEXT, 0, 0);
        dim.setAlpha(150);
        dim.setLetterSpacing(0.2f);
    }

    private static Paint text(android.graphics.Typeface tf, float size, int colour, float glow, int wght) {
        Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.SUBPIXEL_TEXT_FLAG);
        p.setTypeface(tf);
        p.setTextSize(size);
        p.setColor(colour);
        if (wght > 0) Fonts.weight(p, wght);
        if (glow > 0) p.setShadowLayer(glow, 0, 0, colour & 0xB3FFFFFF);
        return p;
    }

    /** Glass, neon left border and header for each panel, plus the camera brackets. */
    public static void drawStatic(Canvas c, Fonts f, Palette p, String atmosLabel) {
        chrome(c, f, p, TSTAMP, "T-STAMP", Palette.CYAN);
        chrome(c, f, p, ATMOS, "ATMOS · " + atmosLabel, Palette.CYAN);
        chrome(c, f, p, ENGAGE, "ENGAGEMENTS", Palette.CYAN);
        chrome(c, f, p, NET, "NET STATUS", Palette.MAGENTA);
        brackets(c, p, CAMERA);
    }

    private static void chrome(Canvas c, Fonts f, Palette p, RectF r, String header, int edge) {
        Paint glass = new Paint();
        glass.setColor(p.glass);
        c.drawRect(r, glass);
        if (p.carbon) carbon(c, r);
        Path line = new Path();
        line.moveTo(r.left + 1.5f, r.top);
        line.lineTo(r.left + 1.5f, r.bottom);
        Glow.stroke(c, line, edge, 3, 5 * p.glow);
        Paint h = new Paint(Paint.ANTI_ALIAS_FLAG);
        h.setTypeface(f.display);
        h.setTextSize(18);
        Fonts.weight(h, 600);
        h.setLetterSpacing(0.35f);
        h.setColor(edge == Palette.MAGENTA ? Palette.MAGENTA : Palette.AMBER);
        Glow.text(c, header, r.left + 24, r.top + 34, h, 3 * p.glow);
    }

    /** A trace of 2x2 carbon twill in the glass, with a hairline of silver along the top and bottom. */
    private static void carbon(Canvas c, RectF r) {
        Paint tow = new Paint();
        tow.setColor(0x07FFFFFF);
        c.save();
        c.clipRect(r);
        int n = 5;
        for (int j = 0; r.top + j * n < r.bottom; j++) {
            for (int i = -(j % 4); r.left + i * n < r.right; i += 4) {
                c.drawRect(r.left + i * n, r.top + j * n, r.left + (i + 2) * n - 1, r.top + (j + 1) * n - 1, tow);
            }
        }
        c.restore();
        Paint silver = new Paint();
        silver.setShader(new LinearGradient(r.left, 0, r.right, 0, 0xB4C9CBD6, 0x10C9CBD6, Shader.TileMode.CLAMP));
        c.drawRect(r.left, r.top, r.right, r.top + 1.5f, silver);
        c.drawRect(r.left, r.bottom - 1.5f, r.right, r.bottom, silver);
    }

    private static void brackets(Canvas c, Palette p, RectF r) {
        float o = 12, L = 44;
        float l = r.left - o, t = r.top - o, rt = r.right + o, b = r.bottom + o;
        Path path = new Path();
        path.moveTo(l, t + L); path.lineTo(l, t); path.lineTo(l + L, t);
        path.moveTo(rt - L, t); path.lineTo(rt, t); path.lineTo(rt, t + L);
        path.moveTo(l, b - L); path.lineTo(l, b); path.lineTo(l + L, b);
        path.moveTo(rt - L, b); path.lineTo(rt, b); path.lineTo(rt, b - L);
        Glow.stroke(c, path, Palette.CYAN, 3, 4 * p.glow);
    }

    public void drawTime(Canvas c, ZonedDateTime now) {
        c.drawText(TIME.format(now), TSTAMP.left + 24, TSTAMP.top + 122, time);
        c.drawText(DATE.format(now).toUpperCase(Locale.US), TSTAMP.left + 24, TSTAMP.top + 166, date);
    }

    public void drawWeather(Canvas c, Weather w) {
        float x = ATMOS.left + 24, base = ATMOS.top + 146;
        if (Double.isNaN(w.tempC)) {
            c.drawText("--°C", x, base, tempC);
            c.drawText("--°F", x + tempC.measureText("--°C") + 22, base, tempF);
            c.drawText("AWAITING FEED", x, base + 46, cond);
            return;
        }
        String cs = Math.round(w.tempC) + "°C";
        c.drawText(cs, x, base, tempC);
        c.drawText(w.tempF + "°F", x + tempC.measureText(cs) + 22, base, tempF);
        c.drawText(w.condition + " · " + w.wind, x, base + 46, cond);
        if (w.warning != null) c.drawText("⚠ " + w.warning, x, base + 82, warn);
    }

    public void drawScores(Canvas c, List<String[]> rows, boolean anyTeams) {
        float x = ENGAGE.left + 24, right = ENGAGE.right - 22, y = ENGAGE.top + 84;
        if (!anyTeams) {
            c.drawText("NO TEAMS SET", x, y, dim);
            c.drawText("ADD THEM WITH CONFIGURE.PS1", x, y + 40, dim);
            return;
        }
        if (rows.isEmpty()) {
            c.drawText("AWAITING FEED", x, y, dim);
            return;
        }
        for (String[] r : rows) {
            c.drawText(r[0], x, y, league);
            c.drawText(r[1], x + 76, y, row);
            c.drawText(r[2], right, y, rowRight);
            y += 44;
        }
    }

    public void drawNet(Canvas c, String node, String link, String feeds, String sync) {
        float x = NET.left + 24, y = NET.top + 72;
        c.drawText("NODE  " + node, x, y, net);
        c.drawText("LINK  " + link, x, y + 32, net);
        c.drawText("FEEDS " + feeds, x, y + 64, net);
        c.drawText("SYNC  " + sync, x, y + 96, net);
    }
}
