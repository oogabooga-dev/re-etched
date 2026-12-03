package gg.moonflower.etched.common.network.play;

import gg.moonflower.etched.client.LocalAlbumPlayback;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.JukeboxSong;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record PlayLocalAlbumPacket(BlockPos pos, List<JukeboxSong> songs) implements CustomPacketPayload {
    private static final Type<PlayLocalAlbumPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("etched", "play_local_album"));
    private static final StreamCodec<RegistryFriendlyByteBuf, PlayLocalAlbumPacket> CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, PlayLocalAlbumPacket::pos, JukeboxSong.DIRECT_STREAM_CODEC.apply(ByteBufCodecs.list()),
            PlayLocalAlbumPacket::songs, PlayLocalAlbumPacket::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToClient(TYPE, CODEC, (packet, context) -> LocalAlbumPlayback.start(packet.pos(), packet.songs()));
    }

    @Override
    public Type<PlayLocalAlbumPacket> type() { return TYPE; }
}
