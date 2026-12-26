package pureneko.conveyor_belt_plus.blocks;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity.BeltData;
import pureneko.conveyor_belt_plus.util.BeltLayout;
import pureneko.conveyor_belt_plus.util.BeltPlacement;
import pureneko.conveyor_belt_plus.util.TransportStacks;

/** Only the server derives the connected component, cut points and refunds. */
public final class BeltRemoval {
    private BeltRemoval() {}

    private record Boundary(BlockPos pos, Direction travel, double progress, int units, ConveyorNode node) {}
    private record Segment(BeltLink link, ConveyorNode owner, ConveyorNode end, BeltData data,
                           List<Boundary> points, Boundary left, Boundary right) {}

    // Older 3.9 receipts have an unordered union of bends and charged braces. Recover
    // the most regularly spaced subset, preserving the stored price even after config changes.
    private static List<BlockPos> cuts(BeltMounts receipt, BeltData data) {
        int n = receipt.units() - 1;
        if (n <= 0) return List.of();
        if (receipt.cuts().size() == n) return receipt.cuts();
        var arc = data.arcPath();
        var sorted = receipt.braces().stream()
                .sorted(Comparator.comparingDouble(p -> arc.nearestProgress(p.getCenter()))).toList();
        if (sorted.size() <= n) return sorted;
        // Manual controls are the interior Hermite points. Every other indexed brace
        // must have been charged, even if the final span was only one block long.
        var guides = new java.util.HashSet<BlockPos>();
        for (int i = 1; i < data.allPoints().size() - 1; i++)
            guides.add(BlockPos.containing(data.allPoints().get(i).getA()));
        var automatic = sorted.stream().filter(pos -> !guides.contains(pos)).toList();
        if (automatic.size() == n) return automatic;
        var result = new ArrayList<BlockPos>();
        int first = 0;
        for (int k = 1; k <= n; k++) {
            int best = first;
            double min = Double.POSITIVE_INFINITY;
            for (int i = first; i < sorted.size() - (n - k); i++) {
                double expected = BeltLayout.units(arc.length() - 1, 16) == n + 1
                        ? k * 16.0 / arc.length() : k / (double) (n + 1);
                double diff = Math.abs(arc.nearestProgress(sorted.get(i).getCenter()) - expected);
                if (!guides.contains(sorted.get(i))) diff -= 1;
                if (diff < min) { best = i; min = diff; }
            }
            result.add(sorted.get(best));
            first = best + 1;
        }
        return result;
    }

    private static Segment section(Level world, BeltLink link, double at, boolean whole, boolean lost) {
        var key = link.key();
        var owner = ConveyorNodeUtil.route(world, key.owner(), key.port());
        var end = ConveyorNodeUtil.inlet(world, link.target(), link.inlet());
        if (owner == null || !lost && (end == null || !key.owner().equals(end.inputs().get(link.inlet()))))
            return null;
        var access = owner.pickupAccess(key.port());
        if (access == null) return null;
        var data = access.data();
        if (data == null && link.mounts().shape() != null) data = link.mounts().shape().path();
        var left = new Boundary(key.owner(), key.port(), 0, 0, owner);
        var right = new Boundary(link.target(), link.inlet().getOpposite(), 1, link.mounts().units(), end);
        var points = new ArrayList<Boundary>();
        if (!whole && data != null) {
            int index = 0;
            var arc = data.arcPath();
            for (var pos : cuts(link.mounts(), data)) {
                index++;
                if (!world.hasChunkAt(pos) && !lost) return null;
                double t = arc.nearestProgress(pos.getCenter());
                if (t <= 0 || t >= 1) continue;
                var window = arc.sampleWindow(t - .001, t + .001);
                var dir = data.isVertical() ? key.port() :
                        BeltLayout.direction(window[1].subtract(window[0]), key.port());
                var support = ConveyorNodeUtil.support(world, pos);
                var boundary = new Boundary(pos, dir, t, index, support);
                points.add(boundary);
                if (support == null || !support.crossingLinks().contains(key)) continue;
                if (t <= at && t > left.progress) left = boundary;
                if (t > at && t < right.progress) right = boundary;
            }
            // Never hijack a separate line that already uses this stand as an endpoint.
            if (left.units > 0 && (!left.node.hasInputPort(left.travel.getOpposite())
                    || left.node.isPortUsed(left.travel.getOpposite()) || ((ConveyorSupportBlockEntity) left.node).anchored())) return null;
            if (right.progress < 1 && (!right.node.hasOutputPort(right.travel)
                    || right.node.isPortUsed(right.travel) || ((ConveyorSupportBlockEntity) right.node).anchored())) return null;
        }
        return new Segment(link, owner, end, data, points, left, right);
    }

    /** Only a support can be a continuation. A co-located chute owns distinct ports. */
    private static boolean follow(Level level, ConveyorNode node, ArrayDeque<BeltLink.Key> todo) {
        if (!(node instanceof ConveyorSupportBlockEntity stand)) return true;
        for (var route : stand.getRoutes()) todo.add(new BeltLink.Key(stand.getBlockPos(), route.getPort()));
        for (var entry : stand.inputs().entrySet()) {
            var key = BeltLink.input(level, entry.getValue(), stand.getBlockPos(), entry.getKey());
            if (key == null) return false;
            todo.add(key);
        }
        return true;
    }

    private static Map<BeltLink.Key, Segment> plan(Level world, BeltLink.Key start, double at, boolean whole) {
        var planned = new LinkedHashMap<BeltLink.Key, Segment>();
        var todo = new ArrayDeque<BeltLink.Key>();
        todo.add(start);
        while (!todo.isEmpty()) {
            var key = todo.removeFirst();
            if (planned.containsKey(key)) continue;
            var link = key.resolve(world);
            if (link == null) return null;
            var part = section(world, link, at, whole, false);
            if (part == null) return null;
            planned.put(key, part);
            if (whole && (!follow(world, part.owner, todo) || !follow(world, part.end, todo))) return null;
        }
        return planned;
    }

    static boolean mine(Player player, BeltLink.Key start, double at, boolean whole, BlockPos hit) {
        var world = player.level();
        var planned = plan(world, start, at, whole);
        if (planned == null) return false;
        var affected = new LinkedHashSet<BlockPos>();
        affected.add(hit);
        for (var part : planned.values()) {
            affected.add(part.link.key().owner());
            affected.add(part.link.target());
            affected.add(part.left.pos);
            affected.add(part.right.pos);
        }
        for (var pos : affected) {
            if (!BeltPlacement.allowed(player, pos, false)) return false;
            var event = NeoForge.EVENT_BUS.post(new PlayerInteractEvent.LeftClickBlock(player, pos, Direction.UP,
                    PlayerInteractEvent.LeftClickBlock.Action.START));
            if (event.isCanceled() || event.getUseBlock() == TriState.FALSE || event.getUseItem() == TriState.FALSE)
                return false;
        }
        if (NeoForge.EVENT_BUS.post(new BlockEvent.BreakEvent(world, hit, world.getBlockState(hit), player)).isCanceled()
                || !planned.equals(plan(world, start, at, whole))) return false;
        for (var part : planned.values()) cut(world, part, hit, !player.isCreative());
        return true;
    }

    /** Called while the old stand still owns its ports, after any compatible takeover. */
    public static void lostAnchor(Level world, ConveyorSupportBlockEntity support) {
        if (world.isClientSide) return;
        var pos = support.getBlockPos();
        var edges = new LinkedHashMap<BeltLink.Key, Boolean>();
        for (var entry : support.inputs().entrySet()) {
            var input = BeltLink.input(world, entry.getValue(), pos, entry.getKey());
            if (input != null) edges.put(input, false);
        }
        for (var route : support.getRoutes()) edges.put(new BeltLink.Key(pos, route.getPort()), true);
        for (var entry : edges.entrySet()) {
            var link = entry.getKey().resolve(world);
            if (link == null) continue;
            var part = section(world, link, entry.getValue() ? 0 : 1, false, true);
            if (part == null) part = section(world, link, 0, true, true);
            if (part != null) cut(world, part, pos, true);
        }
    }

    private static void cut(Level world, Segment part, BlockPos drop, boolean refund) {
        var link = part.link;
        var port = link.key().port();
        // Snapshot live packets only after all cancellable events. A passenger at
        // a cut belongs to exactly one side, including t=0 and t=1.
        var cargo = List.copyOf(part.owner.pickupAccess(port).items());
        part.owner.detach(port, ignored -> {});
        var left = part.left;
        var right = part.right;
        if (left.progress > 0) retain(world, part,
                new Boundary(link.key().owner(), port, 0, 0, part.owner), left);
        if (right.progress < 1) retain(world, part, right,
                new Boundary(link.target(), link.inlet().getOpposite(), 1, link.mounts().units(), part.end));
        for (var packet : cargo) {
            double t = packet.progress;
            if (t < left.progress) {
                part.owner.retainCargo(port, (float) (t / left.progress), packet.stack);
            } else if (right.progress < 1 && t >= right.progress) {
                right.node.retainCargo(right.travel, (float) ((t - right.progress) / (1 - right.progress)), packet.stack);
            } else TransportStacks.drop(world, drop, packet.stack);
        }
        if (refund) TransportStacks.drop(world, drop, link.belts().copyWithCount(right.units - left.units));
    }

    private static void retain(Level world, Segment part, Boundary a, Boundary b) {
        var old = part.link.mounts();
        var shape = old.shape() == null ? BeltShape.of(part.data) : old.shape();
        var braces = old.braces().stream().filter(pos -> {
            double t = part.data.arcPath().nearestProgress(pos.getCenter());
            return t > a.progress && t < b.progress;
        }).toList();
        var remaining = part.points.stream().filter(p -> p.units > a.units && p.units < b.units)
                .map(Boundary::pos).toList();
        var receipt = new BeltMounts(b.units - a.units, braces, List.of(), remaining, shape.slice(a.progress, b.progress));
        var inlet = b.travel.getOpposite();
        if (!a.node.connectPlanned(a.travel, b.pos, inlet, List.of(), part.link.tier(), receipt))
            throw new IllegalStateException("Reserved conveyor port changed during cut at " + a.pos);
        if (b.node instanceof ChuteBlockEntity chute && !chute.hasInputPort(inlet)) chute.adoptInput(inlet, a.pos);
        else if (b.node != null) b.node.connectIncoming(inlet, a.pos);
    }
}
