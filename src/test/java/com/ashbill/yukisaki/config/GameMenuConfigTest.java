package com.ashbill.yukisaki.config;

import java.nio.file.Files;

public final class GameMenuConfigTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("yukisaki-settings");
        var single = dir.resolve("trainresync.json");
        var oldMain = dir.resolve("trainresync/trainresync.json");
        var current = dir.resolve("yukisaki/yukisaki.json");
        var endpoints = dir.resolve("trainresync/endpoints.json");
        try {
            if (!YukisakiConfig.file(dir, "yukisaki.json").equals(current))
                throw new AssertionError("New installations use the Yukisaki directory");
            Files.createFile(single);
            if (!YukisakiConfig.file(dir, "meituan.json").equals(single))
                throw new AssertionError("Legacy single file fallback");
            Files.createDirectory(oldMain.getParent());
            Files.createFile(oldMain);
            Files.createFile(endpoints);
            if (!YukisakiConfig.file(dir, "yukisaki.json").equals(oldMain)
                    || !YukisakiConfig.setting(dir, "endpoints.json").equals(endpoints))
                throw new AssertionError("Legacy directory");
            Files.createDirectory(current.getParent());
            Files.createFile(current);
            if (!YukisakiConfig.file(dir, "yukisaki.json").equals(current)
                    || !YukisakiConfig.file(dir, "meituan.json").equals(single)
                    || !YukisakiConfig.setting(dir, "disc-burner.json").equals(dir.resolve("yukisaki/disc-burner.json")))
                throw new AssertionError("Per-file precedence");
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
