package io.github.scottbatemanaz.cyberr41nhud.draw;

import java.time.ZonedDateTime;

import io.github.scottbatemanaz.cyberr41nhud.Background;
import io.github.scottbatemanaz.cyberr41nhud.Weather;

/** The two looks of each background. Neon colours stay; what changes is the scene and how hard things glow. */
public final class Palette {
    public static final int CYAN = 0xFF00F0FF, MAGENTA = 0xFFFF2BD6, AMBER = 0xFFFFB000, TEXT = 0xFFDFF9FF;

    public final boolean day;
    /** Panel glass behind the HUD text. */
    public final int glass;
    /** Multipliers: how far the HUD's lines glow, and how many of the drops fall. */
    public final float glow, rainFactor;
    /** A trace of carbon weave and silver hairlines in the panels. */
    public boolean carbon;
    /** Near drops are longer and brighter, so the rain reads against a lit picture. */
    public boolean deepRain;
    /** Sign brightness and rain colour. The live city has its own. */
    public float signAlpha;
    public int rain;
    /** The skyline's sky; behind the street, only seen if its picture cannot be read. */
    public int skyTop, skyMid, skyBottom;
    /** Skyline only. */
    public int farBuilding, building, buildingEdge;
    public float windowChance, windowAlpha;

    private Palette(boolean day, int glass, float glow, float rainFactor) {
        this.day = day;
        this.glass = glass;
        this.glow = glow;
        this.rainFactor = rainFactor;
    }

    private Palette carbon() {
        carbon = true;
        return this;
    }

    private Palette signs(float alpha, int rainColour, boolean deep) {
        signAlpha = alpha;
        rain = rainColour;
        deepRain = deep;
        return this;
    }

    private Palette sky(int top, int mid, int bottom) {
        skyTop = top;
        skyMid = mid;
        skyBottom = bottom;
        return this;
    }

    private Palette buildings(int far, int near, int edge, float chance, float alpha) {
        farBuilding = far;
        building = near;
        buildingEdge = edge;
        windowChance = chance;
        windowAlpha = alpha;
        return this;
    }

    // By day the HUD glows less and its glass is darker, so the text stays readable.

    public static final Palette CITY_NIGHT = new Palette(false, 0xA6050509, 1f, 1f).carbon();
    public static final Palette CITY_DAY = new Palette(true, 0xCC090A0D, 0.55f, 0.4f).carbon();

    public static final Palette STREET_NIGHT = new Palette(false, 0x8C030A12, 1f, 1f)
            .signs(1f, 0x33C8E4FF, true).sky(0xFF000000, 0xFF07040F, 0xFF14061C);
    public static final Palette STREET_DAY = new Palette(true, 0xB80A0E14, 0.55f, 0.7f)
            .signs(0.75f, 0x33EBF4FF, true).sky(0xFFC58A4A, 0xFF7A6250, 0xFF3B3A3C);

    public static final Palette SKYLINE_NIGHT = new Palette(false, 0x8C030A12, 1f, 1f)
            .signs(1f, 0x38AAD7F0, false).sky(0xFF000000, 0xFF07040F, 0xFF14061C)
            .buildings(0xE60A0814, 0xFF04030A, 0, 0.12f, 1f);
    public static final Palette SKYLINE_DAY = new Palette(true, 0xB80A0E14, 0.55f, 0.4f)
            .signs(0.75f, 0x24AAD7F0, false).sky(0xFFC58A4A, 0xFF7A6250, 0xFF3B3A3C)
            .buildings(0x8C5A524E, 0xFF3A3634, 0x0AFFFFFF, 0.05f, 0.55f);

    /** forcedDay (true/false) wins; otherwise today's sunrise and sunset, or 07:00–18:00 before any weather. */
    public static Palette choose(Background b, Boolean forcedDay, Weather w, ZonedDateTime now) {
        return (forcedDay != null ? forcedDay : w.isDay(now)) ? b.day : b.night;
    }
}
