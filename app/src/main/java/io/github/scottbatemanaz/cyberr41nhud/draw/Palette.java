package io.github.scottbatemanaz.cyberr41nhud.draw;

/** The two looks of the scene. Neon colours stay; what changes is the city and how hard things glow. */
public final class Palette {
    public static final int CYAN = 0xFF00F0FF, MAGENTA = 0xFFFF2BD6, AMBER = 0xFFFFB000, TEXT = 0xFFDFF9FF;

    public final boolean day;
    /** Plain sky, only seen if the street picture cannot be read. */
    public final int skyTop, skyMid, skyBottom;
    /** Panel glass behind the HUD text. */
    public final int glass;
    /** Multiplier for glow radius and sign brightness. */
    public final float glow, signAlpha;
    public final int rain;
    public final float rainFactor;

    private Palette(boolean day, int skyTop, int skyMid, int skyBottom, int glass, float glow, float signAlpha, int rain, float rainFactor) {
        this.day = day;
        this.skyTop = skyTop;
        this.skyMid = skyMid;
        this.skyBottom = skyBottom;
        this.glass = glass;
        this.glow = glow;
        this.signAlpha = signAlpha;
        this.rain = rain;
        this.rainFactor = rainFactor;
    }

    public static final Palette NIGHT = new Palette(false, 0xFF000000, 0xFF07040F, 0xFF14061C,
            0x8C030A12, 1f, 1f, 0x33C8E4FF, 1f);

    /** Smoggy amber haze over grey concrete; neon still on but washed out; darker glass behind the HUD. */
    public static final Palette DAY = new Palette(true, 0xFFC58A4A, 0xFF7A6250, 0xFF3B3A3C,
            0xB80A0E14, 0.55f, 0.75f, 0x33EBF4FF, 0.7f);

    /** forcedDay (true/false) wins; otherwise today's sunrise and sunset, or 07:00–18:00 before any weather. */
    public static Palette choose(Boolean forcedDay, io.github.scottbatemanaz.cyberr41nhud.Weather w, java.time.ZonedDateTime now) {
        if (forcedDay != null) return forcedDay ? DAY : NIGHT;
        return w.isDay(now) ? DAY : NIGHT;
    }
}
