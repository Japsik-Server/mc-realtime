package io.github.japsikserver.mcrealtime.config;

import java.util.Locale;

public enum MappingMode {
    SUNRISE_OFFSET("sunrise-offset"),
    ANCHORS("anchors");

    private final String configKey;

    MappingMode(String configKey) {
        this.configKey = configKey;
    }

    public String configKey() {
        return configKey;
    }

    public static MappingMode parse(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("mode must not be blank (expected 'sunrise-offset' or 'anchors')");
        }
        String normalized = raw.trim().toLowerCase(Locale.ROOT);
        for (MappingMode mode : values()) {
            if (mode.configKey.equals(normalized)) {
                return mode;
            }
        }
        throw new IllegalArgumentException("Unknown mode '" + raw + "' (expected 'sunrise-offset' or 'anchors')");
    }
}
