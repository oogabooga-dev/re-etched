package gg.moonflower.etched.common.menu;

import com.mojang.datafixers.util.Pair;
import gg.moonflower.etched.api.record.TrackData;
import gg.moonflower.etched.client.radio.RadioCancellation;
import net.minecraft.network.chat.Component;
import gg.moonflower.etched.common.item.*;
import gg.moonflower.etched.neoforge.Etched;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.ItemStack;
import java.util.Objects;

/**
 * @author Ocelot, Jackson
 */
public class EtchingMenu extends AbstractContainerMenu {

    public static final ResourceLocation EMPTY_SLOT_MUSIC_DISC = ResourceLocation.fromNamespaceAndPath("etched", "item/empty_etching_table_slot_music_disc");
    public static final ResourceLocation EMPTY_SLOT_MUSIC_LABEL = ResourceLocation.fromNamespaceAndPath("etched", "item/empty_etching_table_slot_music_label");
    private final ContainerLevelAccess access;
    private final DataSlot labelIndex;
    private final Slot discSlot;
    private final Slot labelSlot;
    private final Slot resultSlot;
    private final Container input;
    private final Player player;
    private String url;
    private String checkedUrl;
    private RadioCancellation check;
    private DiscUrlCheck.Result checked = DiscUrlCheck.Result.REJECTED;
    private long lastSoundTime;

    public EtchingMenu(int id, Inventory inventory) {
        this(id, inventory, ContainerLevelAccess.NULL);
    }

    public EtchingMenu(int id, Inventory inventory, ContainerLevelAccess containerLevelAccess) {
        super(Etched.ETCHING_MENU.get(), id);
        this.player = inventory.player;
        this.labelIndex = DataSlot.standalone();
        this.input = new SimpleContainer(2) {
            @Override
            public void setChanged() {
                super.setChanged();
                EtchingMenu.this.slotsChanged(this);
            }
        };
        this.access = containerLevelAccess;

        this.discSlot = this.addSlot(new Slot(this.input, 0, 44, 43) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() == Etched.BLANK_MUSIC_DISC.get() || stack.getItem() == Etched.ETCHED_MUSIC_DISC.get();
            }

            @Override
            public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
                return Pair.of(InventoryMenu.BLOCK_ATLAS, EMPTY_SLOT_MUSIC_DISC);
            }
        });
        this.labelSlot = this.addSlot(new Slot(this.input, 1, 62, 43) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return stack.getItem() instanceof SimpleMusicLabelItem;
            }

            @Override
            public Pair<ResourceLocation, ResourceLocation> getNoItemIcon() {
                return Pair.of(InventoryMenu.BLOCK_ATLAS, EMPTY_SLOT_MUSIC_LABEL);
            }
        });

        this.resultSlot = this.addSlot(new Slot(new SimpleContainer(1), 0, 116, 43) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public void onTake(Player player, ItemStack stack) {
                EtchingMenu.this.discSlot.remove(1);
                EtchingMenu.this.labelSlot.remove(1);
                if (!EtchingMenu.this.discSlot.hasItem() || !EtchingMenu.this.labelSlot.hasItem()) {
                    EtchingMenu.this.labelIndex.set(0);
                }

                EtchingMenu.this.setupResultSlot();
                EtchingMenu.this.broadcastChanges();

                containerLevelAccess.execute((level, pos) -> {
                    long l = level.getGameTime();
                    if (EtchingMenu.this.lastSoundTime != l) {
                        level.playSound(null, pos, Etched.UI_ETCHER_TAKE_RESULT.get(), SoundSource.BLOCKS, 1.0F, 1.0F);
                        EtchingMenu.this.lastSoundTime = l;
                    }

                });
                super.onTake(player, stack);
            }
        });

        for (int y = 0; y < 3; ++y) {
            for (int x = 0; x < 9; ++x) {
                this.addSlot(new Slot(inventory, x + y * 9 + 9, 8 + x * 18, 98 + y * 18));
            }
        }
        for (int x = 0; x < 9; ++x) {
            this.addSlot(new Slot(inventory, x, 8 + x * 18, 156));
        }

        this.addDataSlot(this.labelIndex);
    }

    @Override
    public void removed(Player player) {
        cancelCheck();
        super.removed(player);
        this.access.execute((level, pos) -> this.clearContainer(player, this.input));
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(this.access, player, Etched.ETCHING_TABLE.get());
    }

    @Override
    public boolean clickMenuButton(Player player, int index) {
        if (index >= 0 && index < EtchedMusicDiscItem.LabelPattern.values().length) {
            this.labelIndex.set(index);
            this.setupResultSlot();
            return true;
        } else {
            return false;
        }
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        ItemStack itemStack = ItemStack.EMPTY;
        Slot slot = this.slots.get(index);
        if (slot.hasItem()) {
            ItemStack itemStack2 = slot.getItem();
            itemStack = itemStack2.copy();
            if (index < 3) {
                if (!this.moveItemStackTo(itemStack2, 3, this.slots.size(), true)) {
                    return ItemStack.EMPTY;
                }
            } else if (!this.moveItemStackTo(itemStack2, 0, 2, false)) {
                return ItemStack.EMPTY;
            }

            if (itemStack2.isEmpty()) {
                slot.set(ItemStack.EMPTY);
            } else {
                slot.setChanged();
            }

            if (itemStack2.getCount() == itemStack.getCount()) {
                return ItemStack.EMPTY;
            }

            slot.onTake(player, itemStack2);
        }

        return itemStack;
    }

    @Override
    public void slotsChanged(Container container) {
        ItemStack discStack = this.discSlot.getItem();
        ItemStack labelStack = this.labelSlot.getItem();
        ItemStack resultStack = this.resultSlot.getItem();

        if (resultStack.isEmpty() && labelStack.isEmpty()) {
            if (!discStack.isEmpty() && discStack.getItem() == Etched.ETCHED_MUSIC_DISC.get()) {
                this.labelIndex.set(EtchedMusicDiscItem.getPattern(discStack).ordinal());
            } else {
                this.labelIndex.set(0);
            }
        }

        this.setupResultSlot();
        super.slotsChanged(container);
    }

    private void setupResultSlot() {
        if (player.level().isClientSide()) return;
        ItemStack disc = discSlot.getItem();
        ItemStack label = labelSlot.getItem();
        ItemStack output = recordingResult(disc, label);
        resultSlot.set(ItemStack.matches(output, disc) ? ItemStack.EMPTY : output);
    }

    private ItemStack recordingResult(ItemStack disc, ItemStack label) {
        boolean recorded = disc.is(Etched.ETCHED_MUSIC_DISC.get());
        if (!recorded && (!disc.is(Etched.BLANK_MUSIC_DISC.get()) || label.isEmpty())) {
            cancelCheck();
            return ItemStack.EMPTY;
        }
        TrackData original = Etched.ETCHED_MUSIC_DISC.get().getAlbum(disc).orElse(TrackData.EMPTY);
        String requested = url == null ? original.url() : url;
        ResourceLocation sound = localSound(requested);
        String remote = sound == null ? TrackData.remoteUrl(requested) : null;
        if (!Objects.equals(checkedUrl, remote)) {
            cancelCheck();
            if (remote != null) startCheck(remote);
        }
        if (sound == null && (remote == null || !checked.accepted())) return ItemStack.EMPTY;

        ItemStack output = Etched.ETCHED_MUSIC_DISC.toStack();
        TrackData[] tracks = Etched.ETCHED_MUSIC_DISC.get().getMusic(disc).filter(entries -> entries.length > 0).orElseGet(() -> new TrackData[]{TrackData.EMPTY});
        if (tracks.length == 1 && !label.isEmpty()) {
            tracks[0] = tracks[0].withArtist(SimpleMusicLabelItem.getAuthor(label)).withTitle(SimpleMusicLabelItem.getTitle(label));
        }
        if (!checked.tracks().isEmpty()) tracks = checked.tracks().toArray(TrackData[]::new);
        else if (remote != null) tracks = new TrackData[]{tracks[0].withUrl(remote)};
        for (int i = 0; i < tracks.length; i++) {
            TrackData track = tracks[i];
            if (track.artist().equals(TrackData.EMPTY.artist())) {
                track = track.withArtist(SimpleMusicLabelItem.getAuthor(label));
            }
            tracks[i] = sound == null ? track : track.withUrl(sound.toString());
        }
        EtchedMusicDiscItem.setMusic(output, tracks);

        int body = recorded ? EtchedMusicDiscItem.getDiscColor(disc) : Etched.BLANK_MUSIC_DISC.get().getColor(disc);
        int primary = EtchedMusicDiscItem.getLabelPrimaryColor(disc);
        int secondary = EtchedMusicDiscItem.getLabelSecondaryColor(disc);
        if (label.getItem() instanceof MusicLabelItem) {
            primary = secondary = MusicLabelItem.getLabelColor(label);
        } else if (label.getItem() instanceof ComplexMusicLabelItem) {
            primary = ComplexMusicLabelItem.getPrimaryColor(label);
            secondary = ComplexMusicLabelItem.getSecondaryColor(label);
        }
        EtchedMusicDiscItem.setColor(output, body, primary, secondary);
        EtchedMusicDiscItem.setPattern(output, EtchedMusicDiscItem.LabelPattern.values()[labelIndex.get()]);
        return output;
    }

    private void startCheck(String remote) {
        checkedUrl = remote;
        var pending = new RadioCancellation();
        check = pending;
        DiscUrlCheck.check(remote, pending).whenCompleteAsync((result, failure) -> {
            if (check != pending || player.containerMenu != this || !stillValid(player)) return;
            checked = failure == null ? result : DiscUrlCheck.Result.REJECTED;
            if (!checked.accepted()) player.displayClientMessage(Component.translatable("screen.etched.etching_table.error.invalid_url"), true);
            setupResultSlot();
            broadcastChanges();
        }, player.getServer());
    }

    private void cancelCheck() {
        var previous = check;
        check = null;
        checkedUrl = null;
        checked = DiscUrlCheck.Result.REJECTED;
        if (previous != null) previous.cancel();
    }

    public static boolean validSource(String value) {
        return localSound(value) != null || TrackData.remoteUrl(value) != null;
    }

    public static ResourceLocation localSound(String value) {
        return TrackData.localSoundId(value);
    }

    public int getLabelIndex() { return labelIndex.get(); }

    public void setUrl(String value) {
        if (!Objects.equals(url, value)) {
            url = value;
            setupResultSlot();
            broadcastChanges();
        }
    }
}
