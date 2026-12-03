package gg.moonflower.etched.common.blockentity;

import gg.moonflower.etched.common.block.RadioBlock;
import gg.moonflower.etched.common.radio.RadioConfiguration;
import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.Clearable;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class RadioBlockEntity extends BlockEntity implements Clearable {
    private final RadioControlState control = new RadioControlState();

    public RadioBlockEntity(BlockPos pos, BlockState state) {
        super(Etched.RADIO_BE.get(), pos, state);
    }

    @Nullable
    public String getUrl() { return control.storedUrl(); }

    public void setUrl(String url) {
        if (control.apply(url)) stateChanged();
    }

    public boolean isManuallyEnabled() { return control.enabled(); }

    public boolean isConfiguredAndEnabled() {
        return new RadioConfiguration(control.activeUrl(), getBlockState().getValue(RadioBlock.POWERED)).isEnabled();
    }

    @Override
    public void clearContent() {
        if (control.clear()) stateChanged();
    }

    private void stateChanged() {
        setChanged();
        if (level != null && !level.isClientSide) {
            var state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_CLIENTS);
        }
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        control.load(tag);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        control.save(tag);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        control.save(tag);
        // NeoForge ignores an empty update packet. Send an explicit reset for a cleared station.
        if (tag.isEmpty()) tag.putString("StoredUrl", "");
        return tag;
    }

    @Override
    public ClientboundBlockEntityDataPacket getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
