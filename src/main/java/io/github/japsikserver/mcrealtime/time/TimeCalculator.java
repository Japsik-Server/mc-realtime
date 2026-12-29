package io.github.japsikserver.mcrealtime.time;

import io.github.japsikserver.mcrealtime.config.MappingMode;
import io.github.japsikserver.mcrealtime.config.PluginConfig;
import io.github.japsikserver.mcrealtime.config.TimeAnchor;

import java.time.Duration;
import java.time.ZonedDateTime;
import java.util.List;

public final class TimeCalculator {
    public static final double SECONDS_PER_DAY = TimeAnchor.SECONDS_PER_DAY;
    public static final int TICKS_PER_DAY = TimeAnchor.TICKS_PER_DAY;
    public static final long HALF_DAY_TICKS = TICKS_PER_DAY / 2L;
    public static final double SERVER_TICKS_PER_SECOND = 20.0;
    public static final float UNIFORM_REALTIME_CLOCK_RATE = (float) (TICKS_PER_DAY / (SECONDS_PER_DAY * SERVER_TICKS_PER_SECOND));

    private TimeCalculator() {
    }

    public static double computeExactDayTick(ZonedDateTime now, PluginConfig config) {
        double nowSeconds = TimeAnchor.toSecondsOfDay(now.toLocalTime());
        if (config.mode() == MappingMode.SUNRISE_OFFSET) {
            double sunriseSeconds = TimeAnchor.toSecondsOfDay(config.sunriseTime());
            double elapsedSinceSunrise = positiveMod(nowSeconds - sunriseSeconds, SECONDS_PER_DAY);
            double tick = config.sunriseTick() + (elapsedSinceSunrise / SECONDS_PER_DAY) * TICKS_PER_DAY;
            return positiveMod(tick, TICKS_PER_DAY);
        }
        return interpolateAnchors(nowSeconds, config.anchors());
    }

    public static int computeDayTick(ZonedDateTime now, PluginConfig config) {
        double exact = computeExactDayTick(now, config);
        return Math.floorMod((int) Math.floor(exact), TICKS_PER_DAY);
    }

    /**
     * Returns the Minecraft clock ticks per server tick required to match real-time progression.
     * In sunrise-offset mode this is constant (1 / 72). In anchors mode this depends on the current segment.
     */
    public static float computeClockRate(ZonedDateTime now, PluginConfig config) {
        if (config.mode() == MappingMode.SUNRISE_OFFSET) {
            return UNIFORM_REALTIME_CLOCK_RATE;
        }
        List<TimeAnchor> anchors = config.anchors();
        if (anchors.size() < 2) {
            return 0.0F;
        }
        double nowSeconds = TimeAnchor.toSecondsOfDay(now.toLocalTime());
        int prevIndex = findPreviousAnchorIndex(nowSeconds, anchors);
        TimeAnchor prev = anchors.get(prevIndex);
        TimeAnchor next = anchors.get((prevIndex + 1) % anchors.size());
        double spanSeconds = positiveMod(next.secondsOfDay() - prev.secondsOfDay(), SECONDS_PER_DAY);
        double spanTicks = positiveMod(next.tick() - prev.tick(), TICKS_PER_DAY);
        if (spanSeconds <= 0.0 || spanTicks <= 0.0) {
            return 0.0F;
        }
        return (float) (spanTicks / (spanSeconds * SERVER_TICKS_PER_SECOND));
    }

    public static long resolveNextFullTime(long currentFullTime, int targetDayTick) {
        int normalizedTarget = Math.floorMod(targetDayTick, TICKS_PER_DAY);
        long currentDayTick = Math.floorMod(currentFullTime, (long) TICKS_PER_DAY);
        long delta = normalizedTarget - currentDayTick;

        if (delta < -HALF_DAY_TICKS) {
            delta += TICKS_PER_DAY;
        } else if (delta > HALF_DAY_TICKS) {
            delta -= TICKS_PER_DAY;
        }

        long next = currentFullTime + delta;
        return Math.max(0L, next);
    }

    public static Duration durationUntilTick(ZonedDateTime now, PluginConfig config, int targetTick) {
        int normalizedTarget = Math.floorMod(targetTick, TICKS_PER_DAY);
        double nowSeconds = TimeAnchor.toSecondsOfDay(now.toLocalTime());

        if (config.mode() == MappingMode.SUNRISE_OFFSET) {
            double sunriseSeconds = TimeAnchor.toSecondsOfDay(config.sunriseTime());
            double targetOffsetTicks = positiveMod(normalizedTarget - config.sunriseTick(), TICKS_PER_DAY);
            double targetSeconds = positiveMod(
                    sunriseSeconds + (targetOffsetTicks / TICKS_PER_DAY) * SECONDS_PER_DAY,
                    SECONDS_PER_DAY
            );
            double waitSeconds = positiveMod(targetSeconds - nowSeconds, SECONDS_PER_DAY);
            return Duration.ofMillis(Math.round(waitSeconds * 1000.0));
        }

        List<TimeAnchor> anchors = config.anchors();
        if (anchors.size() < 2) {
            return Duration.ZERO;
        }

        double currentTick = interpolateAnchors(nowSeconds, anchors);
        if (Math.floorMod((int) Math.floor(currentTick), TICKS_PER_DAY) == normalizedTarget) {
            return Duration.ZERO;
        }

        for (int i = 0; i < anchors.size(); i++) {
            TimeAnchor prev = anchors.get(i);
            TimeAnchor next = anchors.get((i + 1) % anchors.size());
            double spanTick = positiveMod(next.tick() - prev.tick(), TICKS_PER_DAY);
            if (spanTick <= 0.0) {
                continue;
            }
            double offsetFromPrevTick = positiveMod(normalizedTarget - prev.tick(), TICKS_PER_DAY);
            if (offsetFromPrevTick < spanTick) {
                double spanSeconds = positiveMod(next.secondsOfDay() - prev.secondsOfDay(), SECONDS_PER_DAY);
                double fraction = offsetFromPrevTick / spanTick;
                double targetSeconds = positiveMod(prev.secondsOfDay() + fraction * spanSeconds, SECONDS_PER_DAY);
                double waitSeconds = positiveMod(targetSeconds - nowSeconds, SECONDS_PER_DAY);
                return Duration.ofMillis(Math.round(waitSeconds * 1000.0));
            }
        }
        return Duration.ZERO;
    }

    private static double interpolateAnchors(double nowSeconds, List<TimeAnchor> anchors) {
        if (anchors.size() < 2) {
            throw new IllegalStateException("anchors mode requires at least 2 anchors");
        }

        int prevIndex = findPreviousAnchorIndex(nowSeconds, anchors);
        TimeAnchor prev = anchors.get(prevIndex);
        TimeAnchor next = anchors.get((prevIndex + 1) % anchors.size());

        double spanSeconds = positiveMod(next.secondsOfDay() - prev.secondsOfDay(), SECONDS_PER_DAY);
        if (spanSeconds <= 0.0) {
            return prev.tick();
        }
        double elapsedSeconds = positiveMod(nowSeconds - prev.secondsOfDay(), SECONDS_PER_DAY);
        double fraction = Math.min(1.0, Math.max(0.0, elapsedSeconds / spanSeconds));
        double spanTicks = positiveMod(next.tick() - prev.tick(), TICKS_PER_DAY);
        return positiveMod(prev.tick() + fraction * spanTicks, TICKS_PER_DAY);
    }

    private static int findPreviousAnchorIndex(double nowSeconds, List<TimeAnchor> anchors) {
        int prevIndex = anchors.size() - 1;
        for (int i = 0; i < anchors.size(); i++) {
            if (anchors.get(i).secondsOfDay() <= nowSeconds) {
                prevIndex = i;
            } else {
                break;
            }
        }
        return prevIndex;
    }

    public static double positiveMod(double value, double modulus) {
        double result = value % modulus;
        return result < 0.0 ? result + modulus : result;
    }
}
