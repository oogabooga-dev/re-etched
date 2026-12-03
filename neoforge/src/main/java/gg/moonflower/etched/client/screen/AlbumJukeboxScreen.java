package gg.moonflower.etched.client.screen;

import gg.moonflower.etched.client.AlbumJukeboxPlayback;
import gg.moonflower.etched.common.menu.AlbumJukeboxMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public final class AlbumJukeboxScreen extends AbstractContainerScreen<AlbumJukeboxMenu> {
    private static final ResourceLocation BACKGROUND = ResourceLocation.withDefaultNamespace("textures/gui/container/dispenser.png");

    public AlbumJukeboxScreen(AlbumJukeboxMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
    }

    @Override
    protected void init() {
        super.init();
        titleLabelX = (imageWidth - font.width(title)) / 2;
        addTrackButton("Last", 34, false);
        addTrackButton("Next", 142, true);
    }

    private void addTrackButton(String label, int center, boolean forward) {
        int width = font.width(label) + 12;
        addRenderableWidget(Button.builder(Component.literal(label), button -> AlbumJukeboxPlayback.skip(menu, forward))
                .bounds(leftPos + center - width / 2, topPos + 33, width, 20).build());
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        var playing = AlbumJukeboxPlayback.nowPlaying(menu);
        if (playing != null) {
            var slot = menu.getSlot(playing.slot());
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            graphics.fill(x, y, x + 16, y + 16, 0x3CF6FF00);
        }
    }

    @Override
    protected List<Component> getTooltipFromContainerItem(ItemStack stack) {
        var tooltip = super.getTooltipFromContainerItem(stack);
        var playing = AlbumJukeboxPlayback.nowPlaying(menu);
        if (playing == null || hoveredSlot != menu.getSlot(playing.slot())) return tooltip;
        var result = new ArrayList<>(tooltip);
        result.add(Component.translatable("screen.etched.album_jukebox.now_playing").withStyle(ChatFormatting.YELLOW)
                .append(": ").append(playing.title()).append(" (" + playing.number() + "/" + playing.total() + ")"));
        return result;
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
