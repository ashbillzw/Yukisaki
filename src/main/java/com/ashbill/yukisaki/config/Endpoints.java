package com.ashbill.yukisaki.config;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** A single client-side trust boundary for the menu and disc uploads. */
public record Endpoints(String webBaseUrl, Map<String, String> addresses, Set<String> discServers) {
    private static final class Client {
        static final Endpoints VALUE = load(YukisakiConfig.setting(FMLPaths.CONFIGDIR.get(), "endpoints.json"),
                System.getProperty("niijima.webBaseUrl", ""));
    }

    public static Endpoints client() {
        return Client.VALUE;
    }

    static Endpoints load(Path file, String override) {
        JsonObject config = new JsonObject();
        try (var reader = Files.newBufferedReader(file)) {
            var root = JsonParser.parseReader(reader);
            if (root.isJsonObject()) config = root.getAsJsonObject();
        } catch (NoSuchFileException absent) {
            // Standalone installations have no default destination.
        } catch (IOException | com.google.gson.JsonParseException invalid) {
            LogUtils.getLogger().warn("Could not read endpoint settings at {}", file);
        }
        String origin = origin(override);
        if (origin == null) origin = origin(string(config.get("webBaseUrl")));
        Map<String, String> nodes = new HashMap<>();
        if (config.get("addresses") instanceof JsonObject entries) {
            entries.entrySet().forEach(entry -> {
                String address = string(entry.getValue());
                if (validId(entry.getKey()) && validAddress(address)) nodes.put(entry.getKey(), address);
            });
        }
        Set<String> ids = new HashSet<>();
        if (config.has("discServers") && config.get("discServers").isJsonArray()) {
            for (var element : config.getAsJsonArray("discServers")) {
                String id = string(element);
                if (validId(id)) ids.add(id);
            }
        }
        return new Endpoints(origin, Map.copyOf(nodes), Set.copyOf(ids));
    }

    private static String string(JsonElement value) {
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                ? value.getAsString() : "";
    }

    public static boolean validId(String id) {
        return id != null && id.matches("[a-z0-9][a-z0-9_-]{0,63}");
    }

    private static boolean validAddress(String value) {
        try {
            URI uri = URI.create("mc://" + value);
            return uri.getHost() != null && uri.getPort() > 0 && uri.getPort() <= 65535
                    && value.equals(uri.getHost() + ":" + uri.getPort());
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private static String origin(String value) {
        try {
            URI uri = URI.create(value);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getRawUserInfo() != null
                    || !uri.getRawPath().matches("/?") || uri.getRawQuery() != null || uri.getRawFragment() != null
                    || uri.getPort() == 0 || uri.getPort() > 65535 || uri.getRawAuthority().endsWith(":")) return null;
            int port = uri.getPort();
            return "https://" + uri.getHost().toLowerCase(Locale.ROOT) + (port == -1 || port == 443 ? "" : ":" + port);
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    public boolean isPage(String address, String path) {
        return webBaseUrl != null && address != null && (webBaseUrl + path).equals(address.split("[?#]", 2)[0]);
    }

    public boolean trustedMenu(String address, boolean click) {
        return isPage(address, "/v3/") || isPage(address, "/v3/index.html") || isPage(address, "/index-preview.html")
                || click && webBaseUrl != null && address != null && address.startsWith(webBaseUrl + "/v3/");
    }

    public static String uploadPath(String serverId) {
        return "/api/discs/v1/upload?server=" + serverId;
    }

    public URI upload(String path) throws IOException {
        if (webBaseUrl != null) {
            for (String id : discServers)
                if (uploadPath(id).equals(path)) return URI.create(webBaseUrl + path);
        }
        throw new IOException("No trusted upload route");
    }
}
