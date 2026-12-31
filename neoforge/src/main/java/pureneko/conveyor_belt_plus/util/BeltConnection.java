package pureneko.conveyor_belt_plus.util;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;
import pureneko.conveyor_belt_plus.blocks.ConveyorNode;
import pureneko.conveyor_belt_plus.blocks.ConveyorNodeUtil;
import pureneko.conveyor_belt_plus.blocks.ConveyorSupportBlockEntity;
import pureneko.conveyor_belt_plus.items.BeltItem;
import pureneko.conveyor_belt_plus.registry.ComponentContent;

/** Convert click order to cargo order once, for both the projection and the server transaction. */
public record BeltConnection(BlockPos start, Direction out, BlockPos end, Direction in,
                             List<Tuple<BlockPos, Direction>> guides, GlobalPos origin, BlockPos clickedEnd,
                             boolean supportStart, boolean supportEnd, Direction turn, boolean reverse) {
    public static BeltConnection resolve(Level world, ItemStack stack, BlockPos clicked, BlockPos position,
                                         Direction port, @Nullable ConveyorNode node,
                                         List<Tuple<BlockPos, Direction>> guides) {
        var first = stack.get(ComponentContent.BELT_START.get());
        var facing = stack.get(ComponentContent.BELT_DIR.get());
        var origin = stack.get(ComponentContent.BELT_ORIGIN.get());
        var turn = stack.get(ComponentContent.BELT_APPROACH.get());
        boolean support = stack.has(ComponentContent.BELT_SUPPORT.get());
        boolean reverse = stack.getOrDefault(ComponentContent.BELT_REVERSE.get(), false);
        boolean aligned = first.getX() == position.getX() && first.getZ() == position.getZ();
        if (node instanceof ConveyorSupportBlockEntity stand) {
            // The second click may be the only possible source. Treat the first click
            // as the receiver, preserving its actual backing block for automatic chutes.
            if (!reverse && stand.openDownstream()) {
                var output = stand.continuation(port);
                var backing = origin == null ? first : origin.pos();
                if (support)
                    facing = BeltItem.supportInlet(guides.isEmpty() ? position : guides.getFirst().getA(), first, facing);
                else if (aligned && output.getAxis().isVertical()
                        && BeltLayout.endpoint(world, first, facing, backing) == BeltLayout.End.SUPPORT)
                    facing = output.getOpposite();
                return new BeltConnection(position, output, first, facing, guides.reversed(),
                        GlobalPos.of(world.dimension(), clicked), backing, true, support, null, false);
            }
            var previous = guides.isEmpty() ? first : guides.getLast().getA();
            port = BeltItem.supportInlet(previous, position, port);
            if (reverse) port = stand.continuation(port);
            else if (stand.openUpstream()) {
                port = stand.continuation(port).getOpposite();
                if (aligned && port.getAxis().isVertical()) {
                    var firstStand = support ? ConveyorNodeUtil.support(world, first) : null;
                    boolean free = support ? firstStand != null && !firstStand.anchored()
                            : BeltLayout.endpoint(world, first, facing, origin == null ? null : origin.pos())
                                    == BeltLayout.End.SUPPORT;
                    if (free) facing = port.getOpposite();
                }
            }
            // The wheel can turn a free end, never an existing joint, even if
            // an earlier scroll packet arrived while aiming at another block.
            if (stand.anchored()) turn = null;
        }
        // Only a new stand follows the vertical axis automatically. Keep an
        // existing device's physical port and either retained end unchanged.
        if (aligned && node == null && facing.getAxis().isVertical()
                && BeltLayout.endpoint(world, position, port, clicked) == BeltLayout.End.SUPPORT)
            port = facing.getOpposite();
        if (!reverse)
            return new BeltConnection(first, facing, position, port, guides, origin, clicked,
                    support, node instanceof ConveyorSupportBlockEntity, turn, false);

        return new BeltConnection(position, port, first, facing, guides.reversed(),
                GlobalPos.of(world.dimension(), clicked), first,
                node instanceof ConveyorSupportBlockEntity, true, turn, true);
    }

    public BeltLayout plan(Level world) {
        if (reverse) return BeltLayout.planUpstream(world, this);
        return BeltLayout.plan(world, start, out, end, in, guides, origin, clickedEnd,
                turn, supportStart, supportEnd);
    }

    public ConveyorNode source(Level world) {
        return supportStart ? ConveyorNodeUtil.support(world, start) : ConveyorNodeUtil.get(world, start);
    }

    public ConveyorNode target(Level world) {
        return supportEnd ? ConveyorNodeUtil.support(world, end) : ConveyorNodeUtil.get(world, end);
    }

    /** Recheck both endpoints, including the first one which might have changed while aiming. */
    public @Nullable String error(Level world, @Nullable BeltLayout layout) {
        var source = source(world);
        return error(world, layout, source, source != null && source.isPortUsed(layout == null ? out : layout.out()));
    }

    /** A guide in an input-first preview does not reserve the stand's output. */
    public @Nullable String error(Level world, @Nullable BeltLayout layout, @Nullable ConveyorNode source,
                                  boolean outputUsed) {
        if (start.equals(end) || !world.hasChunkAt(start) || !world.hasChunkAt(end)) return "invalid_path";
        var target = target(world);
        if (supportStart && source == null || supportEnd && target == null) return "invalid_path";
        if (source instanceof ConveyorSupportBlockEntity a && a.carriesThroughBelt()
                || target instanceof ConveyorSupportBlockEntity b && b.carriesThroughBelt()) return "support_crossing";
        if (source instanceof ConveyorSupportBlockEntity a && a.openUpstream()
                || target instanceof ConveyorSupportBlockEntity b && b.openDownstream()) return "flow_conflict";
        if (reverse && (!(target instanceof ConveyorSupportBlockEntity stand) || !stand.openUpstream()
                || stand.continuation(in).getOpposite() != in)) return "invalid_path";
        if (source == null && !BeltLayout.replaceable(world, start)
                || target == null && !BeltLayout.replaceable(world, end)) return "chute_position_blocked";
        var output = layout == null ? out : layout.out();
        var inlet = layout == null ? in : layout.in();
        if (source != null && (!source.hasOutputPort(output) || outputUsed)
                || target != null && (!target.hasInputPort(inlet) || target.isPortUsed(inlet))) return "port_used";
        return null;
    }
}
