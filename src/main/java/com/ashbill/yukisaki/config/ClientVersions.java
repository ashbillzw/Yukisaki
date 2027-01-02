package com.ashbill.yukisaki.config;

import com.google.gson.JsonParser;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.network.NetworkRegistry;

public final class ClientVersions {
    private ClientVersions() {}

    public static void register(String version) {
        Predicate<String> allowed = ignored -> true;
        if (FMLEnvironment.dist == Dist.DEDICATED_SERVER) {
            Path file = YukisakiConfig.setting(FMLPaths.CONFIGDIR.get(), "client-versions.json");
            try {
                allowed = load(file);
            } catch (IOException | RuntimeException e) {
                throw new IllegalStateException("Invalid Yukisaki client version policy: " + file, e);
            }
        }
        // Forge sends mod IDs but no client JAR versions. Keep feature protocols independent.
        NetworkRegistry.newEventChannel(new ResourceLocation("yukisaki", "version"),
                () -> version, server -> true, allowed);
    }

    static Predicate<String> load(Path file) throws IOException {
        try (var reader = Files.newBufferedReader(file)) {
            var versions = JsonParser.parseReader(reader).getAsJsonArray();
            Set<String> allowed = new HashSet<>();
            for (var version : versions) {
                if (!version.isJsonPrimitive() || !version.getAsJsonPrimitive().isString()
                        || !version.getAsString().matches("[0-9][0-9A-Za-z._+-]*"))
                    throw new IOException("Expected an exact client version");
                allowed.add(version.getAsString());
            }
            if (allowed.isEmpty()) throw new IOException("Expected at least one client version");
            return allowed::contains;
        } catch (NoSuchFileException missing) {
            return ignored -> true;
        }
    }
}
