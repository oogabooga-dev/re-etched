package gg.moonflower.etched.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import gg.moonflower.etched.api.record.TrackData;
import gg.moonflower.etched.common.item.AlbumCoverItem;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import gg.moonflower.etched.common.item.LocalRecordPlayback;
import gg.moonflower.etched.common.item.LocalRecordPlayback.AlbumTrack;
import gg.moonflower.etched.common.network.play.PlayLocalAlbumPacket;
import gg.moonflower.etched.common.network.play.PlayMixedAlbumPacket;
import gg.moonflower.etched.common.network.play.PlayLocalRecordPacket;
import gg.moonflower.etched.common.network.play.PlayRemoteRecordPacket;
import java.util.Optional;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.JukeboxSong;
import net.minecraft.world.item.JukeboxSongPlayer;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.JukeboxBlockEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(JukeboxBlockEntity.class)
abstract class JukeboxBlockEntityMixin {
    @Shadow public abstract void onSongChanged();
    @Shadow public abstract ItemStack getTheItem();

    @Inject(method = "canPlaceItem", at = @At("RETURN"), cancellable = true)
    private void etched$acceptAlbumCover(int slot, ItemStack stack, CallbackInfoReturnable<Boolean> result) {
        if (!result.getReturnValueZ() && slot == 0 && getTheItem().isEmpty() && stack.getItem() instanceof AlbumCoverItem) {
            result.setReturnValue(true);
        }
    }

    @WrapOperation(method = {"setTheItem", "loadAdditional"}, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/JukeboxSong;fromStack(Lnet/minecraft/core/HolderLookup$Provider;Lnet/minecraft/world/item/ItemStack;)Ljava/util/Optional;"))
    private Optional<Holder<JukeboxSong>> etched$resolveSong(HolderLookup.Provider lookup, ItemStack stack,
            Operation<Optional<Holder<JukeboxSong>>> original) {
        if (LocalRecordPlayback.handles(stack)) {
            return LocalRecordPlayback.serverSong(stack, lookup).map(Holder::direct);
        }
        return original.call(lookup, stack);
    }

    @Inject(method = "getComparatorOutput", at = @At("HEAD"), cancellable = true)
    private void etched$recordSignal(CallbackInfoReturnable<Integer> result) {
        var stack = getTheItem();
        if (stack.has(DataComponents.JUKEBOX_PLAYABLE)) return;
        if (stack.getItem() instanceof AlbumCoverItem || stack.getItem() instanceof EtchedMusicDiscItem disc
                && disc.getMusic(stack).stream().flatMap(java.util.Arrays::stream).anyMatch(t -> TrackData.localSoundId(t.url()) != null || TrackData.remoteUrl(t.url()) != null)) result.setReturnValue(15);
    }

    @WrapOperation(method = "setTheItem", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/item/JukeboxSongPlayer;play(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/Holder;)V"))
    private void etched$startSong(JukeboxSongPlayer player, LevelAccessor level, Holder<JukeboxSong> song,
            Operation<Void> original) {
        var stack = getTheItem();
        if (!(level instanceof ServerLevel server) || !LocalRecordPlayback.handles(stack)) {
            original.call(player, level, song);
            return;
        }
        // Vanilla's start event carries a registry index. An engraved sound can exist only in a client resource pack.
        player.setSongWithoutPlaying(song, 0);
        BlockPos pos = ((JukeboxBlockEntity)(Object)this).getBlockPos();
        CustomPacketPayload payload;
        Optional<TrackData> remote = stack.getItem() instanceof EtchedMusicDiscItem disc ? disc.singleRemoteTrack(stack) : Optional.empty();
        if (remote.isPresent()) {
            payload = new PlayRemoteRecordPacket(pos, remote.get().url(), song.value().description());
        } else if (LocalRecordPlayback.usesQueue(stack)) {
            var tracks = LocalRecordPlayback.tracksInSlot(stack, server.registryAccess()).toList();
            payload = tracks.stream().anyMatch(track -> track.remoteUrl().isPresent())
                    ? new PlayMixedAlbumPacket(pos, tracks)
                    : new PlayLocalAlbumPacket(pos, tracks.stream().map(AlbumTrack::song).toList());
        } else {
            payload = new PlayLocalRecordPacket(pos, song.value());
        }
        PacketDistributor.sendToPlayersNear(server, null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                64, payload);
        onSongChanged();
    }
}
