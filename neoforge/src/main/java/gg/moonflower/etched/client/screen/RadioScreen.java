package gg.moonflower.etched.client.screen;

import gg.moonflower.etched.client.radio.RadioClientRuntime;
import gg.moonflower.etched.common.menu.RadioMenu;
import gg.moonflower.etched.common.network.play.SetRadioStationPacket;
import gg.moonflower.etched.common.radio.RadioUrlValidator;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

public final class RadioScreen extends AbstractContainerScreen<RadioMenu> {
    private static final ResourceLocation BACKGROUND = ResourceLocation.parse("etched:textures/gui/radio_background.png");
    private static final ResourceLocation URL_FIELD = ResourceLocation.parse("etched:textures/gui/radio_url_active.png");
    private final RadioClientRuntime history = RadioClientRuntime.getInstance();
    private RadioHistoryList historyList;
    private Button clearHistory;
    private EditBox url;
    private Button play;
    private Button stop;
    private RadioUrlValidator.Result validation;

    public RadioScreen(RadioMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageWidth = 256;
        imageHeight = 180;
    }

    @Override
    protected void init() {
        String selected = historyList == null ? null : historyList.selectedStation();
        double scroll = historyList == null ? 0 : historyList.getScrollAmount();
        boolean historyFocused = historyList != null && getFocused() == historyList;
        super.init();
        String draft = url == null ? menu.initialUrl() : url.getValue();
        url = new EditBox(font, leftPos + 10, topPos + 21, 234, 16, Component.translatable("container.etched.radio.url"));
        url.setBordered(false);
        url.setTextColor(-1);
        url.setMaxLength(RadioUrlValidator.MAX_LENGTH);
        url.setValue(draft);
        validation = RadioUrlValidator.validate(draft);
        addRenderableWidget(url);
        historyList = addRenderableWidget(new RadioHistoryList(minecraft, font, leftPos + 8, topPos + 72, 240, 74,
                history.currentEntries(), url::setValue, station -> {
                    if (history.removeCurrentHistoryEntry(station)) refreshHistory();
                }));
        historyList.restoreView(selected, scroll);
        if (historyFocused) setFocused(historyList);
        else setInitialFocus(url);
        clearHistory = addRenderableWidget(Button.builder(Component.translatable("screen.etched.radio.history.clear"),
                button -> {
                    if (history.clearCurrentHistory()) refreshHistory();
                }).bounds(leftPos + 188, topPos + 52, 60, 14).build());
        refreshHistory();

        play = addRenderableWidget(Button.builder(Component.translatable("screen.etched.radio.play"),
                button -> sendStation(validation.normalized())).bounds(leftPos + 14, topPos + 152, 72, 20).build());
        stop = addRenderableWidget(Button.builder(Component.translatable("screen.etched.radio.stop"),
                button -> sendStation("")).bounds(leftPos + 92, topPos + 152, 72, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("screen.etched.radio.close"),
                button -> onClose()).bounds(leftPos + 170, topPos + 152, 72, 20).build());
        url.setResponder(value -> {
            validation = RadioUrlValidator.validate(value);
            updateButtons();
        });
        updateButtons();
    }

    private void sendStation(String station) {
        if (menu.pos() != null) {
            var dimension = minecraft.player.level().dimension();
            if (station.isEmpty()) history.cancelExpectedStation(dimension, menu.pos());
            else history.expectStation(dimension, menu.pos(), station);
        }
        PacketDistributor.sendToServer(new SetRadioStationPacket(menu.containerId, station));
    }

    private void updateButtons() {
        play.active = !menu.manuallyEnabled() && menu.canStart() && validation.valid() && !validation.normalized().isEmpty();
        stop.active = menu.manuallyEnabled();
    }

    @Override
    protected void containerTick() {
        updateButtons();
        refreshHistory();
    }

    private void refreshHistory() {
        var entries = history.currentEntries();
        if (!entries.equals(historyList.stations())) historyList.replaceStations(entries);
        clearHistory.active = !entries.isEmpty();
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        historyList.tooltipAt(mouseX, mouseY).ifPresent(station -> {
            String tooltip = station.length() > 512 ? station.substring(0, 512) + "..." : station;
            graphics.renderTooltip(font, font.split(Component.literal(tooltip), 240), mouseX, mouseY);
        });
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (url.isFocused() && key != GLFW.GLFW_KEY_ESCAPE && key != GLFW.GLFW_KEY_TAB) {
            url.keyPressed(key, scanCode, modifiers);
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.blit(BACKGROUND, leftPos, topPos, 0, 0, imageWidth, imageHeight, imageWidth, imageHeight);
        graphics.blit(URL_FIELD, leftPos + 8, topPos + 18, 0, 0, 240, 14, 240, 14);
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        graphics.drawString(font, title, titleLabelX, titleLabelY, 0xD8A066, false);
        graphics.drawString(font, Component.translatable("screen.etched.radio.history"), 8, 59, 0xD8A066, false);
        if (!validation.valid()) {
            graphics.drawString(font, Component.translatable("screen.etched.radio.error.invalid_url"), 8, 41, 0xFF5555, false);
        }
    }
}
