package gg.moonflower.etched.common.network.play;

import gg.moonflower.etched.neoforge.Etched;
import gg.moonflower.etched.neoforge.LabelText;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.apache.commons.lang3.StringUtils;

public record ServerboundEditMusicLabelPacket(int slot, String author, String title) implements CustomPacketPayload {
    public static final int MAX_LENGTH = 128;
    public static final Type<ServerboundEditMusicLabelPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("etched", "edit_music_label"));
    public static final StreamCodec<ByteBuf, ServerboundEditMusicLabelPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, ServerboundEditMusicLabelPacket::slot,
            ByteBufCodecs.stringUtf8(MAX_LENGTH), ServerboundEditMusicLabelPacket::author,
            ByteBufCodecs.stringUtf8(MAX_LENGTH), ServerboundEditMusicLabelPacket::title,
            ServerboundEditMusicLabelPacket::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (packet, context) -> packet.apply(context.player().getInventory()));
    }

    public void apply(Inventory inventory) {
        if (!Inventory.isHotbarSlot(slot) && slot != Inventory.SLOT_OFFHAND) return;
        ItemStack stack = inventory.getItem(slot);
        // The 4.x editor opens for both labels; only a basic label accepts server edits.
        if (stack.is(Etched.MUSIC_LABEL.get())) {
            stack.set(Etched.LABEL_TEXT.get(), new LabelText(StringUtils.normalizeSpace(author), StringUtils.normalizeSpace(title)));
        }
    }

    @Override
    public Type<ServerboundEditMusicLabelPacket> type() { return TYPE; }
}
