package gg.moonflower.etched.smoke;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.ModList;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.JukeboxSongs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

@Mod("etched_smoke")
public final class InstalledJarSmoke {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems("etched_smoke");
    static final DeferredItem<Item> SAMPLE_DISC = ITEMS.registerSimpleItem("records/sample", new Item.Properties().jukeboxPlayable(JukeboxSongs.CAT));

    public InstalledJarSmoke(IEventBus bus) {
        ITEMS.register(bus);
        NeoForge.EVENT_BUS.addListener(InstalledJarSmoke::serverStarted);
        NeoForge.EVENT_BUS.addListener(TableWorldSmoke::preparePlayer);
    }

    static void pass(String evidence) throws IOException {
        Path jar = ModList.get().getModFileById("etched").getFile().getFilePath().toRealPath();
        if (!Files.isRegularFile(jar) || !jar.getParent().equals(Path.of("mods").toRealPath())) {
            throw new IllegalStateException("Expected installed Re-Etched JAR, got " + jar);
        }
        Files.writeString(Path.of("result.txt"), "PASS " + jar.getFileName() + " " + evidence + "\n");
    }

    private static void serverStarted(ServerStartedEvent event) {
        if (!event.getServer().isDedicatedServer()) return;
        try {
            if (Boolean.getBoolean("etched.smoke.tableReopen")) {
                RadioWorldSmoke.checkSaved(event.getServer().overworld(), RadioWorldSmoke.SECOND);
                TableWorldSmoke.checkSavedRecording(event.getServer().overworld());
                TableWorldSmoke.checkRemoteDisc(event.getServer().overworld(), TableWorldSmoke.Recording.MP3);
                TableWorldSmoke.checkRemoteDisc(event.getServer().overworld(), TableWorldSmoke.Recording.VORBIS);
                TableWorldSmoke.checkRemoteDisc(event.getServer().overworld(), TableWorldSmoke.Recording.WAV);
                TableWorldSmoke.checkRemoteDisc(event.getServer().overworld(), TableWorldSmoke.Recording.BANDCAMP);
                TableWorldSmoke.checkRemoteDisc(event.getServer().overworld(), TableWorldSmoke.Recording.BANDCAMP_ALBUM);
                TableWorldSmoke.checkSavedMultiTrackDisc(event.getServer().overworld());
                AlbumMenuWorldSmoke.checkSaved(event.getServer().overworld());
                BoomboxWorldSmoke.checkMenuWorld(event.getServer().overworld());
                AlbumMenuWorldSmoke.checkEnabledMode(event.getServer().overworld());
                AlbumJukeboxWorldSmoke.breakAndCheckDrops(event.getServer().overworld());
                pass("restored the updated stopped station and powered radio; restored the paused menu-edited boombox, checked enabled-mode controls; broke restored album jukebox and verified every drop; restored table recording, ejected multi-track disc, and album menu contents and artwork from client world");
                return;
            }
            boolean reopen = Boolean.getBoolean("etched.smoke.reopen");
            DiscWorldSmoke.run(event.getServer().overworld(), reopen);
            TableWorldSmoke.craftAndPlace(event.getServer().overworld(), reopen);
            if (reopen) RadioWorldSmoke.reopen(event.getServer().overworld());
            else RadioWorldSmoke.craftAndPlace(event.getServer().overworld());
            if (reopen) AlbumJukeboxWorldSmoke.checkSaved(event.getServer().overworld());
            else AlbumJukeboxWorldSmoke.craftAndFill(event.getServer().overworld());
            pass(reopen ? "restored stopped and redstone-suppressed radios and verified signal removal; restored paused boombox and extracted its decorated cover with both discs; restored album jukebox slots and comparator; restored discs, labels and clones; extracted both album records after restart; nine-disc limit, inventory codec, bulk return and both grindstone results passed"
                    : "crafted and placed radios, checked redstone and manual stop; crafted boombox, inserted and extracted records in both inventory directions, paused and stored a filled cover; crafted, placed and filled album jukebox; crafted labels, disc copies and album cover; inserted two distinct recordings; reset artwork in both grindstone slots");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            event.getServer().halt(false);
        }
    }
}
