package pureneko.conveyor_belt_plus.blocks;

import com.mojang.serialization.MapCodec;
import net.neoforged.fml.ModList;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import pureneko.conveyor_belt_plus.config.ConveyorConfig;
import pureneko.conveyor_belt_plus.registry.BlockContent;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.DirectionalBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.AttachFace;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.shapes.EntityCollisionContext;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import pureneko.conveyor_belt_plus.registry.BlockEntitiesContent;
import pureneko.conveyor_belt_plus.screen.ChuteScreenHandler;
import pureneko.conveyor_belt_plus.util.MathHelpers;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public class ChuteBlock extends DirectionalBlock implements EntityBlock {

    @Override protected float getDestroyProgress(BlockState state, Player player, BlockGetter world, BlockPos pos) {
        if (state.getValue(SUPPORTED)) {
            var hit = SharedSupport.targetedPart(player, pos);
            if (hit != null && SharedSupport.hitSupport(world, pos, hit.getLocation()))
                return BlockContent.CONVEYOR_SUPPORT_BLOCK.get().defaultBlockState().getDestroyProgress(player, world, pos);
        }
        return super.getDestroyProgress(state, player, world, pos)
                * ConveyorConfig.miningScale(state.getDestroySpeed(world, pos), ConveyorConfig.CHUTE_HARDNESS);
    }

    public static final BooleanProperty SUPPORTED = BooleanProperty.create("supported");
    private static final java.util.Map<Direction, VoxelShape> SHAPES = new java.util.EnumMap<>(Direction.class);

    private static VoxelShape createShape(Direction direction) {
        if (direction.getAxis().isVertical()) {
            // Rotate the north-facing attachment about the block centre, matching the blockstate model.
            VoxelShape north = createShape(Direction.NORTH);
            VoxelShape result = Shapes.empty();
            for (var box : north.toAabbs()) {
                boolean up = direction == Direction.UP;
                result = Shapes.or(result, Shapes.box(box.minX, up ? 1 - box.maxZ : box.minZ,
                        box.minY - .125, box.maxX,
                        up ? 1 - box.minZ : box.maxZ, box.maxY - .125));
            }
            return result.optimize();
        }
        return Shapes.or(
                MathHelpers.rotateVoxelShape(Shapes.box(2 / 16f, 4 / 16f, 14 / 16f, 14 / 16f, 1f, 1f), direction, AttachFace.FLOOR),
                MathHelpers.rotateVoxelShape(Shapes.box(3 / 16f, 5 / 16f, 1f, 13 / 16f, 15 / 16f, 18 / 16f), direction, AttachFace.FLOOR)
        ).optimize();
    }

    private final int tier;
    private final ChuteKind kind;
    public ChuteKind getKind() { return kind; }

    public int getTier() { return tier; }

    public ChuteBlock(Properties settings) { this(settings, 1); }

    public ChuteBlock(Properties settings, int tier) { this(settings, tier, ChuteKind.ITEM); }

    public ChuteBlock(Properties settings, int tier, ChuteKind kind) {
        super(settings.dynamicShape());
        this.kind = kind;
        this.tier = pureneko.conveyor_belt_plus.util.BeltTiers.normalize(tier);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(SUPPORTED, false));
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level world, BlockPos pos, Player player, InteractionHand hand, BlockHitResult hit) {
        if (stack.getItem() instanceof pureneko.conveyor_belt_plus.items.BeltItem
                || stack.getItem() instanceof pureneko.conveyor_belt_plus.items.ChuteCopierItem
                || stack.getItem() instanceof net.minecraft.world.item.BlockItem block && block.getBlock() instanceof ConveyorSupportBlock
                || SharedSupport.hitSupport(world, pos, hit.getLocation()))
            return ItemInteractionResult.SKIP_DEFAULT_BLOCK_INTERACTION;
        openMenu(world, pos, player);
        return ItemInteractionResult.SUCCESS;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level world, BlockPos pos, Player player, BlockHitResult hit) {
        if (SharedSupport.hitSupport(world, pos, hit.getLocation())) return InteractionResult.PASS;
        openMenu(world, pos, player);
        return InteractionResult.SUCCESS;
    }

    private static void openMenu(Level world, BlockPos pos, Player player) {
        if (world.isClientSide || !(player instanceof ServerPlayer serverPlayer)) return;
        var candidate = world.getBlockEntity(pos, BlockEntitiesContent.CHUTE_BLOCK.get());
        if (candidate.isEmpty()) return;

        var chute = candidate.get();
        serverPlayer.openMenu(new MenuProvider() {
            @Override
            public Component getDisplayName() {
                return Component.translatable(chute.getBlockState().getBlock().getDescriptionId());
            }

            @Override
            public net.minecraft.world.inventory.AbstractContainerMenu createMenu(int syncId, Inventory inventory,
                                                                  Player player) {
                return new ChuteScreenHandler(syncId, inventory, chute);
            }

        }, data -> {
                data.writeBlockPos(pos);
                data.writeEnum(chute.getKind());
                data.writeVarInt(chute.getFilterSlotCount(false));
                data.writeVarInt(chute.getFilterSlotCount(true));
        });
    }

    @Override
    protected void neighborChanged(BlockState state, Level world, BlockPos pos, Block sourceBlock, BlockPos sourcePos, boolean notify) {
        super.neighborChanged(state, world, pos, sourceBlock, sourcePos, notify);
        if (!world.isClientSide && world.getBlockEntity(pos) instanceof ChuteBlockEntity chute) chute.updateRedstoneSignal();
    }

    static VoxelShape faceShape(BlockState state) {
        return SHAPES.computeIfAbsent(state.getValue(FACING), ChuteBlock::createShape);
    }

    @Override protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        return !state.getValue(SUPPORTED) && context.getItemInHand().getItem() instanceof net.minecraft.world.item.BlockItem item
                && item.getBlock() instanceof ConveyorSupportBlock;
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        var face = faceShape(state);
        if (!state.getValue(SUPPORTED)) return face;
        var stand = ConveyorSupportBlock.shape(world, pos, state.getValue(FACING));
        if (context instanceof EntityCollisionContext c && c.getEntity() instanceof Player player)
            return SharedSupport.selection(player, pos, face, stand);
        return Shapes.or(face, stand);
    }

    @Override protected VoxelShape getCollisionShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        return getShape(state, world, pos, CollisionContext.empty());
    }

    @Override public ItemStack getCloneItemStack(BlockState state, net.minecraft.world.phys.HitResult hit,
                  net.minecraft.world.level.LevelReader world, BlockPos pos, Player player) {
        return SharedSupport.hitSupport(world, pos, hit.getLocation())
                ? new ItemStack(pureneko.conveyor_belt_plus.registry.ItemContent.CONVEYOR_SUPPORT.get())
                : super.getCloneItemStack(state, hit, world, pos, player);
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, SUPPORTED);
    }

    @Nullable
    @Override
    public BlockState getStateForPlacement(BlockPlaceContext ctx) {

        return defaultBlockState().setValue(FACING, pureneko.conveyor_belt_plus.util.ChutePlacementPlan.facing(
                ctx.getClickedFace(), ctx.getHorizontalDirection(), ctx.getPlayer() != null && ctx.getPlayer().isShiftKeyDown(), true));
    }

    @Override
    protected MapCodec<? extends DirectionalBlock> codec() {
        return null;
    }

    @Override
    public @Nullable BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new ChuteBlockEntity(pos, state);
    }

    @Override
    protected boolean triggerEvent(BlockState state, Level world, BlockPos pos, int type, int data) {
        super.triggerEvent(state, world, pos, type, data);
        var blockEntity = world.getBlockEntity(pos);
        return blockEntity != null && blockEntity.triggerEvent(type, data);
    }

    @Override
    public @Nullable <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state, BlockEntityType<T> type) {
        return ((world1, pos, state1, blockEntity) -> {
            if (blockEntity instanceof ChuteBlockEntity chuteBlockEntity)
                chuteBlockEntity.tick(world1, pos, state1, chuteBlockEntity);
        });
    }

    @Override
    public BlockState playerWillDestroy(Level world, BlockPos pos, BlockState state, Player player) {

        if (world.isClientSide || state.getValue(SUPPORTED)) return super.playerWillDestroy(world, pos, state, player);

        var chuteEntity = world.getBlockEntity(pos, BlockEntitiesContent.CHUTE_BLOCK.get());
        if (chuteEntity.isEmpty()) return super.playerWillDestroy(world, pos, state, player);

        chuteEntity.get().dropContent(world, pos);

        return super.playerWillDestroy(world, pos, state, player);
    }

    @Override public boolean onDestroyedByPlayer(BlockState state, Level world, BlockPos pos, Player player,
                                                  boolean harvest, net.minecraft.world.level.material.FluidState fluid) {
        return state.getValue(SUPPORTED) ? SharedSupport.destroy(world, pos, state, player)
                : super.onDestroyedByPlayer(state, world, pos, player, harvest, fluid);
    }

    @Override public void playerDestroy(Level world, Player player, BlockPos pos, BlockState state,
                                        BlockEntity entity, ItemStack tool) {
        if (state.getValue(SUPPORTED) && world.getBlockState(pos).is(this)) {
            var support = BlockContent.CONVEYOR_SUPPORT_BLOCK.get();
            support.playerDestroy(world, player, pos, support.defaultBlockState(), null, tool);
        } else super.playerDestroy(world, player, pos, state, entity, tool);
    }

    @Override
    public void appendHoverText(ItemStack stack, Item.TooltipContext context, List<Component> tooltip, TooltipFlag options) {
        String summary = kind == ChuteKind.ITEM ? "chute" : kind == ChuteKind.FLUID ? "fluid_chute" : "universal_chute";
        tooltip.add(Component.translatable("tooltip.conveyor_belt_plus." + summary + ".summary").withStyle(ChatFormatting.GRAY));
        if (kind == ChuteKind.UNIVERSAL) tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.universal_chute.replace").withStyle(ChatFormatting.YELLOW));
        if (kind.supports(false)) tooltip.add(Component.translatable("block.conveyor_belt_plus.chute.capacity",
                ConveyorConfig.chuteItems(tier),
                ConveyorConfig.chuteFilters(tier)).withStyle(ChatFormatting.AQUA));
        if (kind.supports(true)) tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.fluid_chute.capacity",
                ConveyorConfig.fluidAmount(tier),
                ConveyorConfig.fluidFilters(tier)).withStyle(ChatFormatting.AQUA));
        tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.chute.open").withStyle(ChatFormatting.GRAY));
        if (Screen.hasControlDown()) {
            if (kind.supports(false)) tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.chute.filters").withStyle(ChatFormatting.GRAY));
            if (kind.supports(true)) {
                tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.fluid_chute.filters").withStyle(ChatFormatting.GRAY));
                tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.fluid_chute.controls").withStyle(ChatFormatting.GRAY));
            }
            if (tier > 1) tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.chute.upgrade").withStyle(ChatFormatting.YELLOW));
            if (kind.supports(false) && ModList.get().isLoaded("ftbfiltersystem"))
                tooltip.add(Component.translatable("block.conveyor_belt_plus.chute.tooltip.ftbfilters").withStyle(ChatFormatting.GRAY));
        }
        super.appendHoverText(stack, context, tooltip, options);
    }
}
