package gg.moonflower.etched.common.network.play;

import gg.moonflower.etched.common.menu.RadioMenu;
import gg.moonflower.etched.common.radio.RadioUrlValidator;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

public record SetRadioStationPacket(int containerId, String station) implements CustomPacketPayload {
    public static final Type<SetRadioStationPacket> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath("etched", "set_radio_station"));
    public static final StreamCodec<ByteBuf, SetRadioStationPacket> CODEC = StreamCodec.composite(
            ByteBufCodecs.VAR_INT, SetRadioStationPacket::containerId,
            ByteBufCodecs.stringUtf8(RadioUrlValidator.MAX_LENGTH), SetRadioStationPacket::station, SetRadioStationPacket::new);

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, CODEC, (packet, context) -> packet.apply(context.player()));
    }

    public void apply(Player player) {
        if (player.containerMenu instanceof RadioMenu menu && menu.containerId == containerId && menu.stillValid(player)) {
            menu.submitUrl(station);
        }
    }

    @Override
    public Type<SetRadioStationPacket> type() { return TYPE; }
}
