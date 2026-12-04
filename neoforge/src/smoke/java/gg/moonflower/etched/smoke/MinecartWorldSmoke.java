package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.entity.MinecartJukebox;
import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.CraftingMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayerFactory;

final class MinecartWorldSmoke {
    static void run(ServerLevel level) {
        // Entity queries need a tracked chunk. On a fresh seed (25, 2) can be far from spawn.
        var spawn = level.getSharedSpawnPos();
        var pos = new BlockPos(spawn.getX(), level.getMaxBuildHeight() - 8, spawn.getZ());
        level.setBlockAndUpdate(pos.below(), Blocks.STONE.defaultBlockState());
        level.setBlockAndUpdate(pos, Blocks.RAIL.defaultBlockState());
        var player = FakePlayerFactory.getMinecraft(level);
        var menu = new CraftingMenu(1, player.getInventory(), ContainerLevelAccess.create(level, pos));
        menu.getSlot(1).set(Items.JUKEBOX.getDefaultInstance());
        menu.getSlot(4).set(Items.MINECART.getDefaultInstance());
        menu.clicked(0, 0, ClickType.PICKUP, player);
        var cartItem = menu.getCarried();
        check(cartItem.is(Etched.JUKEBOX_MINECART.get()) && menu.getSlot(1).getItem().isEmpty()
                && menu.getSlot(4).getItem().isEmpty(), "cart recipe");
        var name = Component.literal("On the rails");
        cartItem.set(DataComponents.CUSTOM_NAME, name);
        player.setItemInHand(InteractionHand.MAIN_HAND, cartItem);
        check(cartItem.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, TableWorldSmoke.hit(pos))).consumesAction()
                && cartItem.isEmpty(), "placement");
        var carts = level.getEntitiesOfClass(MinecartJukebox.class, new AABB(pos).inflate(1));
        check(carts.size() == 1 && name.equals(carts.getFirst().getCustomName()), "named cart on the rail");
        var cart = carts.getFirst();
        var disc = new ItemStack(Items.MUSIC_DISC_CAT);
        disc.set(DataComponents.CUSTOM_NAME, Component.literal("Cart copy"));
        check(cart.canPlaceItemThroughFace(0, disc, Direction.UP)
                && !cart.canPlaceItemThroughFace(0, Items.STONE.getDefaultInstance(), Direction.UP), "hopper admission");
        player.setItemInHand(InteractionHand.MAIN_HAND, disc.copy());
        check(cart.interact(player, InteractionHand.MAIN_HAND).consumesAction() && player.getMainHandItem().isEmpty()
                && ItemStack.matches(cart.getItem(0), disc), "insert disc");
        var restored = Etched.JUKEBOX_CART_TYPE.get().create(level);
        restored.load(cart.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
        check(ItemStack.matches(restored.removeItem(0, 1), disc) && restored.isEmpty(), "restore and extract disc");
        check(cart.interact(player, InteractionHand.MAIN_HAND).consumesAction() && cart.isEmpty(), "eject");
        var drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2), entity -> ItemStack.matches(entity.getItem(), disc));
        check(drops.size() == 1, "one intact ejected record");
        drops.getFirst().discard();
        cart.setItem(0, disc);
        cart.destroy(Etched.JUKEBOX_MINECART.get());
        var items = level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2));
        check(items.stream().filter(item -> ItemStack.matches(item.getItem(), disc)).count() == 1
                && items.stream().filter(item -> item.getItem().is(Etched.JUKEBOX_MINECART.get())).count() == 1, "cart and contents dropped once");
        items.forEach(ItemEntity::discard);
    }

    private static void check(boolean valid, String message) {
        if (!valid) throw new AssertionError("Jukebox minecart: " + message);
    }
}
