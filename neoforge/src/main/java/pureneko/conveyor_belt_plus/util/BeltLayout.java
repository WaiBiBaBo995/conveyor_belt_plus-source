package pureneko.conveyor_belt_plus.util;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity.BeltData;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity;
import pureneko.conveyor_belt_plus.blocks.ConveyorNode;
import pureneko.conveyor_belt_plus.blocks.ConveyorNodeUtil;
import pureneko.conveyor_belt_plus.blocks.ConveyorSplitterBlockEntity;
import pureneko.conveyor_belt_plus.blocks.ConveyorSupportBlockEntity;
import pureneko.conveyor_belt_plus.config.ConveyorConfig;
import pureneko.conveyor_belt_plus.neoforge.ConveyorFluidApi;
import pureneko.conveyor_belt_plus.neoforge.ConveyorItemApi;
import pureneko.conveyor_belt_plus.registry.BlockContent;

/** Shared by the authoritative builder and the two in-world previews. */
public record BeltLayout(End start, End end, Direction out, Direction in, BeltData path, int units,
                         Map<BlockPos, Direction> braces, Map<BlockPos, Direction> toPlace,
                         BlockPos blocked, List<BlockPos> cuts) {
    public enum End { EXISTING, CHUTE, SUPPORT }

    public static End endpoint(Level world, BlockPos pos, Direction port, BlockPos clicked) {
        if (ConveyorNodeUtil.get(world, pos) != null) return End.EXISTING;
        var back = pos.relative(port.getOpposite());
        return (clicked == null || clicked.equals(back)) && isDevice(world, back, port) ? End.CHUTE : End.SUPPORT;
    }

    /** A machine always connects on its clicked face, including the top and bottom. */
    public static Direction facing(Level world, BlockPos clicked, Direction face, Direction horizontal,
                                   boolean sneak, boolean start) {
        if (face.getAxis().isVertical() && isDevice(world, clicked, face)) return face;
        return ChutePlacementPlan.facing(face, horizontal, sneak, start);
    }

    public static boolean isDevice(Level world, BlockPos back, Direction port) {
        return world.hasChunkAt(back) && (ConveyorItemApi.find(world, back, port) != null
                || ConveyorFluidApi.find(world, back, port) != null
                || world.getBlockEntity(back) instanceof net.minecraft.world.Container);
    }

    public int chutes() { return (start == End.CHUTE ? 1 : 0) + (end == End.CHUTE ? 1 : 0); }
    public int supports() { return toPlace.size(); }

    public static BlockState support(Direction facing) {
        return BlockContent.CONVEYOR_SUPPORT_BLOCK.get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, facing.getAxis().isHorizontal() ? facing : Direction.NORTH);
    }

    public static int units(double distance, int span) {
        // Sampling error at an exact multiple (e.g. 32.00000000001) must not add a belt.
        return span <= 0 ? 1 : Math.max(1, (int) Math.ceil((distance - 1.0e-7) / span));
    }

    public static Direction direction(Vec3 travel, Direction fallback) {
        if (Math.abs(travel.x) + Math.abs(travel.z) < 1.0e-6) return fallback;
        return Math.abs(travel.x) > Math.abs(travel.z)
                ? (travel.x > 0 ? Direction.EAST : Direction.WEST)
                : (travel.z > 0 ? Direction.SOUTH : Direction.NORTH);
    }

    public static Vec3 anchor(Level world, BlockPos pos, Direction port, End type) {
        return type == End.SUPPORT ? pos.getCenter() : BeltData.anchor(world, pos, port);
    }

    public static Tuple<Vec3, Vec3> startControl(Level world, BlockPos pos, Direction port, End type, boolean support) {
        var node = support ? ConveyorNodeUtil.support(world, pos) : ConveyorNodeUtil.get(world, pos);
        if (node instanceof ConveyorSupportBlockEntity stand && port.getAxis().isHorizontal()) {
            var cut = stand.incomingCut();
            if (cut != null) return cut;
        }
        return new Tuple<>(support ? pos.getCenter() : anchor(world, pos, port, type),
                Vec3.atLowerCornerOf(port.getNormal()));
    }

    public static Tuple<Vec3, Vec3> endControl(Level world, BlockPos pos, Direction port, End type,
                                               Direction tangent, boolean support) {
        var node = support ? ConveyorNodeUtil.support(world, pos) : ConveyorNodeUtil.get(world, pos);
        if (node instanceof ConveyorSupportBlockEntity stand && tangent.getAxis().isHorizontal()) {
            var cut = stand.outgoingCut();
            if (cut != null) return cut;
        }
        return new Tuple<>(support ? pos.getCenter() : inletAnchor(world, pos, port, type, tangent),
                Vec3.atLowerCornerOf(tangent.getOpposite().getNormal()));
    }

    /** A side-entering 10.56 px belt overlaps the chute rim at pixel 14 without crossing the device face at 16. */
    public static Vec3 inletAnchor(Level world, BlockPos pos, Direction port, End type, Direction tangent) {
        if (tangent != port && (type == End.CHUTE || ConveyorNodeUtil.get(world, pos) instanceof ChuteBlockEntity))
            return pos.getCenter().subtract(Vec3.atLowerCornerOf(port.getNormal()).scale(2 / 16d));
        return anchor(world, pos, port, type);
    }

    public static BeltLayout plan(Level world, BlockPos a, Direction out, BlockPos b, Direction in,
                                  List<Tuple<BlockPos, Direction>> guides) {
        return plan(world, a, out, b, in, guides, null, null);
    }

    public static BeltLayout plan(Level world, BlockPos a, Direction out, BlockPos b, Direction in,
                                  List<Tuple<BlockPos, Direction>> guides, GlobalPos origin, BlockPos clickedEnd) {
        return plan(world, a, out, b, in, guides, origin, clickedEnd, null);
    }

    public static BeltLayout plan(Level world, BlockPos a, Direction out, BlockPos b, Direction in,
                                  List<Tuple<BlockPos, Direction>> guides, GlobalPos origin, BlockPos clickedEnd,
                                  Direction approach) {
        return plan(world, a, out, b, in, guides, origin, clickedEnd, approach, false, false);
    }

    private static boolean freeOutlet(End kind, ConveyorNode source) {
        return kind == End.SUPPORT || source instanceof ConveyorSupportBlockEntity stand && !stand.anchored();
    }

    /** Also used by the red preview when the requested turn is too sharp to build. */
    public static Direction outlet(End kind, ConveyorNode source, BlockPos at, BlockPos next,
                                   Direction out, Direction in, Direction departure) {
        if (out.getAxis().isVertical()) return out;
        boolean free = freeOutlet(kind, source);
        boolean splitter = source instanceof ConveyorSplitterBlockEntity && !(source instanceof ConveyorSupportBlockEntity);
        if (departure != null && departure.getAxis().isHorizontal() && in.getAxis().isHorizontal() && (free || splitter))
            return departure;
        return free ? direction(next.getCenter().subtract(at.getCenter()), out) : out;
    }

    private static boolean loaded(Level world, BlockPos a, BlockPos b, GlobalPos origin) {
        return !a.equals(b) && world.hasChunkAt(a) && world.hasChunkAt(b)
                && (origin == null || origin.dimension().equals(world.dimension()) && world.hasChunkAt(origin.pos()));
    }

    /** Native reverse drafts always terminate at an existing stand with a fixed inlet. */
    static BeltLayout planUpstream(Level world, BeltConnection connection) {
        var a = connection.start();
        var b = connection.end();
        if (!loaded(world, a, b, connection.origin()) || connection.target(world) == null) return null;
        var start = endpoint(world, a, connection.out(), connection.origin().pos());
        var guides = connection.guides();
        var in = connection.in();
        var out = outlet(start, connection.source(world), a, guides.isEmpty() ? b : guides.getFirst().getA(),
                connection.out(), in, connection.turn());
        var path = BeltData.createAt(a, out, b, in, guides, true, ConveyorConfig.minimumBeltTurnRadius(), 0,
                startControl(world, a, out, start, connection.supportStart()),
                endControl(world, b, in, End.EXISTING, in, true));
        if (path == null) return null;
        var centre = BeltData.createAt(a, out, b, in, guides, false, 0, 0, a.getCenter(), b.getCenter());
        return finish(world, a, out, b, in, guides, start, End.EXISTING, path, centre, false);
    }

    /** SolarFlare 1.0.0 adjusts the first direction() and both Vec3 createAt() calls in this overload. */
    public static BeltLayout plan(Level world, BlockPos a, Direction out, BlockPos b, Direction in,
                                  List<Tuple<BlockPos, Direction>> guides, GlobalPos origin, BlockPos clickedEnd,
                                  Direction approach, boolean supportStart, boolean supportEnd) {
        if (!loaded(world, a, b, origin)) return null;
        var start = endpoint(world, a, out, origin == null ? null : origin.pos());
        var end = endpoint(world, b, in, clickedEnd);
        var source = supportStart ? ConveyorNodeUtil.support(world, a) : ConveyorNodeUtil.get(world, a);
        if (freeOutlet(start, source) && out.getAxis().isHorizontal())
            out = direction((guides.isEmpty() ? b : guides.getFirst().getA()).getCenter().subtract(a.getCenter()), out);
        if (end == End.SUPPORT && in.getAxis().isHorizontal())
            in = direction((guides.isEmpty() ? a : guides.getLast().getA()).getCenter().subtract(b.getCenter()), in);
        // Separate the physical face of a chute from the tangent entering its open side.
        boolean fixed = end == End.CHUTE || !supportEnd && ConveyorNodeUtil.get(world, b) instanceof ChuteBlockEntity;
        var tangent = approach == null || approach.getAxis().isVertical() || out.getAxis().isVertical()
                || in.getAxis().isVertical() ? in : approach;
        if (!fixed) in = tangent;
        var from = startControl(world, a, out, start, supportStart);
        var to = endControl(world, b, in, end, tangent, supportEnd);
        // A retained cut can have a non-axial tangent. Keep both controls intact in that case.
        var path = from.getB().equals(Vec3.atLowerCornerOf(out.getNormal()))
                && to.getB().equals(Vec3.atLowerCornerOf(tangent.getOpposite().getNormal()))
                ? BeltData.createAt(a, out, b, tangent, guides, true, ConveyorConfig.minimumBeltTurnRadius(),
                        0, from.getA(), to.getA())
                : BeltData.createAt(a, out, b, tangent, guides, true, ConveyorConfig.minimumBeltTurnRadius(),
                        0, from, to);
        if (path == null) return null;
        // Artwork extends into a chute by half a block. Charge by the centre-to-centre curve.
        var centre = BeltData.createAt(a, out, b, tangent, guides, false, 0, 0, a.getCenter(), b.getCenter());
        return finish(world, a, out, b, in, guides, start, end, path, centre, fixed && tangent == in.getOpposite());
    }

    private static BeltLayout finish(Level world, BlockPos a, Direction out, BlockPos b, Direction in,
                                     List<Tuple<BlockPos, Direction>> guides, End start, End end,
                                     BeltData path, BeltData centre, boolean throughDevice) {
        if (centre == null || !Double.isFinite(centre.totalLength())) return null;
        var span = ConveyorConfig.maxSpan();
        int count = units(centre.totalLength(), span);
        var braces = new LinkedHashMap<BlockPos, Direction>();
        var cuts = new ArrayList<BlockPos>();
        for (var guide : guides) {
            if (guide.getA().equals(a) || guide.getA().equals(b)) return null;
            braces.put(guide.getA(), guide.getB());
        }
        for (int k = 1; k < count; k++) {
            double distance = k * (double) span;
            double t = distance / centre.totalLength();
            var pos = BlockPos.containing(centre.arcPath().position(t));
            // A diagonal of just over one span can round the last brace onto the
            // endpoint itself. Step back to the first distinct cell of the curve.
            // Never walk around an obstruction or overwrite either endpoint.
            if (pos.equals(a) || pos.equals(b)) {
                int sign = pos.equals(b) ? -1 : 1;
                for (int step = 1; step <= 32 && (pos.equals(a) || pos.equals(b)); step++) {
                    t = (distance + sign * step / 16.0) / centre.totalLength();
                    if (t <= 0 || t >= 1) break;
                    pos = BlockPos.containing(centre.arcPath().position(t));
                }
                if (pos.equals(a) || pos.equals(b)) return null;
            }
            if (!world.hasChunkAt(pos)) return null;
            cuts.add(pos);
            double epsilon = .1 / centre.totalLength();
            var window = centre.arcPath().sampleWindow(t - epsilon, t + epsilon);
            braces.putIfAbsent(pos, direction(window[1].subtract(window[0]), Direction.NORTH));
        }
        var place = new LinkedHashMap<BlockPos, Direction>();
        if (start == End.SUPPORT) place.put(a, out);
        if (end == End.SUPPORT) place.put(b, in);
        for (var entry : braces.entrySet()) {
            var pos = entry.getKey();
            if (ConveyorNodeUtil.support(world, pos) == null)
                place.put(pos, entry.getValue());
        }
        BlockPos blocked = null;
        for (var pos : place.keySet()) {
            if (!replaceable(world, pos)) { blocked = pos; break; }
        }
        if (blocked == null) {
            if (throughDevice) blocked = b.relative(in.getOpposite());
            else blocked = deviceCollision(world, a, b, path);
        }
        return new BeltLayout(start, end, out, in, path, count, Map.copyOf(braces), Map.copyOf(place), blocked, List.copyOf(cuts));
    }

    /** Test the actual belt width, including the inside edge of a turn past the machine. */
    private static BlockPos deviceCollision(Level world, BlockPos a, BlockPos b, BeltData path) {
        var checked = new java.util.HashSet<BlockPos>();
        checked.add(a);
        checked.add(b);
        int steps = (int) Math.ceil(path.totalLength() * 8);
        // The exact endpoint may lie on the face of the attached machine. Sample inside the belt.
        for (int step = 1; step < steps; step++) {
            double t = step / (double) steps;
            var pair = path.arcPath().sampleWindow(t - .5 / steps, t + .5 / steps);
            var travel = pair[1].subtract(pair[0]);
            var side = new Vec3(-travel.z, 0, travel.x).normalize().scale(.33);
            var point = path.arcPath().position(t);
            for (int edge = -1; edge <= 1; edge++) {
                var cell = BlockPos.containing(point.add(side.scale(edge)));
                if (!checked.add(cell)) continue;
                if (!world.hasChunkAt(cell)) return cell;
                // Avoid querying capabilities in every empty cell of a long preview.
                if (world.getBlockState(cell).isAir()) continue;
                if (ConveyorNodeUtil.support(world, cell) != null) continue;
                if (ConveyorNodeUtil.get(world, cell) != null) return cell;
                for (var face : Direction.values()) if (isDevice(world, cell, face)) return cell;
            }
        }
        return null;
    }

    public static boolean replaceable(Level world, BlockPos pos) {
        return world.hasChunkAt(pos) && !world.isOutsideBuildHeight(pos) && world.getWorldBorder().isWithinBounds(pos)
                && world.getBlockState(pos).canBeReplaced() && world.getBlockEntity(pos) == null;
    }
}
