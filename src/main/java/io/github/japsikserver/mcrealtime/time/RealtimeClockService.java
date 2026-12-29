package io.github.japsikserver.mcrealtime.time;

import io.github.japsikserver.mcrealtime.config.PluginConfig;
import io.papermc.paper.world.WorldClock;
import org.bukkit.Bukkit;
import org.bukkit.GameRules;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZonedDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class RealtimeClockService {
    private static final int DRIFT_THRESHOLD_TICKS = 2;
    private static final float RATE_EPSILON = 0.0001F;

    private final JavaPlugin plugin;
    private final Clock systemClock;

    private PluginConfig config;
    private BukkitTask syncTask;
    private final Map<UUID, SavedWorldState> savedStates = new HashMap<>();
    private final Set<UUID> warnedClocklessWorlds = new HashSet<>();

    private Instant previewBaseReal;
    private LocalDateTime previewBaseVirtual;

    public RealtimeClockService(JavaPlugin plugin, PluginConfig initialConfig) {
        this(plugin, initialConfig, Clock.systemUTC());
    }

    public RealtimeClockService(JavaPlugin plugin, PluginConfig initialConfig, Clock systemClock) {
        this.plugin = plugin;
        this.config = initialConfig;
        this.systemClock = systemClock;
    }

    public PluginConfig config() {
        return config;
    }

    public boolean isEnabled() {
        return config.enabled();
    }

    public boolean isPreviewActive() {
        return previewBaseReal != null && previewBaseVirtual != null;
    }

    public boolean isManagedWorld(World world) {
        return world != null && config.worlds().contains(world.getName());
    }

    public boolean isBlockingTimeSkip(World world) {
        return config.enabled() && isManagedWorld(world);
    }

    public ZonedDateTime currentDateTime() {
        if (isPreviewActive()) {
            Duration elapsed = Duration.between(previewBaseReal, systemClock.instant());
            return previewBaseVirtual.plus(elapsed).atZone(config.zoneId());
        }
        return ZonedDateTime.ofInstant(systemClock.instant(), config.zoneId());
    }

    public void start() {
        stopTask();
        if (!config.enabled()) {
            restoreWorlds();
            return;
        }
        applyWorldGuards();
        syncNow(true);
        syncTask = Bukkit.getScheduler().runTaskTimer(
                plugin,
                () -> syncNow(false),
                config.syncIntervalTicks(),
                config.syncIntervalTicks()
        );
    }

    public void shutdown() {
        stopTask();
        if (config.restoreOnDisable()) {
            restoreWorlds();
        } else {
            savedStates.clear();
        }
    }

    public void applyConfig(PluginConfig newConfig) {
        stopTask();
        restoreWorlds();
        warnedClocklessWorlds.clear();
        this.config = newConfig;
        start();
    }

    public void setPreview(LocalDateTime virtualDateTime) {
        this.previewBaseReal = systemClock.instant();
        this.previewBaseVirtual = virtualDateTime;
        if (config.enabled()) {
            syncNow(true);
        }
    }

    public void clearPreview() {
        this.previewBaseReal = null;
        this.previewBaseVirtual = null;
        if (config.enabled()) {
            syncNow(true);
        }
    }

    public int syncNow() {
        return syncNow(false);
    }

    public int syncNow(boolean force) {
        if (!config.enabled()) {
            return 0;
        }
        ZonedDateTime now = currentDateTime();
        int targetDayTick = TimeCalculator.computeDayTick(now, config);
        float targetRate = TimeCalculator.computeClockRate(now, config);
        boolean useSmoothRate = config.smoothClockRate() && !config.pauseWorldClock() && Float.isFinite(targetRate) && targetRate > 0.0F;

        for (String worldName : config.worlds()) {
            World world = Bukkit.getWorld(worldName);
            if (world == null) {
                continue;
            }
            WorldClock clock = world.getDefaultClock();
            if (clock == null) {
                warnOnceClockless(world);
                continue;
            }

            ensureWorldSnapshot(world, clock);
            applyClockMode(world, clock, useSmoothRate, targetRate);

            long currentFullTime = world.getFullTime(clock);
            int currentDayTick = (int) Math.floorMod(currentFullTime, (long) TimeCalculator.TICKS_PER_DAY);
            int drift = Math.abs(circularDelta(currentDayTick, targetDayTick));

            boolean shouldSyncTime = force || (useSmoothRate ? drift > DRIFT_THRESHOLD_TICKS : drift > 0);
            if (!shouldSyncTime) {
                continue;
            }
            long nextFullTime = TimeCalculator.resolveNextFullTime(currentFullTime, targetDayTick);
            world.setFullTime(clock, nextFullTime);
        }
        return targetDayTick;
    }

    private void applyWorldGuards() {
        ZonedDateTime now = currentDateTime();
        float targetRate = TimeCalculator.computeClockRate(now, config);
        boolean useSmoothRate = config.smoothClockRate() && !config.pauseWorldClock() && Float.isFinite(targetRate) && targetRate > 0.0F;

        for (String worldName : config.worlds()) {
            World world = Bukkit.getWorld(worldName);
            if (world == null) {
                plugin.getLogger().warning("Configured world '" + worldName + "' is not currently loaded.");
                continue;
            }
            WorldClock clock = world.getDefaultClock();
            if (clock == null) {
                warnOnceClockless(world);
                continue;
            }

            ensureWorldSnapshot(world, clock);
            applyClockMode(world, clock, useSmoothRate, targetRate);
        }
    }

    private void ensureWorldSnapshot(World world, WorldClock clock) {
        savedStates.computeIfAbsent(world.getUID(), ignored -> new SavedWorldState(
                world.getGameRuleValue(GameRules.ADVANCE_TIME),
                world.isClockPaused(clock),
                world.getClockRate(clock)
        ));
    }

    private void applyClockMode(World world, WorldClock clock, boolean useSmoothRate, float targetRate) {
        Boolean advanceTime = world.getGameRuleValue(GameRules.ADVANCE_TIME);
        if (useSmoothRate) {
            if (!Boolean.TRUE.equals(advanceTime)) {
                world.setGameRule(GameRules.ADVANCE_TIME, true);
            }
            if (world.isClockPaused(clock)) {
                world.setClockPaused(clock, false);
            }
            if (Math.abs(world.getClockRate(clock) - targetRate) > RATE_EPSILON) {
                world.setClockRate(clock, targetRate);
            }
        } else {
            if (!Boolean.FALSE.equals(advanceTime)) {
                world.setGameRule(GameRules.ADVANCE_TIME, false);
            }
            if (config.pauseWorldClock() && !world.isClockPaused(clock)) {
                world.setClockPaused(clock, true);
            }
        }
    }

    private void restoreWorlds() {
        for (Map.Entry<UUID, SavedWorldState> entry : savedStates.entrySet()) {
            World world = Bukkit.getWorld(entry.getKey());
            if (world == null) {
                continue;
            }
            SavedWorldState state = entry.getValue();
            if (state.advanceTime() != null) {
                world.setGameRule(GameRules.ADVANCE_TIME, state.advanceTime());
            }
            WorldClock clock = world.getDefaultClock();
            if (clock != null) {
                if (state.clockPaused() != null) {
                    world.setClockPaused(clock, state.clockPaused());
                }
                if (state.clockRate() != null && Float.isFinite(state.clockRate()) && state.clockRate() > 0.0F) {
                    world.setClockRate(clock, state.clockRate());
                }
            }
        }
        savedStates.clear();
    }

    private static int circularDelta(int currentDayTick, int targetDayTick) {
        int delta = targetDayTick - currentDayTick;
        if (delta < -TimeCalculator.HALF_DAY_TICKS) {
            delta += TimeCalculator.TICKS_PER_DAY;
        } else if (delta > TimeCalculator.HALF_DAY_TICKS) {
            delta -= TimeCalculator.TICKS_PER_DAY;
        }
        return delta;
    }

    private void stopTask() {
        if (syncTask != null) {
            syncTask.cancel();
            syncTask = null;
        }
    }

    private void warnOnceClockless(World world) {
        if (warnedClocklessWorlds.add(world.getUID())) {
            plugin.getLogger().warning(
                    "World '" + world.getName() + "' has no default WorldClock and will be skipped."
            );
        }
    }

    private record SavedWorldState(Boolean advanceTime, Boolean clockPaused, Float clockRate) {
    }
}
