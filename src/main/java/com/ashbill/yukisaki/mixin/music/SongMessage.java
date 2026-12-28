package com.ashbill.yukisaki.mixin.music;

import com.github.tartaricacid.netmusic.compat.tlm.message.MaidMusicToClientMessage;
import com.github.tartaricacid.netmusic.network.message.MusicToClientMessage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value = {MusicToClientMessage.class, MaidMusicToClientMessage.class}, remap = false)
public interface SongMessage {
    @Accessor("url") String yukisaki$getUrl();
    @Accessor("rawUrl") String yukisaki$getRawUrl();
    @Accessor("timeSecond") int yukisaki$getTimeSecond();
    @Accessor("songName") String yukisaki$getSongName();
}
