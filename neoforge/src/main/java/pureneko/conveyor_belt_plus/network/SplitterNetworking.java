package pureneko.conveyor_belt_plus.network;

import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;
import pureneko.conveyor_belt_plus.screen.SplitterMenu;
import pureneko.conveyor_belt_plus.screen.SplitterMenu.Control;

public final class SplitterNetworking {
    private SplitterNetworking() {}

    /** Clients may change one property on their open menu. No target position or inventory data. */
    public record Edit(int id, Direction face, Control control, int slot, String value) implements CustomPacketPayload {
        public static final Type<Edit> ID = new Type<>(ConveyorBeltPlus.id("splitter_edit"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Edit> CODEC = StreamCodec.of((buf, edit) -> {
            buf.writeVarInt(edit.id);
            buf.writeEnum(edit.face);
            buf.writeEnum(edit.control);
            buf.writeByte(edit.slot);
            buf.writeUtf(edit.value, 256);
        }, buf -> new Edit(buf.readVarInt(), buf.readEnum(Direction.class), buf.readEnum(Control.class),
                buf.readByte(), buf.readUtf(256)));
        @Override public Type<Edit> type() { return ID; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("3.9").playToServer(Edit.ID, Edit.CODEC, (edit, context) -> {
            var player = context.player();
            if (player.containerMenu instanceof SplitterMenu menu && edit.id == menu.containerId)
                menu.edit(player, edit.face, edit.control, edit.slot, edit.value);
        });
    }
}
