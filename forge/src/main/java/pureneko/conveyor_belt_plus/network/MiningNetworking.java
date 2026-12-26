package pureneko.conveyor_belt_plus.network;

import net.minecraft.core.Direction;
import pureneko.conveyor_belt_plus.network.NetworkChannel.Codec;
import pureneko.conveyor_belt_plus.blocks.BeltLink;
import pureneko.conveyor_belt_plus.blocks.BeltMining;

public final class MiningNetworking {
    private MiningNetworking() {}

    public record Hold(BeltLink.Key key, boolean whole) {
        public static final Codec<Hold> CODEC = Codec.ofStatic((buf, request) -> {
            buf.writeBoolean(request.key != null);
            if (request.key != null) {
                buf.writeBlockPos(request.key.owner());
                buf.writeEnum(request.key.port());
                buf.writeBoolean(request.whole);
            }
        }, buf -> buf.readBoolean() ? new Hold(new BeltLink.Key(buf.readBlockPos(), buf.readEnum(Direction.class)),
                buf.readBoolean()) : new Hold(null, false));
    }

    public static void register() {
        NetworkChannel.server(Hold.class, Hold.CODEC, (message, context) -> {
            if (message.key == null) BeltMining.cancel(context.player());
            else BeltMining.hold(context.player(), message.key, message.whole);
        });
    }
}
