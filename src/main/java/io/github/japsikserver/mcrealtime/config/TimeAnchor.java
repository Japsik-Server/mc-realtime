package io.github.japsikserver.mcrealtime.config;

import java.time.LocalTime;

public record TimeAnchor(LocalTime time, double secondsOfDay, int tick) {
    public static final double SECONDS_PER_DAY = 86_400.0;
    public static final int TICKS_PER_DAY = 24_000;

    public TimeAnchor(LocalTime time, int tick) {
        this(time, toSecondsOfDay(time), tick);
    }

    public TimeAnchor {
        if (time == null) {
            throw new IllegalArgumentException("Anchor time must not be null");
        }
        if (Double.isNaN(secondsOfDay) || secondsOfDay < 0.0 || secondsOfDay >= SECONDS_PER_DAY) {
            throw new IllegalArgumentException("Anchor secondsOfDay out of range [0, 86400): " + secondsOfDay);
        }
        if (tick < 0 || tick >= TICKS_PER_DAY) {
            throw new IllegalArgumentException("Anchor tick out of range [0, 23999]: " + tick);
        }
    }

    public static double toSecondsOfDay(LocalTime time) {
        return time.toSecondOfDay() + (time.getNano() / 1_000_000_000.0);
    }
}
