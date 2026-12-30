package com.ashbill.yukisaki.server.perf;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonPrimitive;
import com.google.gson.JsonSerializer;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.zip.GZIPOutputStream;

final class PerfFiles {
    // ServerWarashi's reports are records. Minecraft types need stable names even in a reobfuscated JAR.
    private static final Gson JSON = new GsonBuilder()
            .registerTypeAdapter(ResourceLocation.class, (JsonSerializer<ResourceLocation>)
                    (id, type, context) -> new JsonPrimitive(id.toString()))
            .registerTypeHierarchyAdapter(BlockPos.class, (JsonSerializer<BlockPos>)
                    (pos, type, context) -> context.serialize(new int[]{pos.getX(), pos.getY(), pos.getZ()}))
            .create();

    record Export(int schema, String sourceVersion, long savedAt, int round, int rounds, int requestedSeconds,
                  List<TickHistory.Window> history, Object snapshot) {}

    static void write(Path target, Export export) throws IOException {
        Files.createDirectories(target.getParent());
        Path temp = Files.createTempFile(target.getParent(), ".pending-", ".tmp");
        try {
            try (var writer = new OutputStreamWriter(new GZIPOutputStream(Files.newOutputStream(temp)), StandardCharsets.UTF_8)) {
                JSON.toJson(export, writer);
            }
            Files.move(temp, target, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temp);
        }
    }
}
