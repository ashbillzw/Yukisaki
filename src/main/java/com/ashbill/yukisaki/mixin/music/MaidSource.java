package com.ashbill.yukisaki.mixin.music;

import com.github.tartaricacid.netmusic.compat.tlm.message.MaidMusicToClientMessage;
import com.github.tartaricacid.netmusic.compat.tlm.message.MaidStopMusicMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = {MaidMusicToClientMessage.class, MaidStopMusicMessage.class}, remap = false)
public interface MaidSource {
    @Accessor("entityId") int yukisaki$getEntityId();
}
