package pureneko.conveyor_belt_plus.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import pureneko.conveyor_belt_plus.compat.rts.RtsBeltDrafts;
import pureneko.conveyor_belt_plus.compat.rts.RtsCompat;
import pureneko.conveyor_belt_plus.items.BeltItem;
import pureneko.conveyor_belt_plus.registry.ComponentContent;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;

/** Request an inlet direction for the current draft. No target, path or bill is supplied by the client. */
public record BeltTurn(BlockPos start, Direction inlet, boolean remote) implements CustomPacketPayload {
    public static final Type<BeltTurn> ID = new Type<>(ConveyorBeltPlus.id("belt_turn"));
    public static final StreamCodec<RegistryFriendlyByteBuf, BeltTurn> CODEC = StreamCodec.of((buf, turn) -> {
        buf.writeBlockPos(turn.start);
        buf.writeEnum(turn.inlet);
        buf.writeBoolean(turn.remote);
    }, buf -> new BeltTurn(buf.readBlockPos(), buf.readEnum(Direction.class), buf.readBoolean()));

    @Override public Type<BeltTurn> type() { return ID; }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("3.9").playToServer(ID, CODEC, (turn, context) -> turn.apply(context.player()));
    }

    public boolean apply(Player player) {
        if (player.level().isClientSide || !player.isAlive() || player.isSpectator()
                || !player.getAbilities().mayBuild || player.containerMenu != player.inventoryMenu
                || !inlet.getAxis().isHorizontal() || remote != RtsCompat.active(player)) return false;
        var stack = remote ? RtsBeltDrafts.current(player) : player.getMainHandItem();
        var facing = stack.get(ComponentContent.BELT_DIR.get());
        var origin = stack.get(ComponentContent.BELT_ORIGIN.get());
        if (!(stack.getItem() instanceof BeltItem) || !start.equals(stack.get(ComponentContent.BELT_START.get()))
                || facing == null || !facing.getAxis().isHorizontal()
                || origin != null && !origin.dimension().equals(player.level().dimension())) return false;
        stack.set(ComponentContent.BELT_APPROACH.get(), inlet);
        if (remote) RtsBeltDrafts.sync(player);
        else player.getInventory().setChanged();
        return true;
    }
}
