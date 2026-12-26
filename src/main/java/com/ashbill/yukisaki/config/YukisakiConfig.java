package com.ashbill.yukisaki.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;

public record YukisakiConfig(boolean railwayDataProtection, String railwayTempArchive, Sponsorship sponsorship,
                               boolean meituan, boolean tabPerformance, GameMenu gameMenu, String maintenanceReason) {
    private static final String MAIN_FILE = "yukisaki.json";

    public record GameMenu(int probeIntervalMs, int probeTimeoutMs, int inactiveTimeoutMs) {
        public static final GameMenu DEFAULT = new GameMenu(1000, 5000, 2500);
    }

    public record Sponsorship(boolean enabled, boolean secondary, Path ranksFile, String ranksSource) {
        private static final Sponsorship OFF = new Sponsorship(false, false, null, null);

        private static Sponsorship parse(JsonElement value) throws IOException {
            if (value == null || value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean())
                return YukisakiConfig.enabled(value) ? new Sponsorship(true, false, null, null) : OFF;
            if (!value.isJsonObject()) throw new IOException("Invalid playerSponsorship");
            var object = value.getAsJsonObject();
            var mode = object.get("mode");
            if (mode == null || !mode.isJsonPrimitive()) throw new IOException("Missing sponsorship mode");
            String role = mode.getAsString();
            if (role.equals("disabled")) return OFF;
            if (!role.equals("primary") && !role.equals("secondary")) throw new IOException("Unknown sponsorship mode");
            var file = object.get("ranksFile");
            if (file == null || !file.isJsonPrimitive() || !file.getAsJsonPrimitive().isString()
                    || !Path.of(file.getAsString()).isAbsolute())
                throw new IOException("Expected absolute sponsorship ranksFile");
            var source = object.get("ranksSource");
            if (source == null || !source.isJsonPrimitive() || !source.getAsJsonPrimitive().isString()
                    || !Endpoints.validId(source.getAsString()))
                throw new IOException("Expected sponsorship ranksSource");
            return new Sponsorship(true, role.equals("secondary"), Path.of(file.getAsString()), source.getAsString());
        }
    }

    public static final YukisakiConfig DEFAULT = new YukisakiConfig(false, null, Sponsorship.OFF, false, false, GameMenu.DEFAULT, "");

    private static int milliseconds(com.google.gson.JsonObject object, String key, int fallback) {
        JsonElement value = object.get(key);
        if (value == null) return fallback;
        try {
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
                int parsed = value.getAsBigDecimal().intValueExact();
                if (parsed > 0) return parsed;
            }
        } catch (ArithmeticException | NumberFormatException ignored) {}
        com.mojang.logging.LogUtils.getLogger().warn("Ignoring invalid gameMenu.{}; using {} ms", key, fallback);
        return fallback;
    }

    private static GameMenu gameMenu(JsonElement element) {
        if (element == null) return GameMenu.DEFAULT;
        if (!element.isJsonObject()) {
            com.mojang.logging.LogUtils.getLogger().warn("Ignoring non-object gameMenu configuration");
            return GameMenu.DEFAULT;
        }
        var object = element.getAsJsonObject();
        return new GameMenu(milliseconds(object, "probeIntervalMs", GameMenu.DEFAULT.probeIntervalMs()),
                milliseconds(object, "probeTimeoutMs", GameMenu.DEFAULT.probeTimeoutMs()),
                milliseconds(object, "inactiveTimeoutMs", GameMenu.DEFAULT.inactiveTimeoutMs()));
    }

    public static Path mainFile(Path configDirectory) {
        return file(configDirectory, MAIN_FILE);
    }

    /** Select each configuration independently, so existing single-file installations still work. */
    public static Path file(Path configDirectory, String filename) {
        Path selected = setting(configDirectory, filename);
        Path single = configDirectory.resolve("trainresync.json");
        return Files.notExists(selected) && !Files.notExists(single) ? single : selected;
    }

    /** Prefer a new file, otherwise keep using the matching installation's existing settings. */
    public static Path setting(Path configDirectory, String filename) {
        Path current = configDirectory.resolve("yukisaki").resolve(filename);
        if (!Files.notExists(current)) return current;
        String oldName = filename.equals(MAIN_FILE) ? "trainresync.json" : filename;
        Path legacy = configDirectory.resolve("trainresync").resolve(oldName);
        return Files.notExists(legacy) ? current : legacy;
    }

    private static boolean enabled(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isBoolean() && value.getAsBoolean();
    }

    public static YukisakiConfig load(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path)) {
            JsonElement root = JsonParser.parseReader(reader);
            if (!root.isJsonObject()) throw new IOException("Expected a JSON object: " + path);
            var settings = root.getAsJsonObject();
            JsonElement option = settings.get("railwayDataProtection");
            if (option != null && (!option.isJsonPrimitive() || !option.getAsJsonPrimitive().isBoolean())) {
                com.mojang.logging.LogUtils.getLogger().warn("Ignoring non-boolean railwayDataProtection in {}", path);
                option = null;
            }
            JsonElement archive = settings.get("railwayTempArchive");
            JsonElement reason = settings.get("maintenanceReason");
            return new YukisakiConfig(option != null && option.getAsBoolean(),
                    archive != null && archive.isJsonPrimitive() && archive.getAsJsonPrimitive().isString()
                            ? archive.getAsString() : null,
                    Sponsorship.parse(settings.get("playerSponsorship")), enabled(settings.get("meituan")),
                    enabled(settings.get("tabPerformance")), gameMenu(settings.get("gameMenu")),
                    reason != null && reason.isJsonPrimitive() && reason.getAsJsonPrimitive().isString()
                            ? reason.getAsString().strip() : "");
        } catch (NoSuchFileException missing) {
            return DEFAULT;
        } catch (com.google.gson.JsonParseException invalid) {
            throw new IOException("Invalid Yukisaki configuration: " + path, invalid);
        }
    }
}
