package pureneko.conveyor_belt_plus;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import pureneko.conveyor_belt_plus.blocks.BeltLink;
import pureneko.conveyor_belt_plus.blocks.BeltMining;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity;
import pureneko.conveyor_belt_plus.blocks.ConveyorNodeUtil;
import pureneko.conveyor_belt_plus.network.BeltTurn;
import pureneko.conveyor_belt_plus.registry.ComponentContent;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;
import pureneko.conveyor_belt_plus.registry.ItemContent;
import pureneko.conveyor_belt_plus.util.BeltLayout;

import static net.minecraft.core.Direction.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;
import static net.minecraft.world.InteractionHand.OFF_HAND;
import static pureneko.conveyor_belt_plus.BeltBuildTests.click;

@GameTestHolder(ConveyorBeltPlus.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BeltReconnectTests {
    private static Player builder(GameTestHelper t, BlockPos... supports) {
        var player = BeltBuildTests.player(t);
        player.setItemInHand(MAIN_HAND, new ItemStack(ItemContent.BELT.get(), 6));
        for (var pos : supports) t.getLevel().setBlockAndUpdate(pos, BeltLayout.support(EAST));
        return player;
    }

    private static void cut(GameTestHelper t, BlockPos source, BlockPos hit) {
        var miner = BeltBuildTests.player(t);
        miner.setGameMode(GameType.CREATIVE);
        miner.setPos(hit.getCenter().add(0, 1.5, 0));
        miner.setXRot(90);
        miner.setOnGround(true);
        t.assertTrue(BeltMining.hold(miner, new BeltLink.Key(source, EAST), false), "mine span at " + hit);
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void reattachLastSpanInEitherOrder(GameTestHelper t) {
        var w = t.getLevel();
        for (boolean looseFirst : new boolean[]{true, false}) {
            var a = BeltBuildTests.sky(t, new BlockPos(1, looseFirst ? 125 : 128, 6));
            var b = a.east(16);
            var c = b.east(4);
            var player = builder(t, a, b, c);
            t.assertTrue(click(player, a, UP) && click(player, c, UP), "build two spans");
            cut(t, a, b.east(2));
            var upstream = ConveyorNodeUtil.support(w, a);
            var tail = ConveyorNodeUtil.support(w, b);
            var loose = ConveyorNodeUtil.support(w, c);
            var original = upstream.link(EAST);
            t.assertTrue(original.target().equals(b) && !loose.anchored() && tail.incomingCut() != null,
                    "mining left one incoming segment and a loose support");
            upstream.retainCargo(EAST, 1, new ItemStack(Items.DIAMOND, 7));
            t.assertTrue(click(player, looseFirst ? c : b, UP) && click(player, looseFirst ? b : c, UP),
                    "reconnect the cut tail, loose support first = " + looseFirst);
            var held = player.getMainHandItem();
            t.assertTrue(original.equals(upstream.link(EAST)) && a.equals(tail.inputs().get(WEST))
                    && tail.link(EAST) != null && c.equals(tail.link(EAST).target()) && b.equals(loose.inputs().get(WEST))
                    && held.getCount() == 3 && !ComponentContent.BELT_START.contains(held),
                    "A to B stays intact and one belt buys B to C");
            upstream.tick(w, a, upstream.getBlockState(), upstream);
            var cargo = tail.pickupAccess(EAST).items();
            t.assertTrue(upstream.pickupAccess(EAST).items().isEmpty() && cargo.size() == 1
                    && cargo.getFirst().stack.is(Items.DIAMOND) && cargo.getFirst().stack.getCount() == 7,
                    "waiting cargo continued exactly once");
        }
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void selectGroundOrContainerBeforeTail(GameTestHelper t) {
        var w = t.getLevel();
        for (boolean container : new boolean[]{false, true}) {
            var a = BeltBuildTests.sky(t, new BlockPos(2, container ? 134 : 131, 6));
            var b = a.east(4);
            var c = b.east(5);
            var base = container ? c.east() : c.below();
            var player = builder(t, a, b);
            w.setBlockAndUpdate(base, (container ? Blocks.BARREL : Blocks.STONE).defaultBlockState());
            t.assertTrue(click(player, a, UP) && click(player, b, UP)
                    && click(player, base, container ? WEST : UP), "select unbuilt endpoint");
            var held = player.getMainHandItem();
            t.assertTrue(!click(player, b, UP) && held.getCount() == 5 && w.isEmptyBlock(c)
                    && c.equals(ComponentContent.BELT_START.get(held)), "missing parts keep the draft");
            player.setItemInHand(OFF_HAND, new ItemStack(container ? ItemContent.CHUTE.get() : ItemContent.CONVEYOR_SUPPORT.get()));
            t.assertTrue(click(player, b, UP) && player.getOffhandItem().isEmpty() && held.getCount() == 4,
                    "finish at existing tail after resupply, container = " + container);
            var target = ConveyorNodeUtil.get(w, c);
            t.assertTrue((container ? target instanceof ChuteBlockEntity : ConveyorNodeUtil.support(w, c) != null)
                    && b.equals(target.inputs().get(WEST)) && c.equals(ConveyorNodeUtil.support(w, b).link(EAST).target()),
                    "first click becomes the correctly oriented receiving endpoint");
        }
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void rejectMatchingEndsWithoutSpending(GameTestHelper t) {
        var w = t.getLevel();
        for (boolean tails : new boolean[]{true, false}) {
            var a = BeltBuildTests.sky(t, new BlockPos(1, tails ? 137 : 140, 6));
            var b = a.east(3);
            var c = b.east(5);
            var d = c.east(3);
            var player = builder(t, a, b, c, d);
            t.assertTrue(click(player, a, UP) && click(player, b, UP) && click(player, c, UP) && click(player, d, UP),
                    "two independent runs");
            var first = tails ? b : a;
            var second = tails ? d : c;
            var held = player.getMainHandItem();
            t.assertTrue(click(player, first, UP) && !click(player, second, UP)
                    && held.getCount() == 4 && first.equals(ComponentContent.BELT_START.get(held))
                    && b.equals(ConveyorNodeUtil.support(w, a).link(EAST).target())
                    && d.equals(ConveyorNodeUtil.support(w, c).link(EAST).target())
                    && !ConveyorNodeUtil.support(w, b).getRoutes().iterator().hasNext()
                    && !ConveyorNodeUtil.support(w, d).getRoutes().iterator().hasNext(),
                    "matching ends cannot replace either line, tails = " + tails);
        }
        t.succeed();
    }

    // Clear only this test's two narrow columns, including the ground block and upper lift.
    private static BlockPos liftLane(GameTestHelper t, boolean firstLane) {
        var local = new BlockPos(7, 148, firstLane ? 4 : 11);
        for (int offset = 3; offset <= 9; offset += 3)
            BeltBuildTests.sky(t, local.above(offset), -4, 1, -1, 1);
        return BeltBuildTests.sky(t, local, -4, 1, -1, 1);
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void verticalTailToGroundInEitherOrder(GameTestHelper t) {
        var w = t.getLevel();
        for (boolean groundFirst : new boolean[]{false, true}) {
            var c = liftLane(t, groundFirst);
            var b = c.above(4);
            var a = c.above(8);
            var player = builder(t, a, b);
            w.setBlockAndUpdate(c.below(), Blocks.STONE.defaultBlockState());
            player.setShiftKeyDown(true);
            t.assertTrue(click(player, a, DOWN), "start a descending lift");
            player.setShiftKeyDown(false);
            t.assertTrue(click(player, b, UP), "finish the lift at B");
            player.setItemInHand(OFF_HAND, new ItemStack(ItemContent.CONVEYOR_SUPPORT.get()));
            t.assertTrue(click(player, groundFirst ? c.below() : b, UP)
                    && click(player, groundFirst ? b : c.below(), UP),
                    "ordinary click continues a lift to the ground, ground first = " + groundFirst);
            var tail = ConveyorNodeUtil.support(w, b);
            var end = ConveyorNodeUtil.support(w, c);
            t.assertTrue(a.equals(tail.inputs().get(UP)) && tail.link(DOWN) != null
                    && c.equals(tail.link(DOWN).target()) && end != null && b.equals(end.inputs().get(UP))
                    && player.getOffhandItem().isEmpty() && player.getMainHandItem().getCount() == 4,
                    "the auto-placed stand receives from above and consumes one support and one belt");
        }
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void horizontalTailCannotBecomeLift(GameTestHelper t) {
        var w = t.getLevel();
        for (boolean tailFirst : new boolean[]{true, false}) {
            var b = liftLane(t, tailFirst);
            var a = b.west(4);
            var c = b.above(4);
            var d = b.above(8);
            var player = builder(t, a, b, c, d);
            t.assertTrue(click(player, a, UP) && click(player, b, UP), "eastbound line into B");
            player.setShiftKeyDown(true);
            t.assertTrue(click(player, c, UP), "start an ascending lift");
            player.setShiftKeyDown(false);
            t.assertTrue(click(player, d, UP), "finish the lift from C");
            var first = tailFirst ? b : c;
            t.assertTrue(click(player, first, UP) && !click(player, tailFirst ? c : b, UP),
                    "a fixed horizontal tail cannot turn upward, tail first = " + tailFirst);
            var tail = ConveyorNodeUtil.support(w, b);
            var head = ConveyorNodeUtil.support(w, c);
            t.assertTrue(a.equals(tail.inputs().get(WEST)) && tail.openDownstream()
                    && d.equals(head.link(UP).target()) && head.openUpstream()
                    && player.getMainHandItem().getCount() == 4 && first.equals(ComponentContent.BELT_START.get(player.getMainHandItem())),
                    "rejection preserves both original directions, materials and draft");
        }
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void fixedEndsIgnoreConflictingWheel(GameTestHelper t) {
        var w = t.getLevel();
        var a = BeltBuildTests.sky(t, new BlockPos(1, 143, 6));
        var b = a.east(16);
        var c = a.east(32);
        var d = c.east(4);
        var player = builder(t, a, b, c, d);
        t.assertTrue(click(player, a, UP) && click(player, d, UP), "build three spans");
        cut(t, a, b.east(7));
        t.assertTrue(click(player, b, UP) && new BeltTurn(b, EAST, false).apply(player)
                && click(player, c, UP), "a wheel turn cannot redirect a fixed inlet into its occupied outlet");
        var bridge = ConveyorNodeUtil.support(w, b).link(EAST);
        var downstream = ConveyorNodeUtil.support(w, c);
        t.assertTrue(bridge != null && c.equals(bridge.target()) && bridge.inlet() == WEST
                && b.equals(downstream.inputs().get(WEST)) && d.equals(downstream.link(EAST).target())
                && player.getMainHandItem().getCount() == 2, "one straight span restores the original flow");
        t.succeed();
    }
}
