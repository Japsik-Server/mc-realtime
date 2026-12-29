package io.github.japsikserver.mcrealtime.command;

import com.mojang.brigadier.Command;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import com.mojang.brigadier.tree.LiteralCommandNode;
import io.github.japsikserver.mcrealtime.McRealtimePlugin;
import io.github.japsikserver.mcrealtime.config.ConfigLoader;
import io.github.japsikserver.mcrealtime.config.MappingMode;
import io.github.japsikserver.mcrealtime.config.PluginConfig;
import io.github.japsikserver.mcrealtime.config.TimeAnchor;
import io.github.japsikserver.mcrealtime.time.RealtimeClockService;
import io.github.japsikserver.mcrealtime.time.TimeCalculator;
import io.papermc.paper.command.brigadier.CommandSourceStack;
import io.papermc.paper.command.brigadier.Commands;
import io.papermc.paper.world.WorldClock;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.GameRules;
import org.bukkit.World;
import org.bukkit.command.CommandSender;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

public final class RealtimeCommand {
    public static final String PERMISSION = "mcrealtime.admin";

    private static final DateTimeFormatter DISPLAY_DT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DISPLAY_TIME = DateTimeFormatter.ofPattern("HH:mm:ss");

    private final McRealtimePlugin plugin;
    private final RealtimeClockService service;

    public RealtimeCommand(McRealtimePlugin plugin, RealtimeClockService service) {
        this.plugin = plugin;
        this.service = service;
    }

    public LiteralCommandNode<CommandSourceStack> buildNode() {
        return Commands.literal("realtime")
                .requires(Commands.restricted(source -> source.getSender().hasPermission(PERMISSION)))
                .executes(ctx -> {
                    handleStatus(ctx.getSource().getSender());
                    return Command.SINGLE_SUCCESS;
                })
                .then(Commands.literal("status").executes(ctx -> {
                    handleStatus(ctx.getSource().getSender());
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("on").executes(ctx -> handleSetEnabled(ctx.getSource().getSender(), true)))
                .then(Commands.literal("enable").executes(ctx -> handleSetEnabled(ctx.getSource().getSender(), true)))
                .then(Commands.literal("resume").executes(ctx -> handleSetEnabled(ctx.getSource().getSender(), true)))
                .then(Commands.literal("off").executes(ctx -> handleSetEnabled(ctx.getSource().getSender(), false)))
                .then(Commands.literal("disable").executes(ctx -> handleSetEnabled(ctx.getSource().getSender(), false)))
                .then(Commands.literal("pause").executes(ctx -> handleSetEnabled(ctx.getSource().getSender(), false)))
                .then(Commands.literal("toggle").executes(ctx -> handleSetEnabled(ctx.getSource().getSender(), !service.isEnabled())))
                .then(Commands.literal("reload").executes(ctx -> {
                    handleReload(ctx.getSource().getSender());
                    return Command.SINGLE_SUCCESS;
                }))
                .then(Commands.literal("preview")
                        .executes(ctx -> {
                            ctx.getSource().getSender().sendMessage(Component.text(
                                    "사용법: /realtime preview <HH:mm:ss | YYYY-MM-DDTHH:mm:ss | off>",
                                    NamedTextColor.YELLOW
                            ));
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.argument("time", StringArgumentType.greedyString())
                                .suggests(fixedSuggestions(List.of(
                                        "off",
                                        "2027-01-01T07:35:00",
                                        "2027-01-01T07:39:00",
                                        "07:35:00",
                                        "12:00:00",
                                        "00:00:00"
                                )))
                                .executes(ctx -> {
                                    String raw = StringArgumentType.getString(ctx, "time").trim();
                                    handlePreview(ctx.getSource().getSender(), raw);
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("set-sunrise")
                        .executes(ctx -> {
                            ctx.getSource().getSender().sendMessage(Component.text(
                                    "사용법: /realtime set-sunrise <HH:mm:ss>",
                                    NamedTextColor.YELLOW
                            ));
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.argument("time", StringArgumentType.greedyString())
                                .suggests(fixedSuggestions(List.of("07:39:00", "07:47:00", "06:00:00")))
                                .executes(ctx -> {
                                    String raw = StringArgumentType.getString(ctx, "time").trim();
                                    handleSetSunrise(ctx.getSource().getSender(), raw);
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("set-sunrise-tick")
                        .executes(ctx -> {
                            ctx.getSource().getSender().sendMessage(Component.text(
                                    "사용법: /realtime set-sunrise-tick <0-23999>",
                                    NamedTextColor.YELLOW
                            ));
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.argument("tick", IntegerArgumentType.integer(0, TimeAnchor.TICKS_PER_DAY - 1))
                                .suggests(fixedSuggestions(List.of("23100", "23000", "23200", "0")))
                                .executes(ctx -> {
                                    int tick = IntegerArgumentType.getInteger(ctx, "tick");
                                    handleSetSunriseTick(ctx.getSource().getSender(), tick);
                                    return Command.SINGLE_SUCCESS;
                                })))
                .then(Commands.literal("set-timezone")
                        .executes(ctx -> {
                            ctx.getSource().getSender().sendMessage(Component.text(
                                    "사용법: /realtime set-timezone <ZoneId>",
                                    NamedTextColor.YELLOW
                            ));
                            return Command.SINGLE_SUCCESS;
                        })
                        .then(Commands.argument("timezone", StringArgumentType.greedyString())
                                .suggests(fixedSuggestions(List.of("Asia/Seoul", "Asia/Tokyo", "UTC", "+09:00")))
                                .executes(ctx -> {
                                    String raw = StringArgumentType.getString(ctx, "timezone").trim();
                                    handleSetTimezone(ctx.getSource().getSender(), raw);
                                    return Command.SINGLE_SUCCESS;
                                })))
                .build();
    }

    private void handleStatus(CommandSender sender) {
        PluginConfig config = service.config();
        ZonedDateTime now = service.currentDateTime();
        int targetTick = TimeCalculator.computeDayTick(now, config);
        Duration untilSunrise = TimeCalculator.durationUntilTick(now, config, config.sunriseTick());

        sender.sendMessage(Component.text("=== mc-realtime 상태 ===", NamedTextColor.GOLD));
        sender.sendMessage(Component.text("활성화: ", NamedTextColor.GRAY)
                .append(config.enabled()
                        ? Component.text("ON (리얼타임 동기화 중)", NamedTextColor.GREEN)
                        : Component.text("OFF (/time 및 수면 허용)", NamedTextColor.YELLOW)));
        sender.sendMessage(Component.text("기준 시각: ", NamedTextColor.GRAY)
                .append(Component.text(now.format(DISPLAY_DT) + " (" + config.zoneId() + ")", NamedTextColor.WHITE))
                .append(service.isPreviewActive()
                        ? Component.text(" [PREVIEW]", NamedTextColor.AQUA)
                        : Component.empty()));
        sender.sendMessage(Component.text("매핑 모드: ", NamedTextColor.GRAY)
                .append(Component.text(config.mode().configKey(), NamedTextColor.WHITE)));

        if (config.mode() == MappingMode.SUNRISE_OFFSET) {
            sender.sendMessage(Component.text("일출 설정: ", NamedTextColor.GRAY)
                    .append(Component.text(config.sunriseTime().format(DISPLAY_TIME) + " → " + config.sunriseTick() + " tick", NamedTextColor.WHITE)));
        } else {
            sender.sendMessage(Component.text("앵커 개수: ", NamedTextColor.GRAY)
                    .append(Component.text(config.anchors().size() + "개 (목표 일출 기준 틱: " + config.sunriseTick() + ")", NamedTextColor.WHITE)));
        }

        sender.sendMessage(Component.text("목표 틱: ", NamedTextColor.GRAY)
                .append(Component.text(String.valueOf(targetTick), NamedTextColor.WHITE))
                .append(Component.text(" | 다음 일출까지: ", NamedTextColor.GRAY))
                .append(Component.text(formatDuration(untilSunrise), NamedTextColor.LIGHT_PURPLE)));

        for (String worldName : config.worlds()) {
            World world = Bukkit.getWorld(worldName);
            if (world == null) {
                sender.sendMessage(Component.text("  - " + worldName + ": 미로드", NamedTextColor.DARK_GRAY));
                continue;
            }
            WorldClock clock = world.getDefaultClock();
            if (clock == null) {
                sender.sendMessage(Component.text("  - " + worldName + ": WorldClock 없음 (건너뜀)", NamedTextColor.RED));
                continue;
            }
            long fullTime = world.getFullTime(clock);
            long dayTick = Math.floorMod(fullTime, (long) TimeCalculator.TICKS_PER_DAY);
            Boolean advanceTime = world.getGameRuleValue(GameRules.ADVANCE_TIME);
            float rate = world.getClockRate(clock);
            boolean paused = world.isClockPaused(clock);
            sender.sendMessage(Component.text(
                    String.format(
                            Locale.ROOT,
                            "  - %s: %d tick (day %d, advance=%s, paused=%s, rate=%.5f)",
                            worldName,
                            dayTick,
                            Math.floorDiv(fullTime, (long) TimeCalculator.TICKS_PER_DAY),
                            advanceTime,
                            paused,
                            rate
                    ),
                    NamedTextColor.GRAY
            ));
        }
    }

    private int handleSetEnabled(CommandSender sender, boolean enabled) {
        if (service.isEnabled() == enabled) {
            sender.sendMessage(Component.text(
                    enabled ? "리얼타임 동기화가 이미 켜져 있습니다." : "리얼타임 동기화가 이미 꺼져 있습니다.",
                    NamedTextColor.YELLOW
            ));
            return Command.SINGLE_SUCCESS;
        }
        PluginConfig updated = service.config().withEnabled(enabled);
        plugin.getConfig().set("enabled", enabled);
        plugin.saveConfig();
        service.applyConfig(updated);

        if (enabled) {
            sender.sendMessage(Component.text("리얼타임 동기화를 켰습니다. 현재 시각에 맞춰 시간을 동기화합니다.", NamedTextColor.GREEN));
        } else {
            sender.sendMessage(Component.text("리얼타임 동기화를 껐습니다. 이제 /time 명령어와 침대 수면을 자유롭게 사용할 수 있습니다.", NamedTextColor.YELLOW));
        }
        return Command.SINGLE_SUCCESS;
    }

    private void handleReload(CommandSender sender) {
        try {
            plugin.reloadConfig();
            PluginConfig loaded = ConfigLoader.load(plugin.getConfig());
            service.applyConfig(loaded);
            sender.sendMessage(Component.text(
                    "config.yml을 다시 불러왔습니다. (enabled=" + loaded.enabled() + ", mode=" + loaded.mode().configKey() + ")",
                    NamedTextColor.GREEN
            ));
        } catch (IllegalArgumentException e) {
            sender.sendMessage(Component.text("설정 로드 실패 (기존 설정 유지): " + e.getMessage(), NamedTextColor.RED));
        }
    }

    private void handlePreview(CommandSender sender, String arg) {
        if (arg.equalsIgnoreCase("off") || arg.equalsIgnoreCase("reset") || arg.equalsIgnoreCase("stop")) {
            service.clearPreview();
            sender.sendMessage(Component.text("프리뷰 모드를 종료하고 실제 시각으로 복귀했습니다.", NamedTextColor.GREEN));
            return;
        }
        try {
            LocalDateTime virtual = ConfigLoader.parsePreviewDateTime(arg, service.currentDateTime().toLocalDateTime());
            service.setPreview(virtual);
            sender.sendMessage(Component.text(
                    "프리뷰 시각을 " + virtual.format(DISPLAY_DT) + " (" + service.config().zoneId() + ") 으로 설정했습니다.",
                    NamedTextColor.AQUA
            ));
            if (!service.isEnabled()) {
                sender.sendMessage(Component.text("참고: 현재 리얼타임이 꺼져 있어 /realtime on 실행 시 반영됩니다.", NamedTextColor.YELLOW));
            }
        } catch (IllegalArgumentException e) {
            sender.sendMessage(Component.text("잘못된 시각 형식입니다: " + e.getMessage(), NamedTextColor.RED));
        }
    }

    private void handleSetSunrise(CommandSender sender, String raw) {
        try {
            LocalTime sunriseTime = ConfigLoader.parseTime(raw, "sunrise-offset.sunrise-time");
            String formatted = sunriseTime.format(DISPLAY_TIME);
            PluginConfig updated = service.config().withSunriseTime(sunriseTime);
            plugin.getConfig().set("sunrise-offset.sunrise-time", formatted);
            plugin.saveConfig();
            service.applyConfig(updated);

            sender.sendMessage(Component.text("일출 시각을 " + formatted + " 으로 변경하고 저장했습니다.", NamedTextColor.GREEN));
            if (updated.mode() == MappingMode.ANCHORS) {
                sender.sendMessage(Component.text(
                        "참고: 현재 모드가 'anchors'이므로 실제 반영은 config.yml의 anchors 목록을 수정 후 /realtime reload 해주세요.",
                        NamedTextColor.YELLOW
                ));
            }
        } catch (IllegalArgumentException e) {
            sender.sendMessage(Component.text("일출 시각 변경 실패: " + e.getMessage(), NamedTextColor.RED));
        }
    }

    private void handleSetSunriseTick(CommandSender sender, int tick) {
        PluginConfig updated = service.config().withSunriseTick(tick);
        plugin.getConfig().set("sunrise-offset.sunrise-tick", tick);
        plugin.saveConfig();
        service.applyConfig(updated);

        sender.sendMessage(Component.text("일출 기준 틱을 " + tick + " 으로 변경하고 저장했습니다.", NamedTextColor.GREEN));
    }

    private void handleSetTimezone(CommandSender sender, String raw) {
        try {
            ZoneId zoneId = ConfigLoader.parseZoneId(raw);
            PluginConfig updated = service.config().withZoneId(zoneId);
            plugin.getConfig().set("timezone", zoneId.getId());
            plugin.saveConfig();
            service.applyConfig(updated);

            sender.sendMessage(Component.text("기준 시간대를 " + zoneId + " 으로 변경하고 저장했습니다.", NamedTextColor.GREEN));
        } catch (IllegalArgumentException e) {
            sender.sendMessage(Component.text("시간대 변경 실패: " + e.getMessage(), NamedTextColor.RED));
        }
    }

    private static SuggestionProvider<CommandSourceStack> fixedSuggestions(List<String> values) {
        return (ctx, builder) -> {
            String remaining = builder.getRemainingLowerCase();
            for (String value : values) {
                if (value.toLowerCase(Locale.ROOT).startsWith(remaining)) {
                    builder.suggest(value);
                }
            }
            return builder.buildFuture();
        };
    }

    private static String formatDuration(Duration duration) {
        long totalSeconds = Math.max(0L, duration.getSeconds());
        long hours = totalSeconds / 3600L;
        long minutes = (totalSeconds % 3600L) / 60L;
        long seconds = totalSeconds % 60L;
        return String.format("%d시간 %02d분 %02d초", hours, minutes, seconds);
    }
}
