package gg.moonflower.etched.smoke;

import gg.moonflower.etched.common.item.EtchedMusicDiscItem;
import gg.moonflower.etched.common.item.EtchedMusicDiscItem.LabelPattern;
import gg.moonflower.etched.neoforge.Etched;
import gg.moonflower.etched.client.screen.EditMusicLabelScreen;
import gg.moonflower.etched.common.item.ComplexMusicLabelItem;
import gg.moonflower.etched.common.item.SimpleMusicLabelItem;
import java.util.Map;
import java.util.HashMap;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.world.InteractionHand;
import net.minecraft.core.component.DataComponents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.DyedItemColor;

final class DiscModelSmoke {
    static void run(Minecraft client) {
        checkLayers(client, Etched.ALBUM_COVER.toStack(), Map.of(0, "etched:item/default_album_cover"));
        ItemStack simple = Etched.MUSIC_LABEL.toStack(), complex = Etched.COMPLEX_MUSIC_LABEL.toStack();
        simple.set(DataComponents.DYED_COLOR, new DyedItemColor(0x102030, true));
        ComplexMusicLabelItem.setColor(complex, 0x123456, 0xABCDEF);
        checkLabel(client, simple, 0xFF102030, 0xFF102030);
        checkLabel(client, complex, 0xFF123456, 0xFFABCDEF);
        ItemStack blank = Etched.BLANK_MUSIC_DISC.toStack();
        checkLayers(client, blank, Map.of(0, "etched:item/blank_music_disc"));
        checkColor(client, blank, 0, 0xFF515151);
        blank.set(DataComponents.DYED_COLOR, new DyedItemColor(0x102030, true));
        checkColor(client, blank, 0, 0xFF102030);
        ItemStack disc = Etched.ETCHED_MUSIC_DISC.toStack();
        EtchedMusicDiscItem.setColor(disc, 0x123456, 0xABCDEF, 0xC0FFEE);
        for (LabelPattern pattern : LabelPattern.values()) {
            EtchedMusicDiscItem.setPattern(disc, pattern);
            String label = "etched:item/" + pattern.getSerializedName() + "_label";
            Map<Integer, String> expected = pattern == LabelPattern.GOLD
                    ? Map.of(0, "etched:item/etched_music_disc", 1, label)
                    : Map.of(0, "etched:item/etched_music_disc", 1, label + "_top", 2, label + "_bottom");
            checkLayers(client, disc, expected);
            checkColor(client, disc, 0, 0xFF123456);
            checkColor(client, disc, 1, pattern == LabelPattern.GOLD ? -1 : 0xFFABCDEF);
            checkColor(client, disc, 2, pattern == LabelPattern.GOLD ? -1 : 0xFFC0FFEE);
        }
    }

    private static void checkLabel(Minecraft client, ItemStack stack, int first, int second) {
        checkLayers(client, stack, Map.of(0, "etched:item/music_label_top", 1, "etched:item/music_label_bottom"));
        checkColor(client, stack, 0, first);
        checkColor(client, stack, 1, second);
        String title = "Я".repeat(128);
        SimpleMusicLabelItem.setTitle(stack, title);
        SimpleMusicLabelItem.setAuthor(stack, "Автор");
        var screen = new EditMusicLabelScreen(InteractionHand.MAIN_HAND, stack);
        screen.init(client, 400, 300);
        var fields = screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).toList();
        if (!fields.get(0).getValue().equals(title) || !fields.get(1).getValue().equals("Автор")) throw new AssertionError("Label editor");
        fields.get(1).setValue("Новая подпись");
        screen.resize(client, 420, 310);
        boolean retained = screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast)
                .anyMatch(field -> field.getValue().equals("Новая подпись"));
        if (!retained) throw new AssertionError("Label editor lost draft on resize");
    }

    static void checkLayers(Minecraft client, ItemStack stack, Map<Integer, String> expected) {
        var model = client.getItemRenderer().getModel(stack, null, null, 0);
        Map<Integer, String> actual = new HashMap<>();
        for (var quad : model.getQuads(null, null, RandomSource.create(0))) {
            actual.put(quad.getTintIndex(), quad.getSprite().contents().name().toString());
        }
        if (!actual.equals(expected)) throw new AssertionError("Expected disc sprites " + expected + ", got " + actual);
    }

    private static void checkColor(Minecraft client, ItemStack stack, int layer, int expected) {
        int actual = client.getItemColors().getColor(stack, layer);
        if (actual != expected) throw new AssertionError("Wrong disc tint " + Integer.toHexString(actual));
    }
}
