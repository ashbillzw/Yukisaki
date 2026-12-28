package com.ashbill.yukisaki.mixin.music;

import com.github.tartaricacid.netmusic.client.audio.NetMusicSound;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = NetMusicSound.class, remap = false)
public interface SoundClock {
    @Accessor("tick") void yukisaki$setElapsedTicks(int tick);
}
