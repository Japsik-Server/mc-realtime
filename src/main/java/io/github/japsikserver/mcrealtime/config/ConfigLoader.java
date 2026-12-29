package io.github.japsikserver.mcrealtime.config;

import org.bukkit.configuration.file.FileConfiguration;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ConfigLoader {
    private static final DateTimeFormatter TIME_HMS = DateTimeFormatter.ofPattern("H:mm:ss");
    private static final DateTimeFormatter TIME_HM = DateTimeFormatter.ofPattern("H:mm");

    private ConfigLoader() {
    }

    public static PluginConfig load(FileConfiguration config) {
        boolean enabled = config.getBoolean("enabled", true);
        String timezoneRaw = config.getString("timezone", "Asia/Seoul");
        List<String> worlds = config.getStringList("worlds");
        String modeRaw = config.getString("mode", MappingMode.SUNRISE_OFFSET.configKey());
        String sunriseTimeRaw = config.getString("sunrise-offset.sunrise-time", "07:39:00");
        int sunriseTick = config.getInt("sunrise-offset.sunrise-tick", 23100);
        List<Map<?, ?>> rawAnchors = config.getMapList("anchors");
        long syncIntervalTicks = config.getLong("sync-interval-ticks", 20L);
        boolean pauseWorldClock = config.getBoolean("pause-world-clock", false);
        boolean smoothClockRate = config.getBoolean("smooth-clock-rate", true);
        boolean restoreOnDisable = config.getBoolean("restore-on-disable", true);
        boolean preventSleepSkip = config.getBoolean("prevent-sleep-skip", true);
        boolean preventCommandSkip = config.getBoolean("prevent-command-skip", true);

        return parse(
                enabled,
                timezoneRaw,
                worlds,
                modeRaw,
                sunriseTimeRaw,
                sunriseTick,
                rawAnchors,
                syncIntervalTicks,
                pauseWorldClock,
                smoothClockRate,
                restoreOnDisable,
                preventSleepSkip,
                preventCommandSkip
        );
    }

    public static PluginConfig parse(
            boolean enabled,
            String timezoneRaw,
            List<String> worlds,
            String modeRaw,
            String sunriseTimeRaw,
            int sunriseTick,
            List<? extends Map<?, ?>> rawAnchors,
            long syncIntervalTicks,
            boolean pauseWorldClock,
            boolean restoreOnDisable,
            boolean preventSleepSkip,
            boolean preventCommandSkip
    ) {
        return parse(
                enabled,
                timezoneRaw,
                worlds,
                modeRaw,
                sunriseTimeRaw,
                sunriseTick,
                rawAnchors,
                syncIntervalTicks,
                pauseWorldClock,
                true,
                restoreOnDisable,
                preventSleepSkip,
                preventCommandSkip
        );
    }

    public static PluginConfig parse(
            boolean enabled,
            String timezoneRaw,
            List<String> worlds,
            String modeRaw,
            String sunriseTimeRaw,
            int sunriseTick,
            List<? extends Map<?, ?>> rawAnchors,
            long syncIntervalTicks,
            boolean pauseWorldClock,
            boolean smoothClockRate,
            boolean restoreOnDisable,
            boolean preventSleepSkip,
            boolean preventCommandSkip
    ) {
        ZoneId zoneId = parseZoneId(timezoneRaw);
        MappingMode mode = MappingMode.parse(modeRaw);
        LocalTime sunriseTime = parseTime(sunriseTimeRaw, "sunrise-offset.sunrise-time");

        if (worlds == null || worlds.isEmpty()) {
            throw new IllegalArgumentException("worlds must contain at least one world name");
        }
        List<String> cleanedWorlds = new ArrayList<>();
        for (String world : worlds) {
            if (world == null || world.isBlank()) {
                throw new IllegalArgumentException("worlds must not contain blank world names");
            }
            cleanedWorlds.add(world.trim());
        }

        List<TimeAnchor> anchors = parseAnchors(rawAnchors, mode == MappingMode.ANCHORS);

        return new PluginConfig(
                enabled,
                zoneId,
                cleanedWorlds,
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

    public static ZoneId parseZoneId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("timezone must not be blank");
        }
        try {
            return ZoneId.of(raw.trim());
        } catch (DateTimeException e) {
            throw new IllegalArgumentException("Invalid timezone '" + raw + "': " + e.getMessage(), e);
        }
    }

    public static LocalTime parseTime(String raw, String fieldName) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException(fieldName + " must not be blank (expected HH:mm:ss)");
        }
        String trimmed = raw.trim();
        try {
            return LocalTime.parse(trimmed, TIME_HMS);
        } catch (DateTimeParseException ignored) {
            try {
                return LocalTime.parse(trimmed, TIME_HM);
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException(
                        "Invalid " + fieldName + " '" + raw + "' (expected HH:mm:ss or HH:mm)",
                        e
                );
            }
        }
    }

    public static LocalDateTime parsePreviewDateTime(String raw, LocalDateTime referenceNow) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Preview time must not be blank");
        }
        String trimmed = raw.trim();
        if (trimmed.contains("T")) {
            try {
                return LocalDateTime.parse(trimmed);
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException(
                        "Invalid preview datetime '" + raw + "' (expected YYYY-MM-DDTHH:mm:ss or HH:mm:ss)",
                        e
                );
            }
        }
        LocalTime time = parseTime(trimmed, "preview time");
        return LocalDateTime.of(referenceNow.toLocalDate(), time);
    }

    public static List<TimeAnchor> parseAnchors(List<? extends Map<?, ?>> rawAnchors, boolean required) {
        if (rawAnchors == null || rawAnchors.isEmpty()) {
            if (required) {
                throw new IllegalArgumentException("anchors must contain at least 2 entries when mode is 'anchors'");
            }
            return List.of();
        }
        if (rawAnchors.size() < 2) {
            throw new IllegalArgumentException("anchors must contain at least 2 entries");
        }

        List<TimeAnchor> parsed = new ArrayList<>(rawAnchors.size());
        Set<Integer> seenSeconds = new HashSet<>();

        for (int i = 0; i < rawAnchors.size(); i++) {
            Map<?, ?> entry = rawAnchors.get(i);
            Object timeObj = entry.get("time");
            Object tickObj = entry.get("tick");

            if (!(timeObj instanceof String timeStr)) {
                throw new IllegalArgumentException("anchors[" + i + "].time must be a string (HH:mm:ss)");
            }
            int tick = parseTickValue(tickObj, "anchors[" + i + "].tick");
            LocalTime time = parseTime(timeStr, "anchors[" + i + "].time");

            if (!seenSeconds.add(time.toSecondOfDay())) {
                throw new IllegalArgumentException("Duplicate anchor time: " + timeStr);
            }
            parsed.add(new TimeAnchor(time, tick));
        }

        parsed.sort(Comparator.comparingDouble(TimeAnchor::secondsOfDay));
        validateAnchorProgression(parsed);
        return List.copyOf(parsed);
    }

    private static int parseTickValue(Object tickObj, String fieldName) {
        if (tickObj instanceof Integer i) {
            return i;
        }
        if (tickObj instanceof Number n) {
            double d = n.doubleValue();
            if (d != Math.rint(d)) {
                throw new IllegalArgumentException(fieldName + " must be an integer: " + tickObj);
            }
            return n.intValue();
        }
        if (tickObj instanceof String s) {
            try {
                return Integer.parseInt(s.trim());
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException(fieldName + " must be an integer: " + s, e);
            }
        }
        throw new IllegalArgumentException(fieldName + " must be an integer between 0 and 23999");
    }

    private static void validateAnchorProgression(List<TimeAnchor> sortedAnchors) {
        int totalForwardTicks = 0;
        for (int i = 0; i < sortedAnchors.size(); i++) {
            TimeAnchor current = sortedAnchors.get(i);
            TimeAnchor next = sortedAnchors.get((i + 1) % sortedAnchors.size());
            int delta = Math.floorMod(next.tick() - current.tick(), TimeAnchor.TICKS_PER_DAY);
            totalForwardTicks += delta;
        }
        if (totalForwardTicks != TimeAnchor.TICKS_PER_DAY) {
            throw new IllegalArgumentException(
                    "Anchor ticks must advance forward around exactly one 24,000-tick cycle (got sum "
                            + totalForwardTicks + ")"
            );
        }
    }
}
