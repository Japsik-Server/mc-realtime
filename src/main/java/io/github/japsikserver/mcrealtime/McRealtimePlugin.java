package io.github.japsikserver.mcrealtime;

import io.github.japsikserver.mcrealtime.command.RealtimeCommand;
import io.github.japsikserver.mcrealtime.config.ConfigLoader;
import io.github.japsikserver.mcrealtime.config.PluginConfig;
import io.github.japsikserver.mcrealtime.listener.TimeSkipListener;
import io.github.japsikserver.mcrealtime.time.RealtimeClockService;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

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

        PluginCommand command = getCommand("realtime");
        if (command != null) {
            RealtimeCommand executor = new RealtimeCommand(this, clockService);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        } else {
            getLogger().warning("Command 'realtime' is missing from plugin.yml.");
        }

        clockService.start();
        getLogger().info(
                "mc-realtime enabled (active=" + config.enabled()
                        + ", timezone=" + config.zoneId()
                        + ", mode=" + config.mode().configKey()
                        + ", sunrise=" + config.sunriseTime() + " -> " + config.sunriseTick() + " tick)"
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
