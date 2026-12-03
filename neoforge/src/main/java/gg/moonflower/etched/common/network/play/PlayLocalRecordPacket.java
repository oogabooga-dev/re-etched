package gg.moonflower.etched.common.network.play;

import gg.moonflower.etched.neoforge.DiscClient;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.JukeboxSong;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record PlayLocalRecordPacket(BlockPos pos, JukeboxSong song) implements CustomPacketPayload {
    public static final Type<PlayLocalRecordPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("etched", "play_local_record"));
    private static final StreamCodec<RegistryFriendlyByteBuf, PlayLocalRecordPacket> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, PlayLocalRecordPacket::pos, JukeboxSong.DIRECT_STREAM_CODEC,
            PlayLocalRecordPacket::song, PlayLocalRecordPacket::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) -> DiscClient.playRecord(packet));
    }

    @Override
    public Type<PlayLocalRecordPacket> type() { return TYPE; }
}
