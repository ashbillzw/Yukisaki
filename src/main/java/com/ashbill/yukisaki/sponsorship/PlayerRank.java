package com.ashbill.yukisaki.sponsorship;

import java.time.Instant;
import java.time.ZoneId;
import net.minecraft.nbt.CompoundTag;

enum PlayerRank {
    NEWCOMER(0), MEMBER(1), VETERAN(2), SHADOW_BANNED(-1);

    final int level;

    PlayerRank(int level) {
        this.level = level;
    }

    static final int HOUR = 20 * 60 * 60;
    static final int INDEPENDENT = HOUR / 2;

    static PlayerRank local(CompoundTag record, boolean secondary, Instant now) {
        if (record == null) return NEWCOMER;
        long ticks = record.getLong("playedTicks");
        if (ticks > HOUR && record.contains("firstSeen") &&
                Instant.ofEpochMilli(record.getLong("firstSeen")).atZone(ZoneId.systemDefault())
                        .plusMonths(1).toInstant().isBefore(now)) return VETERAN;
        return independent(record, secondary) ? MEMBER : NEWCOMER;
    }

    static boolean independent(CompoundTag record, boolean secondary) {
        return record.getBoolean("adminReleased") || record.getBoolean("pre16Released") || (secondary
                ? record.getBoolean("sponsoredOnce") : record.getLong("playedTicks") >= INDEPENDENT);
    }

    // The local restriction overrides both ordinary ranks and is never a shared rank code.
    PlayerRank effective(PlayerRank primary, boolean shadowBanned) {
        if (shadowBanned) return SHADOW_BANNED;
        return level >= primary.level ? this : primary;
    }
}
