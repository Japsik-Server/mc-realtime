package io.github.japsikserver.mcrealtime.time;

import io.github.japsikserver.mcrealtime.config.MappingMode;
import io.github.japsikserver.mcrealtime.config.PluginConfig;
import io.github.japsikserver.mcrealtime.config.TimeAnchor;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class TimeCalculatorTest {
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private static PluginConfig sunriseOffsetConfig(String sunrise, int sunriseTick) {
        return new PluginConfig(
                true,
                KST,
                List.of("world"),
                MappingMode.SUNRISE_OFFSET,
                LocalTime.parse(sunrise),
                sunriseTick,
                List.of(),
                20L,
                false,
                true,
                true,
                true,
                true
        );
    }

    private static PluginConfig seoulWinterAnchorsConfig() {
        List<TimeAnchor> anchors = List.of(
                new TimeAnchor(LocalTime.of(0, 0, 0), 18000),
                new TimeAnchor(LocalTime.of(7, 47, 0), 23100),
                new TimeAnchor(LocalTime.of(12, 35, 0), 6000),
                new TimeAnchor(LocalTime.of(17, 23, 0), 12000)
        );
        return new PluginConfig(
                true,
                KST,
                List.of("world"),
                MappingMode.ANCHORS,
                LocalTime.of(7, 47, 0),
                23100,
                anchors,
                20L,
                false,
                true,
                true,
                true,
                true
        );
    }

    @Test
    void sunriseOffsetMatchesConfiguredTickExactly() {
        PluginConfig config = sunriseOffsetConfig("07:39:00", 23100);

        ZonedDateTime sunrise = ZonedDateTime.of(2027, 1, 1, 7, 39, 0, 0, KST);
        assertEquals(23100, TimeCalculator.computeDayTick(sunrise, config));
        assertEquals(5100, TimeCalculator.computeDayTick(sunrise.plusHours(6), config));
        assertEquals(11100, TimeCalculator.computeDayTick(sunrise.plusHours(12), config));
        assertEquals(17100, TimeCalculator.computeDayTick(sunrise.plusHours(18), config));
    }

    @Test
    void sunriseOffsetHandlesBeforeSunriseAndNewYearMidnight() {
        PluginConfig config = sunriseOffsetConfig("07:39:00", 23100);

        ZonedDateTime beforeMidnight = ZonedDateTime.of(2026, 12, 31, 23, 59, 59, 0, KST);
        ZonedDateTime atMidnight = ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, KST);

        int tickBefore = TimeCalculator.computeDayTick(beforeMidnight, config);
        int tickAfter = TimeCalculator.computeDayTick(atMidnight, config);

        // 1 second is ~0.277 MC ticks, so ticks remain identical or advance by 1
        long diff = Math.floorMod(tickAfter - tickBefore, 24000);
        assertEquals(true, diff == 0 || diff == 1);

        // 10 seconds before sunrise -> ~3 MC ticks behind 23100
        ZonedDateTime tenSecondsBefore = ZonedDateTime.of(2027, 1, 1, 7, 38, 50, 0, KST);
        assertEquals(23097, TimeCalculator.computeDayTick(tenSecondsBefore, config));
    }

    @Test
    void resolveNextFullTimeWrapsAcrossDayBoundarySmoothly() {
        assertEquals(24000L, TimeCalculator.resolveNextFullTime(23999L, 0));
        assertEquals(48005L, TimeCalculator.resolveNextFullTime(47995L, 5));
        assertEquals(23999L, TimeCalculator.resolveNextFullTime(24000L, 23999));
        assertEquals(0L, TimeCalculator.resolveNextFullTime(5L, 23990));

        // Ensure no 32-bit int overflow for very old worlds
        long hugeFullTime = 3_000_000_000L + 23999L;
        assertEquals(3_000_024_000L, TimeCalculator.resolveNextFullTime(hugeFullTime, 0));
    }

    @Test
    void anchorsModeMatchesKeypointsAndInterpolatesWrapAroundSegment() {
        PluginConfig config = seoulWinterAnchorsConfig();

        assertEquals(18000, TimeCalculator.computeDayTick(ZonedDateTime.of(2027, 1, 1, 0, 0, 0, 0, KST), config));
        assertEquals(23100, TimeCalculator.computeDayTick(ZonedDateTime.of(2027, 1, 1, 7, 47, 0, 0, KST), config));
        assertEquals(6000, TimeCalculator.computeDayTick(ZonedDateTime.of(2027, 1, 1, 12, 35, 0, 0, KST), config));
        assertEquals(12000, TimeCalculator.computeDayTick(ZonedDateTime.of(2027, 1, 1, 17, 23, 0, 0, KST), config));

        // Midpoint between 12:35 (6000) and 17:23 (12000) is 14:59 (9000)
        assertEquals(9000, TimeCalculator.computeDayTick(ZonedDateTime.of(2027, 1, 1, 14, 59, 0, 0, KST), config));

        // Midpoint between 17:23 (12000) and 00:00 (18000) is 20:41:30 (15000)
        assertEquals(15000, TimeCalculator.computeDayTick(ZonedDateTime.of(2027, 1, 1, 20, 41, 30, 0, KST), config));
    }

    @Test
    void durationUntilSunriseWorksForBothModes() {
        PluginConfig offset = sunriseOffsetConfig("07:39:00", 23100);
        ZonedDateTime before = ZonedDateTime.of(2027, 1, 1, 7, 35, 0, 0, KST);
        assertEquals(Duration.ofMinutes(4), TimeCalculator.durationUntilTick(before, offset, 23100));

        ZonedDateTime after = ZonedDateTime.of(2027, 1, 1, 7, 40, 0, 0, KST);
        assertEquals(Duration.ofSeconds(86340), TimeCalculator.durationUntilTick(after, offset, 23100));

        PluginConfig anchors = seoulWinterAnchorsConfig();
        ZonedDateTime beforeAnchorSunrise = ZonedDateTime.of(2027, 1, 1, 7, 42, 0, 0, KST);
        assertEquals(Duration.ofMinutes(5), TimeCalculator.durationUntilTick(beforeAnchorSunrise, anchors, 23100));
    }

    @Test
    void computesClockRatesForUniformAndAnchorModes() {
        PluginConfig offset = sunriseOffsetConfig("07:39:00", 23100);
        ZonedDateTime now = ZonedDateTime.of(2027, 1, 1, 7, 35, 0, 0, KST);
        assertEquals(1.0F / 72.0F, TimeCalculator.computeClockRate(now, offset), 1e-6F);

        PluginConfig anchors = seoulWinterAnchorsConfig();
        // 12:35 (6000) -> 17:23 (12000): 6000 ticks over 4h48m (17280s = 345600 server ticks)
        ZonedDateTime afternoon = ZonedDateTime.of(2027, 1, 1, 14, 0, 0, 0, KST);
        assertEquals(6000.0F / 345600.0F, TimeCalculator.computeClockRate(afternoon, anchors), 1e-6F);
    }
}
