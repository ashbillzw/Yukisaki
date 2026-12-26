package com.ashbill.yukisaki.disc;

import com.ashbill.yukisaki.disc.client.DiscClient;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

public final class DiscNetwork {
    private static final String PROTOCOL = "2";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation("yukisaki", "disc_burner"), () -> PROTOCOL,
            NetworkRegistry.acceptMissingOr(PROTOCOL), NetworkRegistry.acceptMissingOr(PROTOCOL));

    record Choices(int menu, VoiceCatalog catalog) {
        void send(ServerPlayer player) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), this);
        }
    }

    public enum Action { SPEECH, FILE, SELECT, DUPLICATE, CANCEL, REPEAT }
    public record Request(int menu, int id, Action action, String text, String title, boolean readOnly, String voice) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(menu).writeVarInt(id).writeEnum(action).writeUtf(text).writeUtf(title)
                    .writeBoolean(readOnly);
            buf.writeUtf(voice, 64);
        }
        static Request read(FriendlyByteBuf buf) {
            return new Request(buf.readVarInt(), buf.readVarInt(), buf.readEnum(Action.class),
                    buf.readUtf(800), buf.readUtf(256), buf.readBoolean(), buf.readUtf(64));
        }
        public void send() { CHANNEL.sendToServer(this); }
    }

    public record Reply(int menu, int id, String state, String path, String token, int cooldown) {
        void write(FriendlyByteBuf buf) {
            buf.writeVarInt(menu).writeVarInt(id).writeUtf(state).writeUtf(path).writeUtf(token).writeVarInt(cooldown);
        }
        static Reply read(FriendlyByteBuf buf) {
            return new Reply(buf.readVarInt(), buf.readVarInt(), buf.readUtf(24), buf.readUtf(128),
                    buf.readUtf(256), buf.readVarInt());
        }
        void send(ServerPlayer player) {
            CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), this);
        }
    }

    public static void init() {
        CHANNEL.messageBuilder(Request.class, 0, NetworkDirection.PLAY_TO_SERVER)
                .encoder(Request::write).decoder(Request::read)
                .consumerMainThread((msg, ctx) -> DiscBurner.request(ctx.get().getSender(), msg)).add();
        CHANNEL.messageBuilder(Reply.class, 1, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Reply::write).decoder(Reply::read)
                .consumerMainThread((msg, ctx) -> DiscClient.receive(msg)).add();
        CHANNEL.messageBuilder(Choices.class, 2, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((msg, buf) -> buf.writeVarInt(msg.menu).writeUtf(msg.catalog.json()))
                .decoder(buf -> new Choices(buf.readVarInt(), VoiceCatalog.parse(buf.readUtf())))
                .consumerMainThread((msg, ctx) -> DiscClient.voices(msg.menu, msg.catalog)).add();
        MinecraftForge.EVENT_BUS.register(DiscBurner.class);
    }

    static boolean supported(ServerPlayer player) {
        var connection = player.connection.connection;
        return connection.isMemoryConnection() || CHANNEL.isRemotePresent(connection);
    }
}
