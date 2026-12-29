package io.github.japsikserver.mcrealtime.config;

import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ConfigLoaderTest {
    @Test
    void parsesValidSunriseOffsetAndSupportsImmutableUpdates() {
        PluginConfig config = ConfigLoader.parse(
                true,
                "Asia/Seoul",
                List.of("world"),
                "sunrise-offset",
                "07:39:00",
                23100,
                List.of(),
                20L,
                false,
                true,
                true,
                true
        );

        assertTrue(config.enabled());
        assertTrue(config.smoothClockRate());
        assertEquals(ZoneId.of("Asia/Seoul"), config.zoneId());
        assertEquals(MappingMode.SUNRISE_OFFSET, config.mode());
        assertEquals(LocalTime.of(7, 39, 0), config.sunriseTime());
        assertEquals(23100, config.sunriseTick());

        PluginConfig disabled = config.withEnabled(false);
        assertFalse(disabled.enabled());
        assertTrue(config.enabled());

        PluginConfig adjusted = config.withSunriseTime(LocalTime.of(7, 47, 0))
                .withSunriseTick(23000)
                .withZoneId(ZoneId.of("UTC"));
        assertEquals(LocalTime.of(7, 47, 0), adjusted.sunriseTime());
        assertEquals(23000, adjusted.sunriseTick());
        assertEquals(ZoneId.of("UTC"), adjusted.zoneId());
    }

    @Test
    void parsesAndSortsValidAnchors() {
        List<Map<String, Object>> anchors = List.of(
                Map.of("time", "12:35:00", "tick", 6000),
                Map.of("time", "00:00:00", "tick", 18000),
                Map.of("time", "17:23:00", "tick", 12000),
                Map.of("time", "07:47:00", "tick", 23100)
        );

        PluginConfig config = ConfigLoader.parse(
                true, "Asia/Seoul", List.of("world"), "anchors",
                "07:47:00", 23100, anchors, 20L, false, true, true, true
        );

        assertEquals(4, config.anchors().size());
        assertEquals(LocalTime.of(0, 0, 0), config.anchors().get(0).time());
        assertEquals(LocalTime.of(17, 23, 0), config.anchors().get(3).time());
    }

    @Test
    void rejectsInvalidConfigurations() {
        assertThrows(IllegalArgumentException.class, () -> ConfigLoader.parse(
                true, "Invalid/Zone", List.of("world"), "sunrise-offset",
                "07:39:00", 23100, List.of(), 20L, false, true, true, true
        ));

        assertThrows(IllegalArgumentException.class, () -> ConfigLoader.parse(
                true, "Asia/Seoul", List.of(), "sunrise-offset",
                "07:39:00", 23100, List.of(), 20L, false, true, true, true
        ));

        assertThrows(IllegalArgumentException.class, () -> ConfigLoader.parse(
                true, "Asia/Seoul", List.of("world"), "sunrise-offset",
                "25:99:00", 23100, List.of(), 20L, false, true, true, true
        ));

        assertThrows(IllegalArgumentException.class, () -> ConfigLoader.parse(
                true, "Asia/Seoul", List.of("world"), "sunrise-offset",
                "07:39:00", 24000, List.of(), 20L, false, true, true, true
        ));

        // Duplicate anchor times
        assertThrows(IllegalArgumentException.class, () -> ConfigLoader.parseAnchors(
                List.of(
                        Map.of("time", "07:00:00", "tick", 0),
                        Map.of("time", "07:00:00", "tick", 12000)
                ),
                true
        ));

        // Single anchor
        assertThrows(IllegalArgumentException.class, () -> ConfigLoader.parseAnchors(
                List.of(Map.of("time", "07:00:00", "tick", 0)),
                true
        ));

        // Backward/non-monotonic tick progression
        assertThrows(IllegalArgumentException.class, () -> ConfigLoader.parseAnchors(
                List.of(
                        Map.of("time", "00:00:00", "tick", 0),
                        Map.of("time", "06:00:00", "tick", 6000),
                        Map.of("time", "12:00:00", "tick", 3000)
                ),
                true
        ));
    }

    @Test
    void parsesPreviewDateTimeFormats() {
        LocalDateTime ref = LocalDateTime.of(2026, 12, 29, 1, 50, 0);
        assertEquals(
                LocalDateTime.of(2027, 1, 1, 7, 35, 0),
                ConfigLoader.parsePreviewDateTime("2027-01-01T07:35:00", ref)
        );
        assertEquals(
                LocalDateTime.of(2026, 12, 29, 7, 39, 0),
                ConfigLoader.parsePreviewDateTime("07:39:00", ref)
        );
        assertEquals(
                LocalDateTime.of(2026, 12, 29, 7, 39, 0),
                ConfigLoader.parsePreviewDateTime("07:39", ref)
        );
    }
}
