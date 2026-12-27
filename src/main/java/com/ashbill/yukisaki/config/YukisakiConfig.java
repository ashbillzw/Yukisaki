package com.ashbill.yukisaki.config;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import java.io.IOException;
import java.io.Reader;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;

public record YukisakiConfig(boolean railwayDataProtection, String railwayTempArchive, Sponsorship sponsorship,
                               boolean meituan, boolean tabPerformance, GameMenu gameMenu, String maintenanceReason,
                               WelcomeLetters welcomeMail) {
    private static final String MAIN_FILE = "yukisaki.json";

    public record Attachment(String item, String book, BigDecimal count) {
        private boolean valid() {
            if (count == null) return false;
            int size = count.intValueExact();
            if (book != null) return item == null && !book.isBlank() && size == 1;
            return item != null && !item.isBlank() && size > 0 && size <= 64;
        }
    }

    public record Letter(String title, String sender, List<String> body, List<Attachment> attachments) {
        private static final Gson GSON = new Gson();

        private static Letter parse(JsonObject letters, String key) {
            try {
                var letter = GSON.fromJson(letters.get(key), Letter.class);
                if (letter != null && letter.title != null && !letter.title.isBlank()
                        && letter.sender != null && !letter.sender.isBlank()
                        && letter.body != null && !letter.body.isEmpty() && !letter.body.contains(null)
                        && letter.attachments != null && !letter.attachments.isEmpty()
                        && letter.attachments.stream().allMatch(a -> a != null && a.valid())) return letter;
            } catch (JsonParseException | ArithmeticException ignored) {}
            LogUtils.getLogger().warn("Missing or invalid welcomeMail.{}; delivery deferred", key);
            return null;
        }
    }

    public record WelcomeLetters(Letter newcomer, Letter returning) {
        private static final WelcomeLetters OFF = new WelcomeLetters(null, null);

        private static WelcomeLetters parse(JsonElement value, Sponsorship sponsorship) {
            if (sponsorship.secondary() || sponsorship.ranksFile() == null) return OFF;
            var letters = value != null && value.isJsonObject() ? value.getAsJsonObject() : new JsonObject();
            return new WelcomeLetters(Letter.parse(letters, "newcomer"), Letter.parse(letters, "returning"));
        }
    }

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

    public static final YukisakiConfig DEFAULT = new YukisakiConfig(false, null, Sponsorship.OFF,
            false, false, GameMenu.DEFAULT, "", WelcomeLetters.OFF);

    private static int milliseconds(JsonObject object, String key, int fallback) {
        JsonElement value = object.get(key);
        if (value == null) return fallback;
        try {
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isNumber()) {
                int parsed = value.getAsBigDecimal().intValueExact();
                if (parsed > 0) return parsed;
            }
        } catch (ArithmeticException | NumberFormatException ignored) {}
        LogUtils.getLogger().warn("Ignoring invalid gameMenu.{}; using {} ms", key, fallback);
        return fallback;
    }

    private static GameMenu gameMenu(JsonElement element) {
        if (element == null) return GameMenu.DEFAULT;
        if (!element.isJsonObject()) {
            LogUtils.getLogger().warn("Ignoring non-object gameMenu configuration");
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
                LogUtils.getLogger().warn("Ignoring non-boolean railwayDataProtection in {}", path);
                option = null;
            }
            JsonElement archive = settings.get("railwayTempArchive");
            JsonElement reason = settings.get("maintenanceReason");
            var sponsorship = Sponsorship.parse(settings.get("playerSponsorship"));
            return new YukisakiConfig(option != null && option.getAsBoolean(),
                    archive != null && archive.isJsonPrimitive() && archive.getAsJsonPrimitive().isString()
                            ? archive.getAsString() : null,
                    sponsorship, enabled(settings.get("meituan")),
                    enabled(settings.get("tabPerformance")), gameMenu(settings.get("gameMenu")),
                    reason != null && reason.isJsonPrimitive() && reason.getAsJsonPrimitive().isString()
                            ? reason.getAsString().strip() : "",
                    WelcomeLetters.parse(settings.get("welcomeMail"), sponsorship));
        } catch (NoSuchFileException missing) {
            return DEFAULT;
        } catch (JsonParseException invalid) {
            throw new IOException("Invalid Yukisaki configuration: " + path, invalid);
        }
    }
}
