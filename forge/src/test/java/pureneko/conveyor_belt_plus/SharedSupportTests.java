package pureneko.conveyor_belt_plus;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.Tuple;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import pureneko.conveyor_belt_plus.blocks.*;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;
import pureneko.conveyor_belt_plus.registry.ItemContent;
import pureneko.conveyor_belt_plus.util.BeltLayout;

@GameTestHolder(ConveyorBeltPlus.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SharedSupportTests {
    private static final String ID = ConveyorBeltPlus.MOD_ID;
    private static final Direction E = Direction.EAST, W = Direction.WEST, N = Direction.NORTH, S = Direction.SOUTH;

    private static boolean use(Player player, BlockPos pos, Direction face, Vec3 local) {
        var hit = new BlockHitResult(Vec3.atLowerCornerOf(pos).add(local), face, pos, false);
        return player.getMainHandItem().useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit)).consumesAction();
    }

    private static int drops(GameTestHelper t, BlockPos pos, net.minecraft.world.item.Item type) {
        return t.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                        new net.minecraft.world.phys.AABB(pos).inflate(.8)).stream()
                .filter(entity -> entity.getItem().is(type)).mapToInt(entity -> entity.getItem().getCount()).sum();
    }

    private static void mine(GameTestHelper t, Player player, BlockPos pos, double x, double y, boolean support) {
        var level = t.getLevel();
        var state = level.getBlockState(pos);
        player.setYRot(0);
        player.setYHeadRot(0); // LivingEntity.pick uses head yaw, randomized on construction.
        player.setXRot(0);
        player.setPos(pos.getX() + x, pos.getY() + y - player.getEyeHeight(), pos.getZ() - 2);
        var hit = (BlockHitResult) player.pick(player.getBlockReach(), 1, false);
        t.assertTrue(hit.getType() == HitResult.Type.BLOCK && pos.equals(hit.getBlockPos())
                && SharedSupport.hitSupport(level, pos, hit.getLocation()) == support, "ray hit wrong part " + hit.getType()
                        + " at " + hit.getBlockPos() + ", " + hit.getLocation() + " expected " + pos
                        + " support=" + support + " state=" + state + " eye=" + player.getEyePosition()
                        + " hit block=" + level.getBlockState(hit.getBlockPos()));
        var separate = support ? pureneko.conveyor_belt_plus.registry.BlockContent.CONVEYOR_SUPPORT_BLOCK.get().defaultBlockState()
                : state.setValue(ChuteBlock.SUPPORTED, false);
        t.assertTrue(state.getDestroyProgress(player, level, pos) == separate.getDestroyProgress(player, level, pos),
                "shared-cell progress follows the part under the cursor");
        var entity = level.getBlockEntity(pos);
        int chutes = drops(t, pos, ItemContent.CHUTE.get()), stands = drops(t, pos, ItemContent.CONVEYOR_SUPPORT.get());
        t.assertTrue(state.getCloneItemStack(hit, level, pos, player)
                .is(support ? ItemContent.CONVEYOR_SUPPORT.get() : ItemContent.CHUTE.get()), "pick block matches selected part");
        t.assertTrue(state.onDestroyedByPlayer(level, pos, player, true, state.getFluidState()), "remove selected part");
        state.getBlock().playerDestroy(level, player, pos, state, entity, ItemStack.EMPTY);
        t.assertTrue(drops(t, pos, ItemContent.CHUTE.get()) == chutes + (support ? 0 : 1)
                && drops(t, pos, ItemContent.CONVEYOR_SUPPORT.get()) == stands + (support ? 1 : 0),
                "exactly one selected construction component returned");
    }

    @GameTest(template = "empty", templateNamespace = ID)
    public static void waitingEndDockUndockAndAdopt(GameTestHelper t) {
        var level = t.getLevel();
        var player = BeltBuildTests.player(t);
        var a = BeltBuildTests.sky(t, new BlockPos(1, 35, 3));
        var b = a.east(5);
        var source = BeltBuildTests.chute(t, a, E);
        level.setBlockAndUpdate(b, BeltLayout.support(E));
        level.setBlockAndUpdate(b.east(), Blocks.BARREL.defaultBlockState());
        var inventory = (Container) level.getBlockEntity(b.east());
        var support = ConveyorNodeUtil.support(level, b);
        t.assertTrue(source.connectOutgoing(E, b, W, List.of(), 1), "build to free end");
        support.connectIncoming(W, a);
        source.retainCargo(E, 1, new ItemStack(Items.DIAMOND, 11));
        source.tick(level, a, source.getBlockState(), source);
        t.assertTrue(inventory.isEmpty() && source.pickupAccess(E).items().size() == 1, "free end waits");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.CHUTE.get(), 2));
        t.assertTrue(BeltBuildTests.click(player, b, Direction.UP)
                && player.getMainHandItem().getCount() == 1, "one interface charged at existing stand");
        var chute = (ChuteBlockEntity) level.getBlockEntity(b);
        t.assertTrue(chute.getOwnFacing() == W && chute.support() != null && chute.support().inputs().get(W).equals(a),
                "adjacent barrel selected without changing the input");
        var standalone = SupportPose.create(b, E, source.getBeltData());
        t.assertTrue(chute.support().pose().parts().size() > standalone.parts().size()
                && source.getBeltData().arcPath().position(1).distanceToSqr(b.getCenter()) < .0001,
                "fitted roller plate bridges a free end without moving the route");
        source.tick(level, a, source.getBlockState(), source);
        t.assertTrue(inventory.countItem(Items.DIAMOND) == 11 && source.pickupAccess(E).items().isEmpty(), "dock once");
        mine(t, player, b, .95, .8, false);
        t.assertTrue(level.getBlockEntity(b) instanceof ConveyorSupportBlockEntity remaining
                && remaining.inputs().get(W).equals(a), "remove only the interface");
        source.retainCargo(E, 1, new ItemStack(Items.DIAMOND, 9));
        source.tick(level, a, source.getBlockState(), source);
        t.assertTrue(inventory.countItem(Items.DIAMOND) == 11 && source.pickupAccess(E).items().size() == 1, "wait again");
        player.setPos(a.getCenter());
        t.assertTrue(BeltBuildTests.click(player, b.east(), W), "attach by clicking neighbour");
        mine(t, player, b, .5, .04, true);
        t.assertTrue(level.getBlockEntity(b) instanceof ChuteBlockEntity remaining && remaining.support() == null
                && a.equals(remaining.inputs().get(W)), "compatible interface owns the end");
        source.tick(level, a, source.getBlockState(), source);
        t.assertTrue(inventory.countItem(Items.DIAMOND) == 20 && source.pickupAccess(E).items().isEmpty(), "20/20 delivered");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ID)
    public static void addStandToActiveChute(GameTestHelper t) {
        var level = t.getLevel();
        var player = BeltBuildTests.player(t);
        var a = BeltBuildTests.sky(t, new BlockPos(2, 39, 5));
        var b = a.east(5);
        var source = BeltBuildTests.chute(t, a, E);
        var target = BeltBuildTests.chute(t, b, W);
        t.assertTrue(source.connectOutgoing(E, b, W, List.of(), 2), "active sender");
        target.connectIncoming(W, a);
        source.retainCargo(E, .4f, new ItemStack(Items.DIAMOND, 13));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.CONVEYOR_SUPPORT.get()));
        t.assertTrue(BeltBuildTests.click(player, a, Direction.UP) && player.getMainHandItem().isEmpty()
                && source.support() != null && source.link(E).tier() == 2, "support charged without displacing chute");
        mine(t, player, a, .075, .75, false);
        var stand = ConveyorNodeUtil.support(level, a);
        t.assertTrue(stand != null && stand.link(E).target().equals(b)
                && stand.pickupAccess(E).items().getFirst().stack.getCount() == 13, "support inherits belt and cargo");
        player.setPos(b.getCenter());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.CHUTE.get()));
        t.assertTrue(BeltBuildTests.click(player, a, E), "remount sender");
        mine(t, player, a, .5, .04, true);
        var restored = (ChuteBlockEntity) level.getBlockEntity(a);
        t.assertTrue(restored.support() == null && restored.link(E).tier() == 2 && restored.link(E).target().equals(b)
                && restored.pickupAccess(E).items().size() == 1 && restored.pickupAccess(E).items().getFirst().progress == .4f
                && restored.pickupAccess(E).items().getFirst().stack.getCount() == 13, "aligned chute adopts original output");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ID)
    public static void throughAndChuteStayIndependent(GameTestHelper t) {
        var level = t.getLevel();
        var player = BeltBuildTests.player(t);
        var a = BeltBuildTests.sky(t, new BlockPos(1, 43, 6));
        var b = a.east(3);
        var c = b.east(3);
        var d = b.north(4);
        var source = BeltBuildTests.chute(t, a, E);
        var target = BeltBuildTests.chute(t, c, W);
        BeltBuildTests.chute(t, d, S);
        level.setBlockAndUpdate(b, BeltLayout.support(E));
        level.setBlockAndUpdate(b.south(), Blocks.BARREL.defaultBlockState());
        var stand = ConveyorNodeUtil.support(level, b);
        t.assertTrue(source.connectOutgoing(E, b, W, List.of(), 1)
                && stand.connectOutgoing(E, c, W, List.of(), 1), "through route");
        stand.connectIncoming(W, a);
        target.connectIncoming(W, b);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.CHUTE.get()));
        t.assertTrue(BeltBuildTests.click(player, b, Direction.UP), "install independent chute");
        var chute = (ChuteBlockEntity) level.getBlockEntity(b);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.BELT.get()));
        t.assertTrue(use(player, b, N, new Vec3(.5, .7, .875)) && BeltBuildTests.click(player, d, S)
                && d.equals(chute.getTarget()), "clicking the plate builds a separate route");
        source.retainCargo(E, 1, new ItemStack(Items.GOLD_INGOT, 3));
        source.tick(level, a, source.getBlockState(), source);
        chute.retainCargo(N, .3f, new ItemStack(Items.DIAMOND, 5));
        var nbt = chute.saveWithFullMetadata();
        chute.load(nbt);
        t.assertTrue(ConveyorNodeUtil.route(level, b, E) == chute.support() && ConveyorNodeUtil.route(level, b, N) == chute
                && chute.support().link(E).target().equals(c) && chute.pickupAccess(E).items().size() == 1
                && chute.pickupAccess(E).items().getFirst().stack.getCount() == 3
                && chute.pickupAccess(N).items().getFirst().stack.getCount() == 5
                && ((Container)level.getBlockEntity(b.south())).isEmpty(), "two owners survive NBT without diversion");
        mine(t, player, b, .5, .04, true);
        t.assertTrue(chute.support() == null && chute.link(N).target().equals(d)
                && chute.pickupAccess(N).items().getFirst().stack.getCount() == 5
                && source.link(E) == null && target.inputs().isEmpty()
                && drops(t, b, ItemContent.BELT.get()) == 2 && drops(t, b, Items.GOLD_INGOT) == 3
                && drops(t, b, Items.DIAMOND) == 0, "only the two unanchored edges are removed");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ID)
    public static void cradleFollowsFixedCurve(GameTestHelper t) {
        var a = BeltBuildTests.sky(t, new BlockPos(1, 50, 3));
        var b = a.east(24).above(9);
        var data = ChuteBlockEntity.BeltData.createAt(a, E, b, W,
                List.of(new Tuple<>(a.east(9).south(3).above(4), E)), false, 0, 0, a.getCenter(), b.getCenter());
        double before = data.totalLength();
        var pos = BlockPos.containing(data.arcPath().position(.61));
        var frame = SupportPose.create(pos, E, data);
        var expected = data.arcPath().position(data.arcPath().nearestProgress(pos.getCenter()));
        var actual = frame.surface().scale(1/16d).add(Vec3.atLowerCornerOf(pos)).add(0, .045, 0);
        t.assertTrue(actual.distanceToSqr(expected) < 1e-10 && frame.tangent().y > .05
                && Math.abs(frame.tangent().z) > .02 && Math.abs(frame.tangent().dot(frame.normal())) < 1e-6
                && before == data.totalLength() && SupportPose.CLEARANCE == 12, "pitch, bend, offset and unchanged distance");
        var lift = ChuteBlockEntity.BeltData.createAt(a, Direction.UP, a.above(10), Direction.DOWN,
                List.of(), false, 0, 0, a.getCenter(), a.above(10).getCenter());
        var clamp = SupportPose.create(a.above(4), N, lift);
        t.assertTrue(clamp.lift() && clamp.normal().z == 1 && Math.abs(clamp.surface().z - .33 * 16) < .001,
                "vertical jaws behind carrier");
        t.succeed();
    }
}
