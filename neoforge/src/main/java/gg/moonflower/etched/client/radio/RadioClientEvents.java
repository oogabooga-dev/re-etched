package gg.moonflower.etched.client.radio;

import gg.moonflower.etched.client.RemoteRecordPlayback;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.GameShuttingDownEvent;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

@EventBusSubscriber(value = Dist.CLIENT, modid = "etched")
public final class RadioClientEvents {

    private RadioClientEvents() {
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        RemoteRecordPlayback.clear();
        RadioPlaybackManager.getInstance().clearAll();
        RadioClientRuntime.getInstance().logout();
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel().isClientSide()) {
            RemoteRecordPlayback.clear();
            RadioClientRuntime.getInstance().clearPendingStations();
            RadioPlaybackManager.getInstance().clearAll();
        }
    }

    @SubscribeEvent
    public static void onGameShuttingDown(GameShuttingDownEvent event) {
        RemoteRecordPlayback.clear();
        RecordStreamLoader.getInstance().shutdown();
        RadioPlaybackManager.getInstance().shutdown();
        RadioClientRuntime.getInstance().logout();
    }
}
