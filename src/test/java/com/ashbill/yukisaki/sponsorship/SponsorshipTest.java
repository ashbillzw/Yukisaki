package com.ashbill.yukisaki.sponsorship;

import com.ashbill.yukisaki.config.YukisakiConfig;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import static com.ashbill.yukisaki.sponsorship.PlayerRank.*;

public final class SponsorshipTest {
    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }

    private static void rejectClock(Path path, byte[] bytes) throws IOException {
        Files.write(path, bytes);
        try {
            SponsorshipTime.readChecked(path, false);
            throw new AssertionError("Accepted damaged player clock");
        } catch (IOException expected) {
            check(java.util.Arrays.equals(bytes, Files.readAllBytes(path)), "Damaged clock was overwritten");
        }
    }

    private static void clockStorage() throws IOException {
        Path dir = Files.createTempDirectory("sponsorship");
        Path file = dir.resolve("clock.dat");
        try {
            try {
                SponsorshipTime.readChecked(file, false);
                throw new AssertionError("Missing clock allowed in an initialized world");
            } catch (java.nio.file.NoSuchFileException expected) {
                check(Files.notExists(file), "Unexpected replacement file");
            }
            var fresh = SponsorshipTime.readChecked(file, true);
            check(fresh.isDirty(), "New world must save its first empty clock");
            var root = new CompoundTag();
            root.put("data", fresh.save(new CompoundTag()));
            NbtIo.writeCompressed(root, file.toFile());
            check(!SponsorshipTime.readChecked(file, false).isDirty(), "Saved empty world should load");
            var id = UUID.randomUUID();
            fresh.onLogin(id.toString()).putLong("playedTicks", 36000L);
            NbtIo.writeCompressed(root, file.toFile());
            var loaded = SponsorshipTime.readChecked(file, false);
            check(loaded.primaryRanks(java.time.Instant.now()).equals(Map.of(id, MEMBER)), "Load verified clock");
            var bytes = Files.readAllBytes(file);
            rejectClock(file, java.util.Arrays.copyOf(bytes, bytes.length - 1));
            bytes[bytes.length - 8] ^= 1;
            rejectClock(file, bytes);
            fresh.onLogin(id.toString()).putLong("playedTicks", -1L);
            NbtIo.writeCompressed(root, file.toFile());
            rejectClock(file, Files.readAllBytes(file));
            NbtIo.writeCompressed(new CompoundTag(), file.toFile());
            rejectClock(file, Files.readAllBytes(file));
        } finally {
            Files.deleteIfExists(file);
            Files.delete(dir);
        }
    }

    private static void configuredLetters(Path file) throws IOException {
        String json = """
                {"playerSponsorship":{"mode":"primary","ranksSource":"example-main","ranksFile":%s},
                 "welcomeMail":{
                   "newcomer":{"title":"Hello","sender":"Test","body":["First","","Last"],
                     "attachments":[{"book":"yukisaki:server_guide","count":1},{"item":"minecraft:bread","count":32}]},
                   "returning":{"title":"Back","sender":"Other","body":["Welcome"],
                     "attachments":[{"item":"minecraft:cauldron","count":1}]}}}
                """.formatted(new JsonPrimitive(file.toString()));
        Files.writeString(file, json);
        var letters = YukisakiConfig.load(file).welcomeMail();
        check(letters.newcomer().body().equals(java.util.List.of("First", "", "Last")), "Preserve blank lines");
        check(letters.newcomer().attachments().get(0).book().equals("yukisaki:server_guide")
                && letters.newcomer().attachments().get(1).count().intValueExact() == 32, "Book and item counts");
        check(letters.returning().title().equals("Back") && letters.returning().sender().equals("Other"), "Returning letter");
        for (String bad : new String[]{"0", "-1", "65", "1.5", "false", "null", "4294967297"}) {
            Files.writeString(file, json.replace("\"count\":32", "\"count\":" + bad));
            var cfg = YukisakiConfig.load(file);
            check(cfg.welcomeMail().newcomer() == null && cfg.welcomeMail().returning() != null
                    && cfg.sponsorship().enabled(), "Bad attachment is isolated: " + bad);
        }
        Files.writeString(file, json.replace("primary", "secondary"));
        check(YukisakiConfig.load(file).welcomeMail().newcomer() == null, "No secondary delivery");
    }

    private static void welcomeMail() throws IOException {
        Path dir = Files.createTempDirectory("welcome");
        Path file = dir.resolve("clock.dat");
        try {
            var clock = SponsorshipTime.readChecked(file, true);
            String id = UUID.randomUUID().toString();
            var player = clock.onLogin(id);
            java.util.function.Predicate<Boolean> noMail = returning -> {
                throw new AssertionError("Unexpected delivery");
            };
            clock.tryWelcome(player, noMail);
            player.putLong("playedTicks", INDEPENDENT - 1);
            clock.tryWelcome(player, noMail);
            player.putBoolean("adminReleased", true);
            clock.tryWelcome(player, returning -> !returning);
            check(player.getByte("welcomeMail") == 2, "Admin release sends starter");
            clock.tryWelcome(player, noMail);
            for (String flag : new String[]{"sponsoredOnce", "pre16Released", "playedTicks", "welcomeMail"}) {
                var candidate = clock.onLogin(UUID.randomUUID().toString());
                if (flag.equals("playedTicks")) candidate.putLong(flag, INDEPENDENT);
                else candidate.putByte(flag, (byte) 1);
                boolean veteranLetter = flag.equals("welcomeMail");
                clock.tryWelcome(candidate, returning -> false);
                check(candidate.getByte("welcomeMail") == (veteranLetter ? 1 : 0), "Keep pending");
                clock.tryWelcome(candidate, returning -> returning == veteranLetter);
                check(candidate.getByte("welcomeMail") == (veteranLetter ? 3 : 2), "Retry " + flag);
                candidate.putBoolean("sponsoredOnce", true);
                clock.tryWelcome(candidate, noMail);
            }
            var root = new CompoundTag();
            root.put("data", clock.save(new CompoundTag()));
            NbtIo.writeCompressed(root, file.toFile());
            var restart = SponsorshipTime.readChecked(file, false);
            for (String uuid : root.getCompound("data").getCompound("players").getAllKeys()) {
                var record = restart.find(uuid);
                check(record.getByte("welcomeMail") == clock.find(uuid).getByte("welcomeMail"), "Lost receipt");
                restart.tryWelcome(record, noMail);
            }
            player.putByte("welcomeMail", (byte) 4);
            NbtIo.writeCompressed(root, file.toFile());
            rejectClock(file, Files.readAllBytes(file));
        } finally {
            Files.deleteIfExists(file);
            Files.delete(dir);
        }
    }

    public static void main(String[] args) throws Exception {
        clockStorage();
        welcomeMail();
        var first = ZonedDateTime.of(2026, 1, 31, 8, 0, 0, 0, ZoneId.systemDefault());
        var month = first.plusMonths(1).toInstant();
        var now = month.plusMillis(1);
        var record = new CompoundTag();
        record.putLong("firstSeen", first.toInstant().toEpochMilli());
        record.putLong("playedTicks", 35999);
        check(local(record, false, now) == NEWCOMER, "Before 30 minutes");
        record.putLong("playedTicks", 36000);
        check(local(record, false, now) == MEMBER && local(record, true, now) == NEWCOMER, "Primary only");
        record.putLong("playedTicks", 72000);
        check(local(record, false, now) == MEMBER, "Exactly an hour");
        record.putLong("playedTicks", 72001);
        check(local(record, false, month) == MEMBER && local(record, true, now) == VETERAN, "Strict calendar month");
        record.putLong("playedTicks", 7);
        record.putBoolean("sponsoredOnce", true);
        check(local(record, true, now) == MEMBER && local(record, false, now) == NEWCOMER, "One-time sponsor is creative only");
        record.remove("sponsoredOnce");
        for (String key : new String[]{"pre16Released", "adminReleased"}) {
            record.putBoolean(key, true);
            check(local(record, false, now) == MEMBER && local(record, true, now) == MEMBER
                    && record.getLong("playedTicks") == 7, key);
            record.remove(key);
        }
        PlayerRank[] ordered = {NEWCOMER, MEMBER, VETERAN};
        for (int a = 0; a < ordered.length; a++) for (int b = 0; b < ordered.length; b++) {
            check(ordered[a].effective(ordered[b], false) == ordered[Math.max(a, b)], "Two-server rank matrix");
            check(ordered[a].effective(ordered[b], true) == SHADOW_BANNED, "Restriction overrides both ranks");
        }
        var file = Files.createTempFile("sponsorship", ".json");
        try {
            configuredLetters(file);
            Files.writeString(file, "{\"playerSponsorship\":true}");
            var legacy = YukisakiConfig.load(file).sponsorship();
            check(legacy.enabled() && !legacy.secondary() && legacy.ranksFile() == null, "Standalone");
            for (String mode : new String[]{"primary", "secondary", "disabled"}) {
                Files.writeString(file, "{\"playerSponsorship\":{\"mode\":\"" + mode + "\",\"ranksFile\":"
                        + new JsonPrimitive(file.toString()) + ",\"ranksSource\":\"example-main\"}}");
                var cfg = YukisakiConfig.load(file).sponsorship();
                check(cfg.enabled() != mode.equals("disabled") && cfg.secondary() == mode.equals("secondary")
                        && (!cfg.enabled() || file.equals(cfg.ranksFile()) && "example-main".equals(cfg.ranksSource())), mode);
            }
            var member = UUID.randomUUID();
            var veteran = UUID.randomUUID();
            var privateFile = file.resolveSibling(file.getFileName() + ".txt");
            check(RankFile.readShadowBans(privateFile).isEmpty(), "Missing private file");
            try {
                Files.writeString(privateFile, veteran + "\n\n" + veteran + "\n");
                var blocked = RankFile.readShadowBans(privateFile);
                check(blocked.equals(java.util.Set.of(veteran)), "Only listed UUIDs");
                Files.writeString(privateFile, veteran + "\n1-2-3-4-5");
                try {
                    RankFile.readShadowBans(privateFile);
                    throw new AssertionError("Partial private list accepted");
                } catch (IOException expected) {
                    check(!expected.getMessage().contains("1-2-3-4-5"), "Leaked private line");
                }
            } finally {
                Files.deleteIfExists(privateFile);
            }
            var ranks = Map.of(member, MEMBER, veteran, VETERAN);
            RankFile.write(file, "example-main", ranks);
            check(RankFile.read(file, "example-main").equals(ranks), "Snapshot round trip");
            String valid = Files.readString(file);
            check(valid.contains("\"" + member + "\":1") && valid.contains("\"" + veteran + "\":2"), "Published v1 rank codes");
            for (String bad : new String[]{"{", valid.replace("example-main", "other"), valid.replace(":2", ":3"),
                    valid.replace("\"version\":1", "\"version\":2"), valid.replaceFirst("[0-9a-f-]{36}", "invalid")}) {
                Files.writeString(file, bad);
                try {
                    RankFile.read(file, "example-main");
                    throw new AssertionError("Accepted invalid snapshot " + bad);
                } catch (IOException expected) {
                    // Never return a partially valid table.
                }
            }
            RankFile.write(file, "example-main", Map.of());
            check(RankFile.read(file, "example-main").isEmpty(), "Valid removal");
        } finally {
            Files.deleteIfExists(file);
        }
        System.out.println("Sponsorship rules, configuration and snapshot passed");
    }
}
