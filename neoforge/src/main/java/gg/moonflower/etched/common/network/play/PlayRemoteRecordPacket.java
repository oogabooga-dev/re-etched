package gg.moonflower.etched.common.network.play;

import gg.moonflower.etched.client.RemoteRecordPlayback;
import gg.moonflower.etched.common.radio.RadioUrlValidator;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record PlayRemoteRecordPacket(BlockPos pos, String url, Component title) implements CustomPacketPayload {
    public static final Type<PlayRemoteRecordPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("etched", "play_remote_record"));
    private static final StreamCodec<RegistryFriendlyByteBuf, PlayRemoteRecordPacket> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, PlayRemoteRecordPacket::pos, ByteBufCodecs.stringUtf8(RadioUrlValidator.MAX_LENGTH),
            PlayRemoteRecordPacket::url, ComponentSerialization.STREAM_CODEC, PlayRemoteRecordPacket::title,
            PlayRemoteRecordPacket::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) -> RemoteRecordPlayback.start(packet));
    }

    @Override
    public Type<PlayRemoteRecordPacket> type() { return TYPE; }
}
