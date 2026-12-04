package gg.moonflower.etched.common.entity;

import gg.moonflower.etched.common.item.BoomboxItem;
import gg.moonflower.etched.common.item.LocalRecordPlayback;
import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.stats.Stats;
import net.minecraft.server.level.ServerLevel;
import java.util.List;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.AbstractMinecart;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.JukeboxBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * @author Ocelot
 */
public class MinecartJukebox extends AbstractMinecart implements WorldlyContainer {

    private static final EntityDataAccessor<ItemStack> RECORD = SynchedEntityData.defineId(MinecartJukebox.class, EntityDataSerializers.ITEM_STACK);
    private static final byte START = 70, REPLAY = 71, STOP = 72;
    private static final int[] SLOTS = {0};

    private boolean playbackRequested;
    private boolean replacePlayback;

    public MinecartJukebox(EntityType<?> entityType, Level level) {
        super(entityType, level);
    }

    public MinecartJukebox(Level level, double d, double e, double f) {
        super(Etched.JUKEBOX_CART_TYPE.get(), level, d, e, f);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder data) {
        super.defineSynchedData(data);
        data.define(RECORD, ItemStack.EMPTY);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        ItemStack stack = player.getItemInHand(hand);
        if (!isEmpty()) {
            if (!this.level().isClientSide()) {
                ItemStack itemStack = getItem(0);
                if (!itemStack.isEmpty()) {
                    this.clearContent();
                    ItemEntity itemEntity = new ItemEntity(this.level(), this.getX(), this.getY() + 0.8, this.getZ(), itemStack.copy());
                    itemEntity.setDefaultPickUpDelay();
                    this.level().addFreshEntity(itemEntity);
                }
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide());
        } else if (BoomboxItem.accepts(stack)) {
            if (!this.level().isClientSide()) {
                this.setItem(0, stack.copyWithCount(1));
                stack.shrink(1);
                player.awardStat(Stats.PLAY_RECORD);
            }
            return InteractionResult.sidedSuccess(this.level().isClientSide());
        }
        return InteractionResult.PASS;
    }

    @Override
    public void activateMinecart(int x, int y, int z, boolean powered) {
        if (!level().isClientSide && !isEmpty()) level().broadcastEntityEvent(this, REPLAY);
    }

    @Override
    public void handleEntityEvent(byte event) {
        if (event == START || event == REPLAY) {
            playbackRequested = true;
            if (event == START) replacePlayback = true;
        } else if (event == STOP) {
            playbackRequested = false;
            replacePlayback = true;
        } else {
            super.handleEntityEvent(event);
        }
    }

    public boolean takePlaybackRequest() {
        if (!playbackRequested || isEmpty()) return false;
        playbackRequested = false;
        return true;
    }

    public boolean takeReplacement() {
        boolean replace = replacePlayback;
        replacePlayback = false;
        return replace;
    }

    @Override
    public void remove(RemovalReason reason) {
        if (!this.level().isClientSide() && reason.shouldDestroy() && this.level().getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
            Containers.dropContents(this.level(), this, this);
        }
        super.remove(reason);
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag nbt) {
        super.addAdditionalSaveData(nbt);
        nbt.putBoolean("HasRecord", !isEmpty());
        if (!isEmpty()) {
            nbt.put("RecordItem", getItem(0).save(registryAccess()));
        }
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag nbt) {
        super.readAdditionalSaveData(nbt);
        entityData.set(RECORD, ItemStack.parseOptional(registryAccess(), nbt.getCompound("RecordItem")));
    }

    @Override
    public BlockState getDefaultDisplayBlockState() {
        return Blocks.JUKEBOX.defaultBlockState().setValue(JukeboxBlock.HAS_RECORD, !isEmpty());
    }

    @Override
    public Item getDropItem() {
        return Etched.JUKEBOX_MINECART.get();
    }

    @Override
    public Type getMinecartType() {
        return Type.SPAWNER;
    }

    @Override
    public int[] getSlotsForFace(Direction side) {
        return SLOTS;
    }

    @Override
    public boolean canPlaceItemThroughFace(int index, ItemStack stack, @Nullable Direction direction) {
        return index == 0 && isEmpty() && LocalRecordPlayback.tracksInSlot(stack, registryAccess()).findAny().isPresent();
    }

    @Override
    public boolean canTakeItemThroughFace(int index, ItemStack stack, Direction direction) {
        return true;
    }

    @Override
    public int getContainerSize() {
        return 1;
    }

    @Override
    public boolean isEmpty() {
        return entityData.get(RECORD).isEmpty();
    }

    @Override
    public ItemStack getItem(int index) {
        return index == 0 ? entityData.get(RECORD) : ItemStack.EMPTY;
    }

    @Override
    public ItemStack removeItem(int index, int count) {
        if (index != 0) {
            return ItemStack.EMPTY;
        }
        var remaining = getItem(0).copy();
        var split = remaining.split(count);
        if (!split.isEmpty()) setItem(0, remaining);
        return split;
    }

    @Override
    public ItemStack removeItemNoUpdate(int index) {
        return this.removeItem(index, getItem(0).getCount());
    }

    @Override
    public void setItem(int index, ItemStack stack) {
        if (index == 0) {
            entityData.set(RECORD, stack.copyWithCount(1));
            if (level() instanceof ServerLevel server) {
                // A start event can arrive before the entity tracker's next metadata update.
                // Deliver its record on the same connection first, including on direct replacement.
                var record = SynchedEntityData.DataValue.create(RECORD, getItem(0));
                server.getChunkSource().broadcast(this, new ClientboundSetEntityDataPacket(getId(), List.of(record)));
                server.broadcastEntityEvent(this, isEmpty() ? STOP : START);
            }
        }
    }

    @Override
    public boolean stillValid(Player player) {
        return false;
    }

    @Override
    public void clearContent() {
        if (!isEmpty()) {
            this.setItem(0, ItemStack.EMPTY);
        }
    }

    @Override
    public int getMaxStackSize() {
        return 1;
    }

    @Override
    public void setChanged() {
    }
}
