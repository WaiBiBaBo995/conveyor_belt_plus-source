package pureneko.conveyor_belt_plus.blocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.jetbrains.annotations.Nullable;

public final class ConveyorNodeUtil {

    private ConveyorNodeUtil() {
    }

    public static @Nullable ConveyorNode get(Level world, BlockPos pos) {
        if (pos == null || !world.hasChunkAt(pos)) return null;
        BlockEntity entity = world.getBlockEntity(pos);
        return entity instanceof ConveyorNode node ? node : null;
    }

    public static @Nullable ConveyorSupportBlockEntity support(Level world, BlockPos pos) {
        var node = get(world, pos);
        if (node instanceof ConveyorSupportBlockEntity stand) return stand;
        return node instanceof ChuteBlockEntity chute ? chute.support() : null;
    }

    /** Output keys remain unambiguous even if a stand and an interface share a cell. */
    public static @Nullable ConveyorNode route(Level world, BlockPos pos, Direction port) {
        var node = get(world, pos);
        if (node instanceof ChuteBlockEntity chute && chute.support() != null
                && chute.support().outgoingBeltTier(port) > 0) return chute.support();
        return node;
    }

    public static @Nullable ConveyorNode inlet(Level world, BlockPos pos, Direction port) {
        var node = get(world, pos);
        if (node instanceof ChuteBlockEntity chute && chute.support() != null
                && chute.support().hasInputOn(port)) return chute.support();
        return node;
    }

    public static @Nullable ConveyorNode at(UseOnContext context) {
        return SharedSupport.hitSupport(context) ? support(context.getLevel(), context.getClickedPos())
                : get(context.getLevel(), context.getClickedPos());
    }

    public static @Nullable ConveyorNode at(Level world, BlockHitResult hit) {
        return SharedSupport.hitSupport(world, hit.getBlockPos(), hit.getLocation())
                ? support(world, hit.getBlockPos()) : get(world, hit.getBlockPos());
    }

    static void disconnectSource(Level world, BlockPos owner, BlockPos target, Direction port) {
        var key = BeltLink.input(world, owner, target, port);
        if (key == null) return;
        var source = route(world, owner, key.port());
        if (source != null) source.detach(key.port(), stack ->
                pureneko.conveyor_belt_plus.util.TransportStacks.drop(world, target, stack));
    }

    public static boolean accept(Level world, BlockPos pos, Direction port, ItemStack stack) {
        var node = inlet(world, pos, port);
        if (node instanceof ConveyorSplitterBlockEntity splitter) return splitter.acceptPartialFromBelt(stack, port);
        return node != null && node.acceptFromBelt(stack, port);
    }
}
