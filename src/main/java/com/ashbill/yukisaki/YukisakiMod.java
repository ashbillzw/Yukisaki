package com.ashbill.yukisaki;

import com.ashbill.yukisaki.compat.cauldron.CauldronCompatibility;
import com.ashbill.yukisaki.compat.cauldron.HeatSources;
import com.ashbill.yukisaki.compat.cauldron.LegacyCauldrons;
import com.ashbill.yukisaki.compat.cauldron.MilkIntegration;
import com.ashbill.yukisaki.compat.trainmap.TrainMapSync;
import com.ashbill.yukisaki.config.ClientVersions;
import com.ashbill.yukisaki.currency.CurrencyBalance;
import com.ashbill.yukisaki.currency.CurrencyHud;
import com.ashbill.yukisaki.disc.DiscNetwork;
import com.ashbill.yukisaki.mail.MailChannel;
import com.ashbill.yukisaki.meituan.DeliveryMarkers;
import com.ashbill.yukisaki.schedule.DoorInstruction;
import com.ashbill.yukisaki.schedule.PlayDiscInstruction;
import com.ashbill.yukisaki.shop.ServerShop;
import com.ashbill.yukisaki.sponsorship.ServerGuide;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

@Mod("yukisaki")
public class YukisakiMod {
    private static void addCauldronData(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.SERVER_DATA) return;
        var file = ModList.get().getModFileById("yukisaki");
        var root = file.getFile().findResource("niijima_cauldron");
        event.addRepositorySource(sink -> {
            var pack = Pack.readMetaAndCreate("yukisaki:cauldron",
                    Component.literal(file.getMods().get(0).getDisplayName()), true,
                    id -> new PathPackResources(id, root, true), event.getPackType(),
                    Pack.Position.BOTTOM, PackSource.BUILT_IN);
            if (pack != null) sink.accept(pack);
        });
    }

    public YukisakiMod() {
        var mods = ModList.get();
        ClientVersions.register(mods.getModContainerById("yukisaki").orElseThrow().getModInfo().getVersion().toString());
        var bus = FMLJavaModLoadingContext.get().getModEventBus();
        if (mods.isLoaded("patchouli"))
            ServerGuide.init();
        DeliveryMarkers.init();
        TrainMapSync.init();
        boolean music = mods.isLoaded("netmusic");
        if (music) DiscNetwork.init();
        if (music && mods.isLoaded("touhou_little_maid") && mods.getModContainerById("netmusic")
                .orElseThrow().getModInfo().getVersion().toString().equals("1.5.2-forge+mc1.20.1"))
            com.ashbill.yukisaki.schedule.music.MusicBroadcast.register();
        bus.addListener((FMLCommonSetupEvent event) -> {
            event.enqueueWork(DoorInstruction::register);
            if (music) event.enqueueWork(PlayDiscInstruction::register);
        });
        if (mods.isLoaded("numismatics")) {
            CurrencyBalance.init();
            ServerShop.init();
            if (mods.isLoaded("email"))
                MailChannel.init();
            DistExecutor.safeRunWhenOn(Dist.CLIENT, () -> CurrencyHud::init);
        }
        if (CauldronCompatibility.available()) {
            bus.addListener(YukisakiMod::addCauldronData);
            bus.addListener(HeatSources::setupBoilerHeaters);
            MinecraftForge.EVENT_BUS.register(MilkIntegration.class);
            MinecraftForge.EVENT_BUS.register(HeatSources.class);
            MinecraftForge.EVENT_BUS.register(LegacyCauldrons.class);
        }
        DistExecutor.safeRunWhenOn(Dist.CLIENT, () -> ClientInit::init);
    }
}
