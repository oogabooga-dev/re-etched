package gg.moonflower.etched.common.item;

import gg.moonflower.etched.common.menu.BoomboxMenu;
import gg.moonflower.etched.neoforge.Etched;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.stats.Stats;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Unit;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.SlotAccess;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ClickAction;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.Level;

public final class BoomboxItem extends Item {
    public BoomboxItem(Properties properties) {
        super(properties);
    }

    public static ItemStack getRecord(ItemStack boombox) {
        if (!(boombox.getItem() instanceof BoomboxItem)) return ItemStack.EMPTY;
        return boombox.getOrDefault(DataComponents.CONTAINER, ItemContainerContents.EMPTY).copyOne();
    }

    public static void setRecord(ItemStack boombox, ItemStack record) {
        if (record.isEmpty()) boombox.remove(DataComponents.CONTAINER);
        else boombox.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(List.of(record)));
    }

    public static boolean accepts(ItemStack stack) {
        return stack.getItem() instanceof EtchedMusicDiscItem || stack.getItem() instanceof AlbumCoverItem
                || (!(stack.getItem() instanceof BoomboxItem) && stack.has(DataComponents.JUKEBOX_PLAYABLE));
    }

    public static boolean isPaused(ItemStack boombox) {
        return boombox.getItem() instanceof BoomboxItem && boombox.has(Etched.BOOMBOX_PAUSED.get());
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var boombox = player.getItemInHand(hand);
        if (!player.isSecondaryUseActive()) {
            if (!Etched.USE_BOOMBOX_MENU.get()) return InteractionResultHolder.fail(boombox);
            if (hand != InteractionHand.MAIN_HAND) return InteractionResultHolder.pass(boombox);
            if (player instanceof ServerPlayer serverPlayer) {
                int slot = player.getInventory().selected;
                serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, owner) -> new BoomboxMenu(id, inventory, slot),
                        boombox.getHoverName()));
                player.awardStat(Stats.ITEM_USED.get(this));
            }
            return InteractionResultHolder.sidedSuccess(boombox, level.isClientSide);
        }
        if (isPaused(boombox)) boombox.remove(Etched.BOOMBOX_PAUSED.get());
        else boombox.set(Etched.BOOMBOX_PAUSED.get(), Unit.INSTANCE);
        return InteractionResultHolder.sidedSuccess(boombox, level.isClientSide);
    }

    @Override
    public boolean overrideStackedOnOther(ItemStack boombox, Slot slot, ClickAction action, Player player) {
        if (Etched.USE_BOOMBOX_MENU.get() || action != ClickAction.SECONDARY || boombox.getCount() != 1) return false;
        var record = getRecord(boombox);
        if (slot.getItem().isEmpty()) {
            int count = record.getCount();
            var remainder = slot.safeInsert(record);
            if (remainder.getCount() < count) {
                setRecord(boombox, remainder);
                playSound(player, SoundEvents.BUNDLE_REMOVE_ONE);
            }
        } else if (record.isEmpty() && accepts(slot.getItem())) {
            var taken = slot.safeTake(1, 1, player);
            if (!taken.isEmpty()) {
                setRecord(boombox, taken);
                playSound(player, SoundEvents.BUNDLE_INSERT);
            }
        }
        return true;
    }

    @Override
    public boolean overrideOtherStackedOnMe(ItemStack boombox, ItemStack cursor, Slot slot, ClickAction action,
                                          Player player, SlotAccess access) {
        if (Etched.USE_BOOMBOX_MENU.get() || action != ClickAction.SECONDARY || boombox.getCount() != 1 || !slot.allowModification(player)) return false;
        var record = getRecord(boombox);
        if (cursor.isEmpty()) {
            if (!record.isEmpty() && access.set(record)) {
                setRecord(boombox, ItemStack.EMPTY);
                playSound(player, SoundEvents.BUNDLE_REMOVE_ONE);
            }
        } else if (record.isEmpty() && accepts(cursor)) {
            setRecord(boombox, cursor.split(1));
            playSound(player, SoundEvents.BUNDLE_INSERT);
        }
        return true;
    }

    private static void playSound(Player player, SoundEvent sound) {
        player.playSound(sound, 0.8F, 0.8F + player.getRandom().nextFloat() * 0.4F);
    }

    @Override
    public void appendHoverText(ItemStack boombox, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.etched.boombox.pause", Component.keybind("key.sneak"),
                Component.keybind("key.use")).withStyle(ChatFormatting.GRAY));
        var record = getRecord(boombox);
        var details = new ArrayList<Component>();
        if (record.has(DataComponents.JUKEBOX_PLAYABLE)) {
            record.addToTooltip(DataComponents.JUKEBOX_PLAYABLE, context, details::add, flag);
        } else if (record.getItem() instanceof EtchedMusicDiscItem || record.getItem() instanceof AlbumCoverItem) {
            record.getItem().appendHoverText(record, context, details, flag);
        }
        if (!details.isEmpty()) {
            lines.add(Component.empty());
            lines.add(Component.translatable("item.etched.boombox.records"));
            lines.addAll(details);
        }
        if (isPaused(boombox)) lines.add(Component.translatable("item.etched.boombox.paused").withStyle(ChatFormatting.YELLOW));
    }
}
