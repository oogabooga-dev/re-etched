package gg.moonflower.etched.common.menu;

import gg.moonflower.etched.common.blockentity.RadioBlockEntity;
import gg.moonflower.etched.common.radio.RadioUrlValidator;
import gg.moonflower.etched.neoforge.Etched;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

public final class RadioMenu extends AbstractContainerMenu {
    @Nullable private final RadioBlockEntity radio;
    private final String initialUrl;
    @Nullable private final BlockPos pos;
    private final DataSlot enabled = addDataSlot(DataSlot.standalone());
    private final DataSlot startsLeft = addDataSlot(DataSlot.standalone());
    private final UrlSubmission submission = new UrlSubmission();

    public RadioMenu(int id, Inventory inventory, RegistryFriendlyByteBuf data) {
        this(id, null, data.readUtf(RadioUrlValidator.MAX_LENGTH), data.readBoolean(), data.isReadable() ? data.readBlockPos() : null);
    }

    public RadioMenu(int id, RadioBlockEntity radio) {
        this(id, radio, "", radio.isManuallyEnabled(), radio.getBlockPos());
    }

    private RadioMenu(int id, @Nullable RadioBlockEntity radio, String initialUrl, boolean enabled, @Nullable BlockPos pos) {
        super(Etched.RADIO_MENU.get(), id);
        this.radio = radio;
        this.pos = pos;
        this.initialUrl = initialUrl;
        this.enabled.set(enabled ? 1 : 0);
        startsLeft.set(UrlSubmission.MAX_COMMANDS);
    }

    @Nullable public BlockPos pos() { return pos; }
    public String initialUrl() { return initialUrl; }
    public boolean manuallyEnabled() { return enabled.get() != 0; }
    public boolean canStart() { return startsLeft.get() > 0; }

    @Override
    public boolean stillValid(Player player) {
        return radio == null || (player.level() == radio.getLevel() && Container.stillValidBlockEntity(radio, player));
    }

    @Override
    public ItemStack quickMoveStack(Player player, int slot) { return ItemStack.EMPTY; }

    public void submitUrl(String url) {
        if (radio != null) submission.submit(url, radio::setUrl);
    }

    @Override
    public void broadcastChanges() {
        if (radio != null) {
            enabled.set(radio.isManuallyEnabled() ? 1 : 0);
            startsLeft.set(UrlSubmission.MAX_COMMANDS - submission.commands);
        }
        super.broadcastChanges();
    }

    static final class UrlSubmission {

        static final int MAX_COMMANDS = 32;

        private int commands;

        boolean submit(String url, Consumer<String> consumer) {
            RadioUrlValidator.Result validation = RadioUrlValidator.validate(url);
            if (!validation.valid()) {
                return false;
            }
            if (validation.normalized().isEmpty()) {
                consumer.accept("");
                return true;
            }
            if (this.commands >= MAX_COMMANDS) {
                return false;
            }
            this.commands++;
            consumer.accept(validation.normalized());
            return true;
        }
    }
}
