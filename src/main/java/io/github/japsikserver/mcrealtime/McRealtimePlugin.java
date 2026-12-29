package io.github.japsikserver.mcrealtime;

import io.github.japsikserver.mcrealtime.command.RealtimeCommand;
import io.github.japsikserver.mcrealtime.config.ConfigLoader;
import io.github.japsikserver.mcrealtime.config.PluginConfig;
import io.github.japsikserver.mcrealtime.listener.TimeSkipListener;
import io.github.japsikserver.mcrealtime.time.RealtimeClockService;
import io.papermc.paper.plugin.lifecycle.event.types.LifecycleEvents;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.List;

public final class McRealtimePlugin extends JavaPlugin {
    private RealtimeClockService clockService;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        PluginConfig config;
        try {
            config = ConfigLoader.load(getConfig());
        } catch (IllegalArgumentException e) {
            getLogger().severe("Failed to load config.yml: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        clockService = new RealtimeClockService(this, config);
        getServer().getPluginManager().registerEvents(new TimeSkipListener(clockService), this);

        RealtimeCommand command = new RealtimeCommand(this, clockService);
        getLifecycleManager().registerEventHandler(LifecycleEvents.COMMANDS, event ->
                event.registrar().register(
                        command.buildNode(),
                        "Manage real-time 24-hour sunrise synchronization",
                        List.of("rt")
                )
        );

        clockService.start();
        getLogger().info(
                "mc-realtime enabled (active=" + config.enabled()
                        + ", timezone=" + config.zoneId()
                        + ", mode=" + config.mode().configKey()
                        + ", sunrise=" + config.sunriseTime() + " -> " + config.sunriseTick() + " tick"
                        + ", smoothClockRate=" + config.smoothClockRate() + ")"
        );
    }

    @Override
    public void onDisable() {
        if (clockService != null) {
            clockService.shutdown();
            clockService = null;
        }
    }
}
