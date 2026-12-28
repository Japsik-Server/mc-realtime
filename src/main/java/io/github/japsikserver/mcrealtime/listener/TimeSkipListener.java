package io.github.japsikserver.mcrealtime.listener;

import io.github.japsikserver.mcrealtime.config.PluginConfig;
import io.github.japsikserver.mcrealtime.time.RealtimeClockService;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.ClockTimeSkipEvent;
import org.bukkit.event.world.TimeSkipEvent;

public final class TimeSkipListener implements Listener {
    private final RealtimeClockService service;

    public TimeSkipListener(RealtimeClockService service) {
        this.service = service;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onTimeSkip(TimeSkipEvent event) {
        if (!service.isBlockingTimeSkip(event.getWorld())) {
            return;
        }
        PluginConfig config = service.config();
        ClockTimeSkipEvent.SkipReason reason = event.getSkipReason();

        if (reason == ClockTimeSkipEvent.SkipReason.NIGHT_SKIP && config.preventSleepSkip()) {
            event.setCancelled(true);
        } else if (reason == ClockTimeSkipEvent.SkipReason.COMMAND && config.preventCommandSkip()) {
            event.setCancelled(true);
        }
    }
}
