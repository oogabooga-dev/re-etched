package gg.moonflower.etched.common.network.play;

import gg.moonflower.etched.client.LocalAlbumPlayback;
import gg.moonflower.etched.common.item.LocalRecordPlayback.AlbumTrack;
import gg.moonflower.etched.common.radio.RadioUrlValidator;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.JukeboxSong;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record PlayMixedAlbumPacket(BlockPos pos, List<AlbumTrack> songs) implements CustomPacketPayload {
    private static final Type<PlayMixedAlbumPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("etched", "play_mixed_album"));
    private static final StreamCodec<RegistryFriendlyByteBuf, AlbumTrack> TRACK = StreamCodec.composite(
            JukeboxSong.DIRECT_STREAM_CODEC, AlbumTrack::song,
            ByteBufCodecs.optional(ByteBufCodecs.stringUtf8(RadioUrlValidator.MAX_LENGTH)), AlbumTrack::remoteUrl,
            AlbumTrack::new);
    private static final StreamCodec<RegistryFriendlyByteBuf, PlayMixedAlbumPacket> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, PlayMixedAlbumPacket::pos, TRACK.apply(ByteBufCodecs.list()),
            PlayMixedAlbumPacket::songs, PlayMixedAlbumPacket::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) -> LocalAlbumPlayback.startMixed(packet.pos(), packet.songs()));
    }

    @Override
    public Type<PlayMixedAlbumPacket> type() { return TYPE; }
}
