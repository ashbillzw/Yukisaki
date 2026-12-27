package com.ashbill.yukisaki.config;

import java.nio.file.Files;

public final class GameMenuConfigTest {
    private static void checkEndpoints(java.nio.file.Path file) throws Exception {
        String base = "https://upload.example.invalid:8443";
        String route = "/api/discs/v1/upload?server=alpha";
        Files.writeString(file, """
                {"webBaseUrl":"https://upload.example.invalid:8443/",
                 "addresses":{"west":"play.example.invalid:25565","bad":"user@bad:1","no":"test:65536"},
                 "discServers":["alpha","beta","bad&x"]}
                """);
        var config = Endpoints.load(file, "http://untrusted.invalid");
        if (!base.equals(config.webBaseUrl()) || !config.upload(route).toString().equals(base + route)
                || !config.addresses().equals(java.util.Map.of("west", "play.example.invalid:25565"))
                || !config.discServers().equals(java.util.Set.of("alpha", "beta")))
            throw new AssertionError("Configured endpoints");
        if (!config.trustedMenu(base + "/v3/?in_game=1", false)
                || config.trustedMenu(base + "/v3/opening.html", false)
                || config.trustedMenu(base + "@other.invalid/v3/", true)
                || config.isPage(base + "/v3/feedback/extra", "/v3/feedback/"))
            throw new AssertionError("Menu origin and path");
        var custom = Endpoints.load(file, "https://EXAMPLE.invalid:443/");
        if (!custom.isPage("https://example.invalid/v3/opening.html", "/v3/opening.html")
                || custom.trustedMenu(base + "/v3/", true)
                || !custom.upload(route).toString().equals("https://example.invalid" + route))
            throw new AssertionError("Override replaces the original origin");
        for (String bad : java.util.List.of("https://user@a.invalid", "https://x.invalid/p", "https://x.invalid?x",
                "https://x.invalid#x", "https://x.invalid:0", "https://x.invalid:65536", "file:///menu"))
            if (!base.equals(Endpoints.load(file, bad).webBaseUrl())) throw new AssertionError(bad);
        for (String bad : java.util.List.of(route + "&x", route + "#", base + route, route + "/..", route + "2")) {
            try {
                config.upload(bad);
                throw new AssertionError("Accepted " + bad);
            } catch (java.io.IOException expected) {}
        }
        Files.writeString(file, "{");
        if (Endpoints.load(file, "").webBaseUrl() != null) throw new AssertionError("Broken config");
        Files.delete(file);
        var absent = Endpoints.load(file, "");
        if (absent.webBaseUrl() != null || !absent.addresses().isEmpty() || absent.trustedMenu("null/v3/", false))
            throw new AssertionError("Standalone defaults");
        try {
            Endpoints.load(file, base).upload(route);
            throw new AssertionError("Override without server allowlist");
        } catch (java.io.IOException expected) {}
        Files.createFile(file);
    }

    private static void checkPack() throws Exception {
        var root = Files.createTempDirectory("feedback-pack");
        var game = Files.createDirectory(root.resolve(".minecraft"));
        var marker = root.resolve("niijima-pack.json");
        var local = game.resolve("niijima-pack.json");
        var cfg = root.resolve("instance.cfg");
        try {
            Files.writeString(marker, "{\"pack-id\":\"219\",\"displayVersion\":\"v1.6.beta03\"}");
            if (NiijimaPack.Info.read(game).packId() != null) throw new AssertionError("Unrelated parent");
            Files.createFile(cfg);
            if (!NiijimaPack.Info.read(game).equals(new NiijimaPack.Info("v1.6.beta03", "219", "master")))
                throw new AssertionError("Prism marker");
            Files.writeString(local, "{\"pack-id\":\"3\",\"channel\":\"admin\",\"displayVersion\":\"v1.6.beta03.a\"}");
            if (!NiijimaPack.Info.read(game).equals(new NiijimaPack.Info("v1.6.beta03.a", "3", "admin")))
                throw new AssertionError("Local marker takes priority");
            Files.writeString(local, "{\"displayVersion\":\"v1.6\"}");
            if (!NiijimaPack.Info.read(game).equals(new NiijimaPack.Info("v1.6", null, null)))
                throw new AssertionError("No invented registration");
            for (String invalid : new String[] {"{", "{\"pack-id\":1}", "{\"pack-id\":\"18446744073709551616\"}"}) {
                Files.writeString(local, invalid);
                if (NiijimaPack.Info.read(game).packId() != null) throw new AssertionError("Invalid marker");
            }
        } finally {
            for (var path : java.util.List.of(local, marker, cfg, game, root)) Files.deleteIfExists(path);
        }
    }

    public static void main(String[] args) throws Exception {
        checkPack();
        var dir = Files.createTempDirectory("yukisaki-settings");
        var single = dir.resolve("trainresync.json");
        var oldMain = dir.resolve("trainresync/trainresync.json");
        var current = dir.resolve("yukisaki/yukisaki.json");
        var endpoints = dir.resolve("trainresync/endpoints.json");
        try {
            if (!YukisakiConfig.mainFile(dir).equals(current))
                throw new AssertionError("New installations use the Yukisaki directory");
            Files.writeString(single, "{}");
            if (!YukisakiConfig.mainFile(dir).equals(single)
                    || !YukisakiConfig.file(dir, "meituan.json").equals(single))
                throw new AssertionError("Legacy single file fallback");
            Files.createDirectory(oldMain.getParent());
            Files.writeString(oldMain, "{}");
            Files.createFile(endpoints);
            checkEndpoints(endpoints);
            if (!YukisakiConfig.mainFile(dir).equals(oldMain)
                    || !YukisakiConfig.setting(dir, "endpoints.json").equals(endpoints))
                throw new AssertionError("Legacy directory");
            Files.createDirectory(current.getParent());
            Files.writeString(current, "{");
            if (!YukisakiConfig.mainFile(dir).equals(current)
                    || !YukisakiConfig.file(dir, "meituan.json").equals(single)
                    || !YukisakiConfig.setting(dir, "disc-burner.json").equals(dir.resolve("yukisaki/disc-burner.json")))
                throw new AssertionError("Per-file precedence");
            try {
                YukisakiConfig.load(YukisakiConfig.mainFile(dir));
                throw new AssertionError("Invalid current config must not silently fall back");
            } catch (java.io.IOException expected) {
                if (!expected.getMessage().contains(current.toString())) throw expected;
            }
        } finally {
            for (var path : java.util.List.of(current, current.getParent(), endpoints, oldMain, oldMain.getParent(), single, dir))
                Files.deleteIfExists(path);
        }
        var file = Files.createTempFile("yukisaki-menu", ".json");
        try {
            Files.writeString(file, "{\"meituan\":true}");
            var old = YukisakiConfig.load(file);
            if (!old.meituan() || !old.gameMenu().equals(YukisakiConfig.GameMenu.DEFAULT))
                throw new AssertionError("Existing configurations must keep their switches and use default menu timings");
            Files.writeString(file, "{\"gameMenu\":{\"probeIntervalMs\":600,\"probeTimeoutMs\":7000,\"inactiveTimeoutMs\":9000}}");
            if (!YukisakiConfig.load(file).gameMenu().equals(new YukisakiConfig.GameMenu(600, 7000, 9000)))
                throw new AssertionError("Configured timings must be loaded");
            Files.writeString(file, "{\"gameMenu\":{\"probeIntervalMs\":0,\"probeTimeoutMs\":1.5,\"inactiveTimeoutMs\":6000}}");
            if (!YukisakiConfig.load(file).gameMenu().equals(new YukisakiConfig.GameMenu(1000, 5000, 6000)))
                throw new AssertionError("Invalid values must fall back independently");
            Files.writeString(file, "{\"gameMenu\":false}");
            if (!YukisakiConfig.load(file).gameMenu().equals(YukisakiConfig.GameMenu.DEFAULT))
                throw new AssertionError("Invalid menu object must fall back");
            System.out.println("Game menu configuration: 4 cases passed");
        } finally {
            Files.deleteIfExists(file);
        }
    }
}
