package gg.moonflower.etched.smoke;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import net.neoforged.fml.ModList;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

@Mod("etched_smoke")
public final class InstalledJarSmoke {
    public InstalledJarSmoke(IEventBus bus) {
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
                TableWorldSmoke.checkSavedRecording(event.getServer().overworld());
                pass("restored table recording from client world");
                return;
            }
            boolean reopen = Boolean.getBoolean("etched.smoke.reopen");
            DiscWorldSmoke.run(event.getServer().overworld(), reopen);
            TableWorldSmoke.craftAndPlace(event.getServer().overworld(), reopen);
            pass(reopen ? "restored discs, labels and clones"
                    : "crafted labels and disc copies");
        } catch (IOException e) {
            throw new IllegalStateException(e);
        } finally {
            event.getServer().halt(false);
        }
    }
}
