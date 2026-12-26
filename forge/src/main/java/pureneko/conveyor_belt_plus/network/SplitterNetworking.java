package pureneko.conveyor_belt_plus.network;

import net.minecraft.core.Direction;
import pureneko.conveyor_belt_plus.screen.SplitterMenu;
import pureneko.conveyor_belt_plus.screen.SplitterMenu.Control;

public final class SplitterNetworking {
    private SplitterNetworking() {}

    /** Clients may change one property on their open menu. No target position or inventory data. */
    public record Edit(int id, Direction face, Control control, int slot, String value) {
        public static final NetworkChannel.Codec<Edit> CODEC = NetworkChannel.Codec.ofStatic((buf, edit) -> {
            buf.writeVarInt(edit.id);
            buf.writeEnum(edit.face);
            buf.writeEnum(edit.control);
            buf.writeByte(edit.slot);
            buf.writeUtf(edit.value, 256);
        }, buf -> new Edit(buf.readVarInt(), buf.readEnum(Direction.class), buf.readEnum(Control.class),
                buf.readByte(), buf.readUtf(256)));
    }

    public static void register() {
        NetworkChannel.server(Edit.class, Edit.CODEC, (edit, context) -> {
            var player = context.player();
            if (player.containerMenu instanceof SplitterMenu menu && edit.id == menu.containerId)
                menu.edit(player, edit.face, edit.control, edit.slot, edit.value);
        });
    }
}
