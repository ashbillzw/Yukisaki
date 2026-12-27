package com.ashbill.yukisaki.config;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.minecraftforge.fml.loading.FMLPaths;

public final class NiijimaPack {
    public static final Info CURRENT = Info.read(FMLPaths.GAMEDIR.get().toAbsolutePath().normalize());
    public static final boolean MANAGED = CURRENT.packId() != null;

    public record Info(String displayVersion, String packId, String channel) {
        // Prism can keep the marker at the instance root instead of the game directory.
        static Info read(Path game) {
            Path marker = game.resolve("niijima-pack.json");
            Path parent = game.getParent();
            if (!Files.exists(marker) && parent != null && Files.isRegularFile(parent.resolve("instance.cfg"))
                    && ("minecraft".equals(game.getFileName().toString()) || ".minecraft".equals(game.getFileName().toString())))
                marker = parent.resolve("niijima-pack.json");
            if (Files.isRegularFile(marker)) {
                try (var reader = Files.newBufferedReader(marker)) {
                    JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
                    String version = field(json, "displayVersion", "v[0-9][0-9A-Za-z._+-]{0,62}");
                    String id = field(json, "pack-id", "[1-9][0-9]{0,19}");
                    if (id == null) return new Info(version, null, null);
                    Long.parseUnsignedLong(id);
                    String channel = json.has("channel") ? field(json, "channel", "[a-zA-Z0-9_-]{1,64}") : "master";
                    return new Info(version, id, channel);
                } catch (IOException | RuntimeException invalid) {
                    // A missing or invalid local marker must not prevent manual feedback.
                }
            }
            return new Info(null, null, null);
        }

        private static String field(JsonObject json, String key, String pattern) {
            var value = json.get(key);
            if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString()) return null;
            String text = value.getAsString();
            return text.matches(pattern) ? text : null;
        }
    }
}
