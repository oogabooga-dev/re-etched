package gg.moonflower.etched.common.blockentity;

import gg.moonflower.etched.common.block.RadioBlock;
import gg.moonflower.etched.common.menu.RadioMenu;
import gg.moonflower.etched.common.radio.RadioConfiguration;
import gg.moonflower.etched.common.radio.RadioClientBridge;
import gg.moonflower.etched.common.radio.RadioUrlValidator;
import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Clearable;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

public final class RadioBlockEntity extends BlockEntity implements Clearable, MenuProvider {
    private final RadioControlState control = new RadioControlState();

    public RadioBlockEntity(BlockPos pos, BlockState state) {
        super(Etched.RADIO_BE.get(), pos, state);
    }

    @Override
    public Component getDisplayName() { return Component.translatable("container.etched.radio"); }

    @Override
    public AbstractContainerMenu createMenu(int id, Inventory inventory, Player player) {
        return new RadioMenu(id, this);
    }

    @Override
    public void writeClientSideData(AbstractContainerMenu menu, RegistryFriendlyByteBuf data) {
        String station = getUrl();
        data.writeUtf(station != null && station.length() <= RadioUrlValidator.MAX_LENGTH ? station : "", RadioUrlValidator.MAX_LENGTH);
        data.writeBoolean(isManuallyEnabled());
        data.writeBlockPos(worldPosition);
    }

    @Nullable
    public String getUrl() { return control.storedUrl(); }

    public void setUrl(String url) {
        if (control.apply(url)) stateChanged();
    }

    public boolean isManuallyEnabled() { return control.enabled(); }

    public boolean isConfiguredAndEnabled() {
        return configuration().isEnabled();
    }

    public static void tick(Level level, BlockPos pos, BlockState state, RadioBlockEntity radio) {
        RadioClientBridge.tick(level, pos, radio.configuration());
    }

    private RadioConfiguration configuration() {
        return new RadioConfiguration(control.activeUrl(), getBlockState().getValue(RadioBlock.POWERED));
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
        if (level != null && level.isClientSide) RadioClientBridge.update(level, worldPosition, configuration());
    }

    @Override
    public void setRemoved() {
        if (level != null) RadioClientBridge.remove(level, worldPosition);
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        if (level != null) RadioClientBridge.remove(level, worldPosition);
        super.onChunkUnloaded();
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
