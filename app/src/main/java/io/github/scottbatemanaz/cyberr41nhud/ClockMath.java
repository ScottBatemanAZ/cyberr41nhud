package io.github.scottbatemanaz.cyberr41nhud;

import java.time.LocalTime;

/** Hand angles in degrees clockwise from 12. */
public final class ClockMath {
    private ClockMath() {}

    public static double hourDeg(LocalTime t) {
        return (t.getHour() % 12 + t.getMinute() / 60.0) * 30;
    }

    public static double minuteDeg(LocalTime t) {
        return (t.getMinute() + t.getSecond() / 60.0) * 6;
    }

    public static double secondDeg(LocalTime t) {
        return t.getSecond() * 6;
    }
}
