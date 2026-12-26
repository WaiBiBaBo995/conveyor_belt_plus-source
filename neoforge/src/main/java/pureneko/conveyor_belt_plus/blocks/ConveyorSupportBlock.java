package pureneko.conveyor_belt_plus.blocks;

import com.mojang.serialization.MapCodec;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import pureneko.conveyor_belt_plus.config.ConveyorConfig;
import net.minecraft.world.entity.player.Player;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

public class ConveyorSupportBlock extends HorizontalDirectionalBlock implements EntityBlock {

    @Override protected float getDestroyProgress(BlockState state, Player player, BlockGetter world, BlockPos pos) {
        return super.getDestroyProgress(state, player, world, pos)
                * ConveyorConfig.miningScale(state.getDestroySpeed(world, pos), ConveyorConfig.SUPPORT_HARDNESS);
    }

    // A belt uses the support's tool rules but has its own independent hardness.
    float beltProgress(Player player, BlockPos pos) {
        var state = defaultBlockState();
        return super.getDestroyProgress(state, player, player.level(), pos)
                * ConveyorConfig.miningScale(state.getDestroySpeed(player.level(), pos), ConveyorConfig.BELT_HARDNESS);
    }

    @Override protected net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
        return net.minecraft.world.level.block.RenderShape.ENTITYBLOCK_ANIMATED;
    }

    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ConveyorSupportBlockEntity(pos, state);
    }

    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state,
                                                                           BlockEntityType<T> type) {
        return (level, pos, current, entity) -> {
            if (entity instanceof ConveyorSupportBlockEntity support && support.anchored())
                support.tick(level, pos, current, support);
        };
    }

    @Override protected void onRemove(BlockState state, Level level, BlockPos pos, BlockState next, boolean moving) {
        if (!level.isClientSide && !level.restoringBlockSnapshots && !state.is(next.getBlock())
                && !(next.getBlock() instanceof ChuteBlock && next.getValue(ChuteBlock.SUPPORTED))
                && level.getBlockEntity(pos) instanceof ConveyorSupportBlockEntity support)
            support.dropContent(level, pos);
        super.onRemove(state, level, pos, next, moving);
    }

    static VoxelShape shape(BlockGetter world, BlockPos pos, Direction fallback) {
        if (world instanceof Level level) {
            var support = ConveyorNodeUtil.support(level, pos);
            if (support != null) return support.pose().shape();
        }
        return fallback.getAxis() == Direction.Axis.X ? Defaults.EAST : Defaults.NORTH;
    }

    private static class Defaults {
        static final VoxelShape NORTH = SupportPose.create(BlockPos.ZERO, Direction.NORTH, null).shape();
        static final VoxelShape EAST = SupportPose.create(BlockPos.ZERO, Direction.EAST, null).shape();
    }

    @Override protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return context.getItemInHand().getItem() instanceof net.minecraft.world.item.BlockItem item
                && item.getBlock() instanceof ChuteBlock;
    }

    public ConveyorSupportBlock(Properties settings) {
        super(settings.dynamicShape());
        registerDefaultState(defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(BlockStateProperties.HORIZONTAL_FACING);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return shape(world, pos, state.getValue(FACING));
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {
        return Objects.requireNonNull(super.getStateForPlacement(ctx)).setValue(BlockStateProperties.HORIZONTAL_FACING, ctx.getHorizontalDirection().getOpposite());
    }

    @Override
    protected MapCodec<? extends HorizontalDirectionalBlock> codec() {
        return null;
    }
}
