package gg.moonflower.etched.common.item;

import gg.moonflower.etched.neoforge.Etched;
import gg.moonflower.etched.common.menu.AlbumCoverMenu;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.stats.Stats;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemUtils;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

public class AlbumCoverItem extends Item {
    public static final int MAX_RECORDS = 9;

    public AlbumCoverItem(Properties properties) {
        super(properties);
    }

    public static List<ItemStack> getRecords(ItemStack cover) {
        if (!cover.is(Etched.ALBUM_COVER.get())) return List.of();
        return cover.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY)
                .nonEmptyStream().limit(MAX_RECORDS).toList();
    }

    public static void setRecords(ItemStack cover, Collection<ItemStack> records) {
        if (!cover.is(Etched.ALBUM_COVER.get())) return;
        var contents = records.stream().filter(stack -> !stack.isEmpty()).limit(MAX_RECORDS).toList();
        if (contents.isEmpty()) cover.remove(DataComponents.CONTAINER);
        else cover.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(contents));
    }

    public static Optional<ItemStack> getCoverStack(ItemStack cover) {
        if (!cover.is(Etched.ALBUM_COVER.get())) return Optional.empty();
        return cover.getOrDefault(Etched.COVER_RECORD.get(), ItemContainerContents.EMPTY).nonEmptyStream().findFirst();
    }

    @Override
    public boolean canGrindstoneRepair(ItemStack stack) {
        return getCoverStack(stack).isPresent();
    }

    public static void setCover(ItemStack cover, ItemStack record) {
        if (!cover.is(Etched.ALBUM_COVER.get())) return;
        if (record.isEmpty()) cover.remove(Etched.COVER_RECORD.get());
        else cover.set(Etched.COVER_RECORD.get(), ItemContainerContents.fromItems(List.of(record)));
    }

    public static boolean isValidRecord(ItemStack stack) {
        if (stack.is(Etched.ALBUM_COVER.get())) return false;
        if (stack.getItem() instanceof EtchedMusicDiscItem disc) return disc.getTrackCount(stack) > 0;
        return stack.has(DataComponents.JUKEBOX_PLAYABLE);
    }

    private static void add(ItemStack cover, List<ItemStack> records, ItemStack source) {
        records.add(source.split(1));
        setRecords(cover, records);
        if (getCoverStack(cover).isEmpty()) setCover(cover, records.getFirst());
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack cover, Slot slot, ClickAction action, Player player) {
        if (Etched.USE_ALBUM_COVER_MENU.get() || action != ClickAction.SECONDARY || cover.getCount() != 1) return false;
        var records = new ArrayList<>(getRecords(cover));
        if (slot.getItem().isEmpty()) {
            if (!records.isEmpty()) {
                ItemStack record = records.getLast();
                int count = record.getCount();
                ItemStack remainder = slot.safeInsert(record);
                if (remainder.getCount() < count) {
                    records.removeLast();
                    if (!remainder.isEmpty()) records.add(remainder);
                    setRecords(cover, records);
                    playSound(player, SoundEvents.BUNDLE_REMOVE_ONE);
                }
            }
        } else if (records.size() < MAX_RECORDS && isValidRecord(slot.getItem())) {
            ItemStack taken = slot.safeTake(1, 1, player);
            if (!taken.isEmpty()) {
                add(cover, records, taken);
                playSound(player, SoundEvents.BUNDLE_INSERT);
            }
        }
        return true;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack cover, ItemStack cursor, Slot slot, ClickAction action,
                                           Player player, SlotAccess access) {
        if (Etched.USE_ALBUM_COVER_MENU.get() || action != ClickAction.SECONDARY || cover.getCount() != 1 || !slot.allowModification(player)) return false;
        var records = new ArrayList<>(getRecords(cover));
        if (cursor.isEmpty()) {
            if (!records.isEmpty() && access.set(records.getLast())) {
                records.removeLast();
                setRecords(cover, records);
                playSound(player, SoundEvents.BUNDLE_REMOVE_ONE);
            }
        } else if (records.size() < MAX_RECORDS && isValidRecord(cursor)) {
            add(cover, records, cursor);
            playSound(player, SoundEvents.BUNDLE_INSERT);
        }
        return true;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        return LocalRecordPlayback.insert(context);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack cover = player.getItemInHand(hand);
        if (!player.isSecondaryUseActive()) {
            if (!Etched.USE_ALBUM_COVER_MENU.get()) return InteractionResultHolder.fail(cover);
            if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(cover);
            if (player instanceof ServerPlayer serverPlayer) {
                int slot = player.getInventory().selected;
                serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new AlbumCoverMenu(id, inventory, slot), cover.getHoverName()));
                player.awardStat(Stats.ITEM_USED.get(this));
            }
            return InteractionResultHolder.sidedSuccess(cover, level.isClientSide());
        }
        if (!cover.has(DataComponents.CONTAINER)) return InteractionResultHolder.pass(cover);
        var records = getRecords(cover);
        cover.remove(DataComponents.CONTAINER);
        if (player instanceof ServerPlayer) records.forEach(player.getInventory()::placeItemBackInInventory);
        playSound(player, SoundEvents.BUNDLE_DROP_CONTENTS);
        player.awardStat(Stats.ITEM_USED.get(this));
        return InteractionResultHolder.sidedSuccess(cover, level.isClientSide());
    }

    @Override
    public void onDestroyed(ItemEntity entity) {
        ItemStack cover = entity.getItem();
        var records = getRecords(cover);
        cover.remove(DataComponents.CONTAINER);
        ItemUtils.onContainerDestroyed(entity, records);
    }

    @Override
    public void appendHoverText(ItemStack cover, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        for (ItemStack record : getRecords(cover)) {
            if (record.has(DataComponents.JUKEBOX_PLAYABLE)) {
                record.addToTooltip(DataComponents.JUKEBOX_PLAYABLE, context, lines::add, flag);
            } else if (record.getItem() instanceof EtchedMusicDiscItem disc) {
                disc.appendHoverText(record, context, lines, flag);
            }
        }
    }

    private static void playSound(Player player, SoundEvent sound) {
        player.playSound(sound, 0.8F, 0.8F + player.getRandom().nextFloat() * 0.4F);
    }
}
