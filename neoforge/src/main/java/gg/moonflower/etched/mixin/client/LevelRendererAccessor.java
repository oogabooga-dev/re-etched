package gg.moonflower.etched.mixin.client;

import java.util.Map;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(LevelRenderer.class)
public interface LevelRendererAccessor {
    @Invoker("notifyNearbyEntities")
    void etched$notifyNearbyEntities(Level level, BlockPos pos, boolean playing);

    @Accessor("playingJukeboxSongs")
    Map<BlockPos, SoundInstance> etched$playingJukeboxSongs();
}
