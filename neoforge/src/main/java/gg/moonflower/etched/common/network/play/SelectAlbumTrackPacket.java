package gg.moonflower.etched.common.network.play;

import gg.moonflower.etched.client.AlbumJukeboxPlayback;
import gg.moonflower.etched.common.block.AlbumJukeboxBlock;
import gg.moonflower.etched.common.blockentity.AlbumJukeboxBlockEntity;
import gg.moonflower.etched.common.item.LocalRecordPlayback;
import gg.moonflower.etched.common.menu.AlbumJukeboxMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record SelectAlbumTrackPacket(int containerId, int slot, int track, ResourceLocation sound) implements CustomPacketPayload {
    private static final Type<SelectAlbumTrackPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("etched", "select_album_track"));
    private static final StreamCodec<ByteBuf, SelectAlbumTrackPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SelectAlbumTrackPacket::containerId, ByteBufCodecs.VAR_INT, SelectAlbumTrackPacket::slot,
            ByteBufCodecs.VAR_INT, SelectAlbumTrackPacket::track, ResourceLocation.STREAM_CODEC, SelectAlbumTrackPacket::sound,
            SelectAlbumTrackPacket::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playBidirectional(TYPE, CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer sender) packet.apply(sender);
            else AlbumJukeboxPlayback.receive(packet);
        });
    }

    public void apply(ServerPlayer sender) {
        if (!(sender.containerMenu instanceof AlbumJukeboxMenu menu) || menu.containerId != containerId
                || sender.isSpectator() || !menu.stillValid(sender)) return;
        var level = sender.serverLevel();
        if (!(level.getBlockEntity(menu.pos()) instanceof AlbumJukeboxBlockEntity box)
                || box.getBlockState().getValue(AlbumJukeboxBlock.POWERED)
                || slot < 0 || slot >= box.getContainerSize() || track < 0) return;
        var target = LocalRecordPlayback.albumSongs(box.getItem(slot), level.registryAccess()).skip(track).findFirst();
        if (target.isEmpty() || !target.get().soundEvent().value().getLocation().equals(sound)) return;

        // Each viewer has their own container id. The sender already made the change locally.
        for (var viewer : level.getChunkSource().chunkMap.getPlayers(new ChunkPos(menu.pos()), false)) {
            if (viewer != sender && viewer.containerMenu instanceof AlbumJukeboxMenu other
                    && other.pos().equals(menu.pos()) && other.stillValid(viewer)) {
                PacketDistributor.sendToPlayer(viewer, new SelectAlbumTrackPacket(other.containerId, slot, track, sound));
            }
        }
    }

    @Override
    public Type<SelectAlbumTrackPacket> type() { return TYPE; }
}
