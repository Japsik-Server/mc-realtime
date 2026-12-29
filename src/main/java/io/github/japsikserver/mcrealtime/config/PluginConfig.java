package io.github.japsikserver.mcrealtime.config;

import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Objects;

public record PluginConfig(
        boolean enabled,
        ZoneId zoneId,
        List<String> worlds,
        MappingMode mode,
        LocalTime sunriseTime,
        int sunriseTick,
        List<TimeAnchor> anchors,
        long syncIntervalTicks,
        boolean pauseWorldClock,
        boolean smoothClockRate,
        boolean restoreOnDisable,
        boolean preventSleepSkip,
        boolean preventCommandSkip
) {
    public PluginConfig {
        Objects.requireNonNull(zoneId, "zoneId");
        worlds = List.copyOf(Objects.requireNonNull(worlds, "worlds"));
        Objects.requireNonNull(mode, "mode");
        Objects.requireNonNull(sunriseTime, "sunriseTime");
        anchors = List.copyOf(Objects.requireNonNull(anchors, "anchors"));
        if (sunriseTick < 0 || sunriseTick >= TimeAnchor.TICKS_PER_DAY) {
            throw new IllegalArgumentException("sunrise-tick out of range [0, 23999]: " + sunriseTick);
        }
        if (syncIntervalTicks < 1L) {
            throw new IllegalArgumentException("sync-interval-ticks must be >= 1: " + syncIntervalTicks);
        }
    }

    public PluginConfig withEnabled(boolean newEnabled) {
        return new PluginConfig(
                newEnabled,
                zoneId,
                worlds,
                mode,
                sunriseTime,
                sunriseTick,
                anchors,
                syncIntervalTicks,
                pauseWorldClock,
                smoothClockRate,
                restoreOnDisable,
                preventSleepSkip,
                preventCommandSkip
        );
    }

    public PluginConfig withSunriseTime(LocalTime newSunriseTime) {
        return new PluginConfig(
                enabled,
                zoneId,
                worlds,
                mode,
                newSunriseTime,
                sunriseTick,
                anchors,
                syncIntervalTicks,
                pauseWorldClock,
                smoothClockRate,
                restoreOnDisable,
                preventSleepSkip,
                preventCommandSkip
        );
    }

    public PluginConfig withSunriseTick(int newSunriseTick) {
        return new PluginConfig(
                enabled,
                zoneId,
                worlds,
                mode,
                sunriseTime,
                newSunriseTick,
                anchors,
                syncIntervalTicks,
                pauseWorldClock,
                smoothClockRate,
                restoreOnDisable,
                preventSleepSkip,
                preventCommandSkip
        );
    }

    public PluginConfig withZoneId(ZoneId newZoneId) {
        return new PluginConfig(
                enabled,
                newZoneId,
                worlds,
                mode,
                sunriseTime,
                sunriseTick,
                anchors,
                syncIntervalTicks,
                pauseWorldClock,
                smoothClockRate,
                restoreOnDisable,
                preventSleepSkip,
                preventCommandSkip
        );
    }
}
