package com.ashbill.yukisaki.config;

import java.io.IOException;
import java.nio.file.Files;
import java.util.List;
import net.minecraftforge.network.NetworkRegistry;

public final class ClientVersionsTest {
    public static void main(String[] args) throws Exception {
        var dir = Files.createTempDirectory("yukisaki-versions");
        var file = dir.resolve("client-versions.json");
        try {
            String absent = NetworkRegistry.ABSENT.version();
            if (!ClientVersions.load(file).test(absent)) throw new AssertionError("Unconfigured server");
            Files.writeString(file, "[\"1.0.a\", \"1.0.c\"]");
            var accepts = ClientVersions.load(file);
            if (!accepts.test("1.0.a") || !accepts.test("1.0.c")) throw new AssertionError("Approved builds");
            for (String other : List.of("1.0.b", "1.0.c1", "1.0.C", absent, NetworkRegistry.ACCEPTVANILLA))
                if (accepts.test(other)) throw new AssertionError(other);
            for (String invalid : List.of("[]", "[\"*\"]", "[\"ABSENT ?\"]", "[1]", "[\"1.0.a\",null]")) {
                Files.writeString(file, invalid);
                try {
                    ClientVersions.load(file);
                    throw new AssertionError("Invalid policy " + invalid);
                } catch (IOException expected) {
                    // Invalid data must not silently disable the check.
                }
            }
        } finally {
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        }
    }
}
