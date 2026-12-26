package pureneko.conveyor_belt_plus.network;

import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import pureneko.conveyor_belt_plus.blocks.BeltLink;
import pureneko.conveyor_belt_plus.blocks.BeltMining;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;

public final class MiningNetworking {
    private MiningNetworking() {}

    public record Hold(BeltLink.Key key, boolean whole) implements CustomPacketPayload {
        public static final Type<Hold> ID = new Type<>(ConveyorBeltPlus.id("mine_belt"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Hold> CODEC = StreamCodec.of((buf, request) -> {
            buf.writeBoolean(request.key != null);
            if (request.key != null) {
                buf.writeBlockPos(request.key.owner());
                buf.writeEnum(request.key.port());
                buf.writeBoolean(request.whole);
            }
        }, buf -> buf.readBoolean() ? new Hold(new BeltLink.Key(buf.readBlockPos(), buf.readEnum(Direction.class)),
                buf.readBoolean()) : new Hold(null, false));
        @Override public Type<Hold> type() { return ID; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("3.9").playToServer(Hold.ID, Hold.CODEC, (message, context) -> {
            if (message.key == null) BeltMining.cancel(context.player());
            else BeltMining.hold(context.player(), message.key, message.whole);
        });
    }
}
