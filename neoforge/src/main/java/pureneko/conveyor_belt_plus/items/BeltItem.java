package pureneko.conveyor_belt_plus.items;

import pureneko.conveyor_belt_plus.registry.ComponentContent;
import pureneko.conveyor_belt_plus.registry.ItemContent;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity;
import pureneko.conveyor_belt_plus.blocks.ConveyorNodeUtil;
import pureneko.conveyor_belt_plus.util.BeltTiers;
import pureneko.conveyor_belt_plus.util.BeltLayout;
import pureneko.conveyor_belt_plus.util.BeltConnection;
import pureneko.conveyor_belt_plus.compat.rts.RtsBeltDrafts;
import pureneko.conveyor_belt_plus.util.BeltPlacement;
import pureneko.conveyor_belt_plus.util.BeltSupplies;
import pureneko.conveyor_belt_plus.blocks.BeltMounts;
import pureneko.conveyor_belt_plus.blocks.ConveyorSupportBlockEntity;
import pureneko.conveyor_belt_plus.util.ChutePlacementPlan;
import pureneko.conveyor_belt_plus.util.SplineUtil;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Tuple;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** Selects endpoints and commits a complete belt only after all checks pass. */
public class BeltItem extends Item {

    private final int beltTier;

    public BeltItem(Properties settings) {
        this(settings, BeltTiers.STANDARD);
    }

    public BeltItem(Properties settings, int beltTier) {
        super(settings);
        this.beltTier = BeltTiers.normalize(beltTier);
    }

    public int getBeltTier() {
        return beltTier;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level world, Player user, net.minecraft.world.InteractionHand hand) {
        if (!world.isClientSide && user.isShiftKeyDown()) {
            var stack = user.getItemInHand(hand);
            RtsBeltDrafts.clearSelection(stack);
            user.displayClientMessage(Component.translatable("message.conveyor_belt_plus.reset"), true);
        }
        return super.use(world, user, hand);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        // Chests and most machines consume a normal right click before Item.useOn.
        var clicked = context.getClickedPos();
        var side = context.getClickedFace();
        var level = context.getLevel();
        if (ConveyorNodeUtil.get(level, clicked) == null
                && BeltLayout.isDevice(level, clicked, side))
            return useOn(context);
        return InteractionResult.PASS;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        var world = context.getLevel();
        var stack = context.getItemInHand();
        var player = context.getPlayer();
        if (player == null || !player.getAbilities().mayBuild) return InteractionResult.PASS;
        if (world.isClientSide) return InteractionResult.SUCCESS;

        if (pureneko.conveyor_belt_plus.compat.rts.RtsCompat.active(player)) {
            var node = ConveyorNodeUtil.at(context);
            var port = node instanceof ChuteBlockEntity chute ? chute.getOwnFacing() : interactionPort(context);
            if (node instanceof ConveyorSupportBlockEntity stand) port = stand.continuation(port);
            boolean finishingAtStand = node instanceof ConveyorSupportBlockEntity && RtsBeltDrafts.current(player).is(stack.getItem());
            if (player.isShiftKeyDown() && !finishingAtStand && node != null && node.outgoingBeltTier(port) > 0)
                return upgrade(context, port, node.outgoingBeltTier(port)); // Do not interpret either construction draft.
            return RtsBeltDrafts.use(player, stack, () -> useEndpoint(context));
        }
        return useEndpoint(context);
    }

    private InteractionResult upgrade(UseOnContext context, Direction port, int currentTier) {
        if (pureneko.conveyor_belt_plus.blocks.UpgradeInteractions.belt(context.getLevel(), context.getClickedPos(),
                port, context.getPlayer(), context.getItemInHand(), beltTier)) return InteractionResult.SUCCESS;
        if (currentTier >= beltTier) fail(context.getPlayer(), "upgrade_requires_higher");
        return InteractionResult.FAIL;
    }

    private InteractionResult useEndpoint(UseOnContext context) {
        var world = context.getLevel();
        var stack = context.getItemInHand();
        var player = context.getPlayer();

        var clickedPos = context.getClickedPos();
        var hasStart = stack.has(ComponentContent.BELT_START.get())
                && stack.has(ComponentContent.BELT_DIR.get());
        if (!hasStart) RtsBeltDrafts.clearSelection(stack);
        var origin = stack.get(ComponentContent.BELT_ORIGIN.get());
        if (origin != null && !origin.dimension().equals(world.dimension())) {
            fail(player, "wrong_dimension");
            return InteractionResult.FAIL;
        }

        var node = ConveyorNodeUtil.at(context);
        // SolarFlare pins a machine inlet with an explicit false support flag. It
        // handles Shift-clicks itself, but delegates plain guide clicks to us.
        if (hasStart && Boolean.FALSE.equals(stack.get(ComponentContent.BELT_SUPPORT.get()))
                && node instanceof ConveyorSupportBlockEntity && !player.isShiftKeyDown()) {
            var points = new ArrayList<>(stack.getOrDefault(ComponentContent.MIDPOINTS.get(), List.of()));
            if (points.contains(clickedPos) || clickedPos.equals(stack.get(ComponentContent.BELT_START.get()))) {
                fail(player, "midpoint_duplicate");
                return InteractionResult.FAIL;
            }
            if (points.size() >= 64 && pureneko.conveyor_belt_plus.compat.rts.RtsCompat.active(player))
                return InteractionResult.FAIL;
            points.add(clickedPos.immutable());
            stack.set(ComponentContent.MIDPOINTS.get(), List.copyOf(points));
            player.displayClientMessage(Component.translatable("message.conveyor_belt_plus.midpoint_added"), true);
            return InteractionResult.SUCCESS;
        }
        var position = node == null ? clickedPos.relative(context.getClickedFace()) : clickedPos;
        boolean reverse = hasStart && stack.getOrDefault(ComponentContent.BELT_REVERSE.get(), false);
        Direction port = interactionPort(context);
        if (node == null) {
            port = BeltLayout.facing(world, clickedPos, context.getClickedFace(),
                    context.getHorizontalDirection(), player.isShiftKeyDown(), !hasStart || reverse);
            if (!world.getBlockState(position).canBeReplaced()) {
                fail(player, "chute_position_blocked");
                return InteractionResult.FAIL;
            }
        } else if (node instanceof ChuteBlockEntity chute) {
            port = chute.getOwnFacing();
        } else if (node instanceof ConveyorSupportBlockEntity stand && !hasStart) {
            port = stand.continuation(player.isShiftKeyDown() ? context.getClickedFace() : context.getHorizontalDirection());
        }

        if (player.isShiftKeyDown() && node != null && !(hasStart && node instanceof ConveyorSupportBlockEntity)
                && node.outgoingBeltTier(port) > 0) {
            return upgrade(context, port, node.outgoingBeltTier(port));
        }
        if (node instanceof ChuteBlockEntity chute && chute.isUsed()) {
            fail(player, "chute_used");
            return InteractionResult.FAIL;
        }
        if (hasStart) {
            var connection = BeltConnection.resolve(world, stack, clickedPos, position, port, node,
                    getStoredMidpoints(stack, world));
            return buildConnection(connection, world, stack, player) ? InteractionResult.SUCCESS : InteractionResult.FAIL;
        }
        if (node instanceof ConveyorSupportBlockEntity stand) {
            if (stand.carriesThroughBelt()) {
                fail(player, "support_crossing");
                return InteractionResult.FAIL;
            }
            reverse = stand.openUpstream();
            if (reverse) port = port.getOpposite();
        }
        if (node != null && (node.isPortUsed(port) || !(reverse ? node.hasInputPort(port) : node.hasOutputPort(port)))) {
            fail(player, "port_used");
            return InteractionResult.FAIL;
        }
        stack.set(ComponentContent.BELT_ORIGIN.get(), GlobalPos.of(world.dimension(), clickedPos));
        stack.set(ComponentContent.BELT_START.get(), position);
        stack.set(ComponentContent.BELT_DIR.get(), port);
        if (node instanceof ConveyorSupportBlockEntity) stack.set(ComponentContent.BELT_SUPPORT.get(), true);
        if (reverse) stack.set(ComponentContent.BELT_REVERSE.get(), true);
        player.displayClientMessage(Component.translatable(reverse
                ? "message.conveyor_belt_plus.reverse_started" : "message.conveyor_belt_plus.started"), true);
        return InteractionResult.SUCCESS;
    }

    public static Direction supportInlet(BlockPos from, BlockPos to, Direction fallback) {
        if (from.getX() == to.getX() && from.getZ() == to.getZ())
            return from.getY() < to.getY() ? Direction.DOWN : Direction.UP;
        return BeltLayout.direction(from.getCenter().subtract(to.getCenter()), fallback);
    }

    private static Direction interactionPort(UseOnContext context) {
        return context.getClickedFace().getAxis().isHorizontal()
                ? context.getClickedFace() : context.getHorizontalDirection().getOpposite();
    }

    public static List<Tuple<BlockPos, Direction>> getStoredMidpoints(ItemStack stack, Level world) {
        var result = new ArrayList<Tuple<BlockPos, Direction>>();
        if (!stack.has(ComponentContent.MIDPOINTS.get())) return result;
        for (var point : stack.get(ComponentContent.MIDPOINTS.get())) {
            if (!world.hasChunkAt(point)) continue;
            var support = ConveyorNodeUtil.support(world, point);
            if (support != null) result.add(new Tuple<>(point, support.facing()));
        }
        return result;
    }

    /** SolarFlare 1.0.0 shadows this exact signature and supplies guides in cargo order. */
    @SuppressWarnings("unused")
    private boolean createBelt(BlockPos start, Direction out, List<Tuple<BlockPos, Direction>> guides,
                               BlockPos end, Direction in, Level world, ItemStack stack,
                               Player player, BlockPos clickedEnd, boolean supportEnd) {
        if (start == null || end == null || out == null || in == null) return fail(player, "invalid_path");
        var connection = new BeltConnection(start, out, end, in, guides, stack.get(ComponentContent.BELT_ORIGIN.get()),
                clickedEnd, stack.getOrDefault(ComponentContent.BELT_SUPPORT.get(), false), supportEnd,
                stack.get(ComponentContent.BELT_APPROACH.get()), false);
        return buildConnection(connection, world, stack, player);
    }

    private boolean buildConnection(BeltConnection connection, Level world, ItemStack beltStack, Player player) {
        var start = connection.start();
        var end = connection.end();
        var supports = connection.guides();
        if (supports.size() != beltStack.getOrDefault(ComponentContent.MIDPOINTS.get(), List.of()).size())
            return fail(player, "invalid_path");
        var layout = connection.plan(world);
        var error = connection.error(world, layout);
        if (error != null) return fail(player, error);
        if (layout == null) return fail(player, "turn_too_sharp");
        var startNode = connection.source(world);
        var endNode = connection.target(world);
        if (!SplineUtil.meetsMinimumIncline(layout.path().arcPath(),
                pureneko.conveyor_belt_plus.config.ConveyorConfig.minimumBeltAngle()))
            return fail(player, "minimum_angle");
        if (layout.blocked() != null) return fail(player, "brace_blocked", layout.blocked().toShortString());
        if (!BeltPlacement.allowed(player, start, startNode == null)
                || !BeltPlacement.allowed(player, end, endNode == null)
                || layout.braces().keySet().stream().anyMatch(pos -> !BeltPlacement.allowed(player, pos, layout.toPlace().containsKey(pos))))
            return fail(player, "build_denied");

        var inventory = ChutePlacementPlan.orderedInventory(player);
        var chutes = ChutePlacementPlan.select(inventory, layout.chutes(), player.isCreative(), new ItemStack(ItemContent.CHUTE.get()));
        if (chutes == null) return fail(player, "not_enough_chutes");
        var blocks = new java.util.LinkedHashMap<BlockPos, BlockState>();
        if (layout.start() == BeltLayout.End.CHUTE) blocks.put(start, chutes.state(0, layout.out()));
        if (layout.end() == BeltLayout.End.CHUTE) blocks.put(end, chutes.state(layout.chutes() - 1, layout.in()));
        layout.toPlace().forEach((pos, dir) -> blocks.put(pos, BeltLayout.support(dir)));

        try (var supplies = new BeltSupplies(player); var placement = new BeltPlacement(world)) {
            if (!supplies.reserveBelts(beltStack, layout.units()))
                return fail(player, "need_belts", layout.units());
            if (!supplies.reserveSupports(layout.supports()))
                return fail(player, "need_supports", layout.supports());
            if (!placement.place(player, blocks, connection.reverse() ? layout.out() : layout.in()))
                return fail(player, "build_denied");
            startNode = connection.source(world);
            endNode = connection.target(world);
            if (startNode == null || endNode == null || connection.error(world, layout) != null)
                return fail(player, "invalid_path");
            if (!chutes.consume(inventory)) return fail(player, "not_enough_chutes");
            var controls = supports.stream().map(Tuple::getA).toList();
            var receipt = BeltMounts.capture(world, layout.units(), List.copyOf(layout.braces().keySet()), controls)
                    .withCuts(layout.cuts()).withShape(layout.path());
            if (!startNode.connectPlanned(layout.out(), end, layout.in(), controls, beltTier, receipt)) {
                chutes.refund(inventory);
                return fail(player, "turn_too_sharp");
            }
            endNode.connectIncoming(layout.in(), start);
            RtsBeltDrafts.clearSelection(beltStack);
            if (!player.isCreative()) beltStack.shrink(1);
            supplies.commit();
            placement.commit();
        }
        player.displayClientMessage(Component.translatable("message.conveyor_belt_plus.built",
                layout.units(), layout.supports(), layout.chutes()), true);
        var playFrom = start.distToCenterSqr(player.position()) < end.distToCenterSqr(player.position()) ? start : end;
        world.playSound(null, playFrom, SoundEvents.BREEZE_WIND_CHARGE_BURST.value(),
                SoundSource.PLAYERS, 1f, 0.5f);
        return true;
    }

    private static boolean fail(Player player, String key, Object... args) {
        player.displayClientMessage(Component.translatable("message.conveyor_belt_plus." + key, args), true);
        return false;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag type) {
        var gray = net.minecraft.ChatFormatting.GRAY;
        tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.belt.summary").withStyle(gray));
        tooltip.add(Component.translatable("item.conveyor_belt_plus.belt.speed", BeltTiers.speed(beltTier))
                .withStyle(net.minecraft.ChatFormatting.AQUA));
        int span = pureneko.conveyor_belt_plus.config.ConveyorConfig.maxSpan();
        if (span > 0) tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.belt.span", span).withStyle(gray));
        tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.belt.connect").withStyle(gray));
        tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.belt.rotate").withStyle(gray));
        if (stack.has(ComponentContent.BELT_START.get()))
            tooltip.add(Component.translatable(stack.getOrDefault(ComponentContent.BELT_REVERSE.get(), false)
                    ? "tooltip.conveyor_belt_plus.belt.reverse_start" : "tooltip.conveyor_belt_plus.belt.start",
                    stack.get(ComponentContent.BELT_START.get()).toShortString()).withStyle(net.minecraft.ChatFormatting.YELLOW));
        if (stack.has(ComponentContent.MIDPOINTS.get()))
            tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.belt.supports",
                    stack.get(ComponentContent.MIDPOINTS.get()).size()).withStyle(gray));
        if (Screen.hasControlDown()) {
            tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.mine").withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.belt.interfaces").withStyle(gray));
            tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.belt.reset").withStyle(gray));
            tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.belt.pickup").withStyle(gray));
            tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.belt.insert").withStyle(gray));
            if (beltTier > 1) tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.belt.upgrade")
                    .withStyle(net.minecraft.ChatFormatting.YELLOW));
        } else tooltip.add(Component.translatable("message.conveyor_belt_plus.show_extra")
                .withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        super.appendHoverText(stack, context, tooltip, type);
    }

}
