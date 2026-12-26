package pureneko.conveyor_belt_plus.blocks;

import java.util.ArrayDeque;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import pureneko.conveyor_belt_plus.registry.ItemContent;

/** The output port identifies exactly one route even between the same two nodes. */
public record BeltLink(Key key, BlockPos target, Direction inlet, int tier, BeltMounts mounts) {
    public record Key(BlockPos owner, Direction port) {
        public BeltLink resolve(Level world) {
            var node = ConveyorNodeUtil.route(world, owner, port);
            return node == null ? null : node.link(port);
        }
    }

    public ItemStack belts() {
        return new ItemStack(ItemContent.beltForTier(tier), mounts.units());
    }

    /** Only called when the route is built, loaded, or detached. Never force chunks. */
    public void index(Level world, boolean attach) {
        if (world == null || world.isClientSide) return;
        for (var pos : mounts.braces()) {
            var support = ConveyorNodeUtil.support(world, pos);
            if (support != null)
                support.index(key, attach);
        }
    }

    public void release(Level world, Iterable<ChuteBlockEntity.BeltItem> cargo, Consumer<ItemStack> refund) {
        index(world, false);
        var node = ConveyorNodeUtil.inlet(world, target, inlet);
        if (node != null) node.disconnectInput(inlet, key.owner());
        for (var packet : cargo) refund.accept(packet.stack);
        refund.accept(belts());
    }

    /** Only a support can be a continuation. A co-located chute owns distinct ports. */
    static boolean follow(Level level, ConveyorNode node, ArrayDeque<BeltLink.Key> todo) {
        if (!(node instanceof ConveyorSupportBlockEntity stand)) return true;
        for (var route : stand.getRoutes()) todo.add(new BeltLink.Key(stand.getBlockPos(), route.getPort()));
        for (var entry : stand.inputs().entrySet()) {
            var key = BeltLink.input(level, entry.getValue(), stand.getBlockPos(), entry.getKey());
            if (key == null) return false;
            todo.add(key);
        }
        return true;
    }

    public static Key input(Level world, BlockPos owner, BlockPos target, Direction inlet) {
        for (var port : Direction.values()) {
            var node = ConveyorNodeUtil.route(world, owner, port);
            if (node == null) continue;
            var link = node.link(port);
            if (link != null && link.target.equals(target) && link.inlet == inlet) return link.key;
        }
        return null;
    }
}
