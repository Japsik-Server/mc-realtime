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
        syncNow();
        syncTask = Bukkit.getScheduler().runTaskTimer(
                plugin,
                this::syncNow,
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
            syncNow();
        }
    }

    public void clearPreview() {
        this.previewBaseReal = null;
        this.previewBaseVirtual = null;
        if (config.enabled()) {
            syncNow();
        }
    }

    public int syncNow() {
        if (!config.enabled()) {
            return 0;
        }
        ZonedDateTime now = currentDateTime();
        int targetDayTick = TimeCalculator.computeDayTick(now, config);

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

            ensureWorldGuard(world, clock);
            long currentFullTime = world.getFullTime(clock);
            int currentDayTick = (int) Math.floorMod(currentFullTime, (long) TimeCalculator.TICKS_PER_DAY);
            if (currentDayTick == targetDayTick) {
                continue;
            }
            long nextFullTime = TimeCalculator.resolveNextFullTime(currentFullTime, targetDayTick);
            world.setFullTime(clock, nextFullTime);
        }
        return targetDayTick;
    }

    private void applyWorldGuards() {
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

            ensureWorldGuard(world, clock);
        }
    }

    private void ensureWorldGuard(World world, WorldClock clock) {
        if (!savedStates.containsKey(world.getUID())) {
            savedStates.put(world.getUID(), new SavedWorldState(
                    world.getGameRuleValue(GameRules.ADVANCE_TIME),
                    world.isClockPaused(clock)
            ));
            world.setGameRule(GameRules.ADVANCE_TIME, false);
            if (config.pauseWorldClock()) {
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
            if (clock != null && state.clockPaused() != null) {
                world.setClockPaused(clock, state.clockPaused());
            }
        }
        savedStates.clear();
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

    private record SavedWorldState(Boolean advanceTime, Boolean clockPaused) {
    }
}
