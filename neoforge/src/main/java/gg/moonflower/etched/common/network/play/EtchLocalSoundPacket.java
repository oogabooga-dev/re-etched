package gg.moonflower.etched.common.network.play;

import gg.moonflower.etched.common.menu.EtchingMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record EtchLocalSoundPacket(int containerId, String sound) implements CustomPacketPayload {
    public static final int MAX_LENGTH = 32500;
    public static final Type<EtchLocalSoundPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("etched", "etch_local_sound"));
    public static final StreamCodec<ByteBuf, EtchLocalSoundPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, EtchLocalSoundPacket::containerId,
            ByteBufCodecs.stringUtf8(MAX_LENGTH), EtchLocalSoundPacket::sound, EtchLocalSoundPacket::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (packet, context) -> packet.apply(context.player()));
    }

    public void apply(Player player) {
        if (player.containerMenu instanceof EtchingMenu menu && menu.containerId == containerId && menu.stillValid(player)) {
            menu.setUrl(sound);
        }
    }

    @Override
    public Type<EtchLocalSoundPacket> type() { return TYPE; }
}
