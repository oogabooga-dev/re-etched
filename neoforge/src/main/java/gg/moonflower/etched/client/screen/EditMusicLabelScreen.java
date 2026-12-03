package gg.moonflower.etched.client.screen;

import com.mojang.blaze3d.systems.RenderSystem;
import gg.moonflower.etched.common.item.ComplexMusicLabelItem;
import gg.moonflower.etched.common.item.MusicLabelItem;
import gg.moonflower.etched.common.item.SimpleMusicLabelItem;
import net.neoforged.neoforge.network.PacketDistributor;
import gg.moonflower.etched.common.network.play.ServerboundEditMusicLabelPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;

public class EditMusicLabelScreen extends Screen {

    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath("etched", "textures/gui/edit_music_label.png");
    private static final ResourceLocation LABEL = ResourceLocation.fromNamespaceAndPath("etched", "textures/gui/label.png");
    private static final Component TITLE_COMPONENT = Component.translatable("screen.etched.edit_music_label.title");
    private static final Component AUTHOR_COMPONENT = Component.translatable("screen.etched.edit_music_label.author");

    private final InteractionHand hand;
    private final ItemStack labelStack;
    private final int imageWidth = 176;
    private final int imageHeight = 139;

    private Button doneButton;
    private EditBox title;
    private EditBox author;

    public EditMusicLabelScreen(InteractionHand hand, ItemStack stack) {
        super(TITLE_COMPONENT);
        this.hand = hand;
        this.labelStack = stack;
    }

    @Override
    protected void init() {
        int leftPos = (this.width - this.imageWidth) / 2;
        int topPos = (this.height - this.imageHeight) / 2;

        this.doneButton = Button.builder(CommonComponents.GUI_DONE, button -> {
            this.saveChanges();
            this.minecraft.setScreen(null);
        }).bounds(leftPos, topPos + this.imageHeight + 5, this.imageWidth, 20).build();
        this.addRenderableWidget(this.doneButton);

        this.title = new EditBox(this.font, leftPos + 10, topPos + 91, 154, 10, TITLE_COMPONENT);
        this.title.setTextColorUneditable(-1);
        this.title.setTextColor(-1);
        this.title.setMaxLength(ServerboundEditMusicLabelPacket.MAX_LENGTH);
        this.title.setValue(SimpleMusicLabelItem.getTitle(this.labelStack));
        this.title.setBordered(false);
        this.title.setCanLoseFocus(true);
        this.title.setFocused(true);
        this.setFocused(this.title);

        this.author = new EditBox(this.font, leftPos + 10, topPos + 121, 154, 10, AUTHOR_COMPONENT);
        this.author.setTextColorUneditable(-1);
        this.author.setTextColor(-1);
        this.author.setMaxLength(ServerboundEditMusicLabelPacket.MAX_LENGTH);
        this.author.setValue(SimpleMusicLabelItem.getAuthor(this.labelStack));
        this.author.setBordered(false);
        this.author.setCanLoseFocus(true);

        this.title.setResponder(value -> updateDoneButton());
        this.author.setResponder(value -> updateDoneButton());
        updateDoneButton();
        this.addRenderableWidget(this.title);
        this.addRenderableWidget(this.author);
    }

    private void updateDoneButton() {
        this.doneButton.active = !this.title.getValue().isEmpty() && !this.author.getValue().isEmpty();
    }

    @Override
    public void resize(Minecraft minecraft, int i, int j) {
        String title = this.title.getValue();
        String author = this.author.getValue();

        boolean titleFocused = this.title.isFocused();
        boolean authorFocused = this.author.isFocused();

        super.resize(minecraft, i, j);
        this.title.setValue(title);
        this.title.setFocused(titleFocused);
        this.author.setValue(author);
        this.author.setFocused(authorFocused);
        if (titleFocused) this.setFocused(this.title);
        else if (authorFocused) this.setFocused(this.author);
        else this.setFocused(this.doneButton);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.renderBackground(graphics, mouseX, mouseY, partialTick);
        int leftPos = (this.width - this.imageWidth) / 2;
        int topPos = (this.height - this.imageHeight) / 2;

        graphics.blit(TEXTURE, leftPos, topPos, 0, 0, this.imageWidth, this.imageHeight);
        graphics.drawString(this.font, TITLE_COMPONENT, leftPos + 7, topPos + 77, 4210752, false);
        graphics.drawString(this.font, AUTHOR_COMPONENT, leftPos + 7, topPos + 77 + 30, 4210752, false);

        int primaryLabelColor = 0xFFFFFF;
        int secondaryLabelColor = primaryLabelColor;
        if (this.labelStack.getItem() instanceof MusicLabelItem) {
            primaryLabelColor = MusicLabelItem.getLabelColor(this.labelStack);
            secondaryLabelColor = primaryLabelColor;
        } else if (this.labelStack.getItem() instanceof ComplexMusicLabelItem) {
            primaryLabelColor = ComplexMusicLabelItem.getPrimaryColor(this.labelStack);
            secondaryLabelColor = ComplexMusicLabelItem.getSecondaryColor(this.labelStack);
        }

        RenderSystem.setShaderColor((float) (primaryLabelColor >> 16 & 255) / 255.0F, (float) (primaryLabelColor >> 8 & 255) / 255.0F, (float) (primaryLabelColor & 255) / 255.0F, 1.0F);
        graphics.blit(LABEL, leftPos, topPos, 0, 0, this.imageWidth, 70);

        RenderSystem.setShaderColor((float) (secondaryLabelColor >> 16 & 255) / 255.0F, (float) (secondaryLabelColor >> 8 & 255) / 255.0F, (float) (secondaryLabelColor & 255) / 255.0F, 1.0F);
        graphics.blit(LABEL, leftPos, topPos, 0, 70, this.imageWidth, 70);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    private void saveChanges() {
        String author = this.author.getValue().trim();
        String title = this.title.getValue().trim();

        SimpleMusicLabelItem.setTitle(this.labelStack, title);
        SimpleMusicLabelItem.setAuthor(this.labelStack, author);

        int slot = this.hand == InteractionHand.MAIN_HAND ? this.minecraft.player.getInventory().selected : Inventory.SLOT_OFFHAND;
        PacketDistributor.sendToServer(new ServerboundEditMusicLabelPacket(slot, author, title));
    }
}
