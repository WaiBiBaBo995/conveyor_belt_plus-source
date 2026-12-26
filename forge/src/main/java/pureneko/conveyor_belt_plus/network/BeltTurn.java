package pureneko.conveyor_belt_plus.network;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import pureneko.conveyor_belt_plus.compat.rts.RtsBeltDrafts;
import pureneko.conveyor_belt_plus.compat.rts.RtsCompat;
import pureneko.conveyor_belt_plus.items.BeltItem;
import pureneko.conveyor_belt_plus.registry.ComponentContent;

/** Request an inlet direction for the current draft. No target, path or bill is supplied by the client. */
public record BeltTurn(BlockPos start, Direction inlet, boolean remote) {
    public static final NetworkChannel.Codec<BeltTurn> CODEC = NetworkChannel.Codec.ofStatic((buf, turn) -> {
        buf.writeBlockPos(turn.start);
        buf.writeEnum(turn.inlet);
        buf.writeBoolean(turn.remote);
    }, buf -> new BeltTurn(buf.readBlockPos(), buf.readEnum(Direction.class), buf.readBoolean()));

    public static void register() {
        NetworkChannel.server(BeltTurn.class, CODEC, (turn, context) -> turn.apply(context.player()));
    }

    public boolean apply(Player player) {
        if (player.level().isClientSide || !player.isAlive() || player.isSpectator()
                || !player.getAbilities().mayBuild || player.containerMenu != player.inventoryMenu
                || !inlet.getAxis().isHorizontal() || remote != RtsCompat.active(player)) return false;
        var stack = remote ? RtsBeltDrafts.current(player) : player.getMainHandItem();
        var facing = ComponentContent.BELT_DIR.get(stack);
        var origin = ComponentContent.BELT_ORIGIN.get(stack);
        if (!(stack.getItem() instanceof BeltItem) || !start.equals(ComponentContent.BELT_START.get(stack))
                || facing == null || !facing.getAxis().isHorizontal()
                || origin != null && !origin.dimension().equals(player.level().dimension())) return false;
        ComponentContent.BELT_APPROACH.set(stack, inlet);
        if (remote) RtsBeltDrafts.sync(player);
        else player.getInventory().setChanged();
        return true;
    }
}
