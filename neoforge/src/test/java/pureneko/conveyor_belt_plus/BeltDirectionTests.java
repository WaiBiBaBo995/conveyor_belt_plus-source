package pureneko.conveyor_belt_plus;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity;
import pureneko.conveyor_belt_plus.blocks.ConveyorNodeUtil;
import pureneko.conveyor_belt_plus.compat.rts.RtsBeltDrafts;
import pureneko.conveyor_belt_plus.network.BeltTurn;
import pureneko.conveyor_belt_plus.registry.ComponentContent;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;
import pureneko.conveyor_belt_plus.registry.ItemContent;
import pureneko.conveyor_belt_plus.screen.SplitterMenu;
import pureneko.conveyor_belt_plus.util.BeltLayout;

import static net.minecraft.core.Direction.*;
import static pureneko.conveyor_belt_plus.BeltBuildTests.click;

@GameTestHolder(ConveyorBeltPlus.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BeltDirectionTests {
    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void inputFirstGuideDraft(GameTestHelper t) {
        var world = t.getLevel();
        var player = t.makeMockPlayer(GameType.SURVIVAL);
        var sink = t.absolutePos(new BlockPos(3, 95, 7));
        var guide = sink.east(4);
        world.setBlockAndUpdate(guide, BeltLayout.support(WEST));
        var draft = new ItemStack(ItemContent.BELT.get());
        draft.set(ComponentContent.BELT_START.get(), sink);
        draft.set(ComponentContent.BELT_DIR.get(), EAST);
        draft.set(ComponentContent.BELT_SUPPORT.get(), false);
        var stack = new ItemStack(ItemContent.BELT.get(), 2);
        RtsBeltDrafts.copySelection(draft, stack);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        t.assertTrue(Boolean.FALSE.equals(stack.get(ComponentContent.BELT_SUPPORT.get()))
                && click(player, guide, UP) && !click(player, guide, UP)
                && List.of(guide).equals(stack.get(ComponentContent.MIDPOINTS.get()))
                && sink.equals(stack.get(ComponentContent.BELT_START.get())) && stack.getCount() == 2,
                "SolarFlare input-first drafts retain their marker and add each guide once without spending belts");
        RtsBeltDrafts.clearSelection(stack);
        t.assertTrue(!stack.has(ComponentContent.BELT_SUPPORT.get()) && !stack.has(ComponentContent.MIDPOINTS.get()),
                "reset clears the input marker and guides");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void extendFromOutputStand(GameTestHelper t) {
        var world = t.getLevel();
        var player = t.makeMockPlayer(GameType.SURVIVAL);
        var a = t.absolutePos(new BlockPos(7, 188, 7));
        var b = a.east(5);
        var c = a.west(5);
        for (var pos : List.of(a, b, c)) world.setBlockAndUpdate(pos, BeltLayout.support(EAST));
        var stack = new ItemStack(ItemContent.BELT.get(), 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        var relay = ConveyorNodeUtil.support(world, a);
        t.assertTrue(click(player, a, UP) && click(player, b, UP)
                && stack.getCount() == 2 && !stack.has(ComponentContent.BELT_START.get())
                && !stack.has(ComponentContent.MIDPOINTS.get()) && b.equals(relay.link(EAST).target()),
                "plain clicks on stands complete A to B immediately");
        var old = relay.link(EAST);
        relay.retainCargo(EAST, .65f, new ItemStack(Items.DIAMOND, 7));
        var cargo = relay.pickupAccess(EAST).items();
        t.assertTrue(click(player, a, UP) && stack.getOrDefault(ComponentContent.BELT_REVERSE.get(), false)
                && a.equals(stack.get(ComponentContent.BELT_START.get())), "start at A's unused inlet");
        t.assertTrue(!click(player, a, UP) && stack.getCount() == 2
                && stack.getOrDefault(ComponentContent.BELT_REVERSE.get(), false), "reject self-loop and keep draft");
        t.assertTrue(click(player, c, UP) && stack.getCount() == 1 && !stack.has(ComponentContent.BELT_REVERSE.get())
                && !stack.has(ComponentContent.BELT_START.get()), "complete the reverse draft by clicking C");
        var source = ConveyorNodeUtil.support(world, c);
        t.assertTrue(a.equals(source.link(EAST).target()) && c.equals(relay.inputs().get(WEST))
                && old.equals(relay.link(EAST)) && cargo.size() == 1 && cargo.getFirst().progress == .65f,
                "C feeds A and the A to B route keeps its cargo");
        source.retainCargo(EAST, 1, new ItemStack(Items.IRON_INGOT, 2));
        source.tick(world, c, source.getBlockState(), source);
        t.assertTrue(source.pickupAccess(EAST).items().isEmpty() && cargo.size() == 2
                && cargo.getFirst().stack.is(Items.IRON_INGOT) && cargo.getFirst().stack.getCount() == 2
                && cargo.getLast().stack.is(Items.DIAMOND) && cargo.getLast().stack.getCount() == 7,
                "cargo travels C to A to B, with neither loss nor duplication");
        t.assertTrue(!click(player, a, UP) && !stack.has(ComponentContent.BELT_START.get()),
                "a connected relay cannot start a third route");
        var upstream = BeltBuildTests.chute(t, c.west(5), EAST);
        t.assertTrue(click(player, c, UP) && new BeltTurn(c, NORTH, false).apply(player)
                && click(player, upstream.getBlockPos(), UP) && stack.isEmpty()
                && c.equals(upstream.link(EAST).target()) && upstream.getOwnFacing() == EAST,
                "a fixed upstream interface keeps its output face despite the wheel setting");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void reverseFromBarrelAndProtectIntermediateBrace(GameTestHelper t) {
        var world = t.getLevel();
        var player = t.makeMockPlayer(GameType.SURVIVAL);
        var a = t.absolutePos(new BlockPos(12, 193, 7));
        var b = a.east(3);
        var c = a.west(21);
        var brace = c.east(16);
        world.setBlockAndUpdate(a, BeltLayout.support(EAST));
        world.setBlockAndUpdate(c.west(), Blocks.BARREL.defaultBlockState());
        BeltBuildTests.chute(t, b, WEST);
        var stack = new ItemStack(ItemContent.BELT.get(), 4);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ItemContent.CHUTE.get()));
        t.assertTrue(click(player, a, UP) && click(player, b, WEST) && click(player, a, UP), "draft upstream extension");
        t.assertTrue(!click(player, c.west(), EAST) && world.isEmptyBlock(c) && world.isEmptyBlock(brace)
                && stack.getCount() == 3 && player.getOffhandItem().getCount() == 1
                && stack.getOrDefault(ComponentContent.BELT_REVERSE.get(), false),
                "missing automatic support refunds the second belt and preserves the reverse draft");
        player.getInventory().setItem(11, new ItemStack(ItemContent.CONVEYOR_SUPPORT.get()));
        t.assertTrue(click(player, c.west(), EAST) && stack.getCount() == 1 && player.getOffhandItem().isEmpty()
                && player.getInventory().getItem(11).isEmpty(), "retry bills two belts, one support and one interface");
        var source = (ChuteBlockEntity) world.getBlockEntity(c);
        var crossing = ConveyorNodeUtil.support(world, brace);
        t.assertTrue(source.getOwnFacing() == EAST && a.equals(source.link(EAST).target())
                && source.link(EAST).mounts().cuts().equals(List.of(brace)) && crossing != null
                && crossing.crossingLinks().contains(source.link(EAST).key()),
                "charge every 16 blocks from the actual output, independent of click order");
        t.assertTrue(!click(player, brace, UP) && !stack.has(ComponentContent.BELT_START.get()),
                "cannot start at an automatic intermediate support");
        var branch = brace.north(4);
        BeltBuildTests.chute(t, branch, SOUTH);
        t.assertTrue(click(player, branch, SOUTH) && !click(player, brace, UP)
                && branch.equals(stack.get(ComponentContent.BELT_START.get()))
                && !stack.has(ComponentContent.MIDPOINTS.get()) && stack.getCount() == 1 && !crossing.anchored(),
                "a crossing cannot become an endpoint or waypoint, and rejection keeps the draft");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void reverseTurnAndCancel(GameTestHelper t) {
        var world = t.getLevel();
        var player = t.makeMockPlayer(GameType.SURVIVAL);
        var a = t.absolutePos(new BlockPos(12, 198, 7));
        // The 90° outlet bend clears the default 1.25-block radius and still fits one belt.
        var c = a.west(13);
        world.setBlockAndUpdate(a, BeltLayout.support(EAST));
        world.setBlockAndUpdate(c.below(), Blocks.STONE.defaultBlockState());
        BeltBuildTests.chute(t, a.east(3), WEST);
        var stack = new ItemStack(ItemContent.BELT.get(), 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ItemContent.CONVEYOR_SUPPORT.get()));
        t.assertTrue(click(player, a, UP) && click(player, a.east(3), WEST)
                && click(player, a, UP) && new BeltTurn(a, NORTH, false).apply(player), "turn reverse draft");
        player.setShiftKeyDown(true);
        stack.getItem().use(world, player, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        t.assertTrue(!stack.has(ComponentContent.BELT_START.get()) && !stack.has(ComponentContent.BELT_REVERSE.get())
                && !stack.has(ComponentContent.BELT_APPROACH.get()) && stack.getCount() == 2, "cancel clears reverse turn");
        t.assertTrue(click(player, a, UP) && new BeltTurn(a, NORTH, false).apply(player)
                && click(player, c.below(), UP) && stack.getCount() == 1 && player.getOffhandItem().isEmpty()
                && !stack.has(ComponentContent.BELT_APPROACH.get()), "place a turned free start on the ground");
        var source = ConveyorNodeUtil.support(world, c);
        var path = source.getRoutes().iterator().next().getBeltData();
        t.assertTrue(path.allPoints().getFirst().getB().equals(Vec3.atLowerCornerOf(NORTH.getNormal()))
                && path.allPoints().getLast().getB().equals(Vec3.atLowerCornerOf(EAST.getNormal()))
                && c.equals(ConveyorNodeUtil.support(world, a).inputs().get(WEST)),
                "the wheel changes the new start's tangent and leaves the downstream joint fixed");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void rotateAtFixedChute(GameTestHelper t) {
        var level = t.getLevel();
        var player = t.makeMockPlayer(GameType.SURVIVAL);
        var a = t.absolutePos(new BlockPos(2, 72, 8));
        var b = a.east(16);
        level.setBlockAndUpdate(a.west(), Blocks.BARREL.defaultBlockState());
        level.setBlockAndUpdate(b.east(), Blocks.BARREL.defaultBlockState());
        var belt = new ItemStack(ItemContent.BELT.get(), 3);
        player.setItemInHand(InteractionHand.MAIN_HAND, belt);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ItemContent.CHUTE.get(), 2));
        player.getInventory().setItem(11, new ItemStack(ItemContent.CONVEYOR_SUPPORT.get()));
        t.assertFalse(new BeltTurn(a, NORTH, false).apply(player), "a wheel packet cannot create a draft");
        t.assertTrue(click(player, a.west(), EAST), "select first device");
        t.assertFalse(new BeltTurn(b, NORTH, false).apply(player), "stale selection");
        t.assertFalse(new BeltTurn(a, UP, false).apply(player), "cannot rotate onto a vertical axis");
        t.assertFalse(new BeltTurn(a, NORTH, true).apply(player), "remote session required");
        player.getAbilities().mayBuild = false;
        t.assertFalse(new BeltTurn(a, NORTH, false).apply(player), "mayBuild checked server-side");
        player.getAbilities().mayBuild = true;
        t.assertTrue(new BeltTurn(a, EAST, false).apply(player), "opposite direction selected");
        t.assertFalse(click(player, b.east(), WEST), "cannot enter through the machine");
        var origin = belt.get(ComponentContent.BELT_ORIGIN.get());
        var straight = BeltLayout.plan(level, a, EAST, b, WEST, List.of(), origin, b.east(), WEST);
        t.assertTrue(straight != null && straight.blocked() == null && straight.units() == 1,
                "four turns allow the same straight connection, including the device boundary");
        t.assertTrue(new BeltTurn(a, WEST.getClockWise(), false).apply(player), "turn clockwise");
        var plan = BeltLayout.plan(level, a, EAST, b, WEST, List.of(), origin, b.east(),
                belt.get(ComponentContent.BELT_APPROACH.get()));
        t.assertTrue(plan != null && plan.blocked() == null && plan.in() == WEST && plan.units() == 2
                && plan.chutes() == 2 && plan.supports() == 1 && plan.cuts().size() == 1,
                "the same two interfaces with a longer curve need an extra belt and stand");
        double edge = plan.path().arcPath().position(1).x - b.getX() + .33;
        t.assertTrue(edge >= 14 / 16d && edge < 1, "the turned belt touches the chute rim and clears the machine");
        var obstruction = BlockPos.containing(plan.path().arcPath().position(.35));
        level.setBlockAndUpdate(obstruction, Blocks.BARREL.defaultBlockState());
        var blocked = BeltLayout.plan(level, a, EAST, b, WEST, List.of(), origin, b.east(), NORTH);
        t.assertTrue(blocked != null && obstruction.equals(blocked.blocked())
                && !click(player, b.east(), WEST), "the preview and server reject the same intervening machine");
        t.assertTrue(belt.getCount() == 3 && player.getOffhandItem().getCount() == 2 && level.isEmptyBlock(a)
                && level.isEmptyBlock(b), "rejections retain draft and materials");
        level.removeBlock(obstruction, false);
        t.assertTrue(click(player, b.east(), WEST), "commit selected approach");
        var source = (ChuteBlockEntity) level.getBlockEntity(a);
        var end = (ChuteBlockEntity) level.getBlockEntity(b);
        t.assertTrue(end.getOwnFacing() == WEST && source.link(EAST).inlet() == WEST
                && source.link(EAST).target().equals(b) && end.inputs().get(WEST).equals(a),
                "the clicked device, chute and physical side stay fixed");
        t.assertTrue(belt.getCount() == 1 && player.getOffhandItem().isEmpty() && player.getInventory().getItem(11).isEmpty()
                && !belt.has(ComponentContent.BELT_APPROACH.get()) && !belt.has(ComponentContent.BELT_START.get()),
                "debit the preview bill and end the draft");
        var data = source.saveWithFullMetadata(level.registryAccess());
        source.loadWithComponents(data, level.registryAccess());
        var path = source.getBeltData();
        t.assertTrue(path.allPoints().getLast().getB().equals(Vec3.atLowerCornerOf(SOUTH.getNormal()))
                && source.link(EAST).mounts().cuts().equals(plan.cuts()), "inlet tangent and support receipt persist");
        for (int i = 0; i <= 20; i++) t.assertTrue(path.arcPath().position(i / 20d)
                .distanceToSqr(plan.path().arcPath().position(i / 20d)) < 1e-10, "preview survives reload, sample " + i);
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void liftAndRotationReset(GameTestHelper t) {
        var level = t.getLevel();
        var player = t.makeMockPlayer(GameType.SURVIVAL);
        var a = t.absolutePos(new BlockPos(2, 76, 8));
        var b = a.east(16);
        var belt = new ItemStack(ItemContent.BELT.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, belt);
        level.setBlockAndUpdate(a.below(), Blocks.STONE.defaultBlockState());
        t.assertTrue(click(player, a.below(), UP) && new BeltTurn(a, SOUTH, false).apply(player), "turn ground endpoint");
        var ground = BeltLayout.plan(level, a, EAST, b, WEST, List.of(), null, b.below(), SOUTH);
        t.assertTrue(ground != null && ground.in() == SOUTH && ground.toPlace().get(b) == SOUTH
                && ground.chutes() == 0 && ground.supports() == 3, "free stand takes the turned inlet and stays in place");
        t.assertTrue(BeltLayout.plan(level, a, EAST, a.east(2), WEST, List.of(), null, null, SOUTH) == null,
                "reject an excessively tight corner");
        player.setShiftKeyDown(true);
        belt.getItem().use(level, player, InteractionHand.MAIN_HAND);
        t.assertFalse(belt.has(ComponentContent.BELT_APPROACH.get()) || belt.has(ComponentContent.BELT_START.get()),
                "sneak use clears the whole draft");
        player.setShiftKeyDown(false);
        level.setBlockAndUpdate(a.below(), Blocks.BARREL.defaultBlockState());
        t.assertTrue(click(player, a.below(), UP) && !new BeltTurn(a, EAST, false).apply(player), "no horizontal turn for lifts");
        var lift = BeltLayout.plan(level, a, UP, a.above(10), DOWN, List.of(), null, null, EAST);
        t.assertTrue(lift != null && lift.path().isVertical() && lift.in() == DOWN, "vertical alignment is preserved");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void twoViewersAndFourValveFaces(GameTestHelper t) {
        var splitter = SplitterValveTests.splitter(t, t.absolutePos(new BlockPos(3, 70, 8)));
        var first = t.makeMockPlayer(GameType.SURVIVAL);
        var second = t.makeMockPlayer(GameType.SURVIVAL);
        first.setPos(splitter.getBlockPos().getCenter().add(1, 0, 0));
        second.setPos(splitter.getBlockPos().getCenter().add(-1, 0, 0));
        var east = new SplitterMenu(11, first.getInventory(), splitter.getBlockPos(), EAST);
        var west = new SplitterMenu(11, second.getInventory(), splitter.getBlockPos(), WEST);
        first.containerMenu = east;
        second.containerMenu = west;
        t.assertTrue(east.initialFace == EAST && west.initialFace == WEST && east.slots.size() == 36
                && east.getSlot(0).x == 8 && east.getSlot(35).x == 152 && east.getSlot(35).y == 208,
                "clicked face and 36 real player slots align with the vanilla chest");
        t.assertFalse(east.edit(second, EAST, SplitterMenu.Control.ENABLED, 0, "false"),
                "matching container IDs do not grant access to another player's menu");
        for (var face : Direction.Plane.HORIZONTAL) {
            int rate = face.get3DDataValue();
            t.assertTrue(east.edit(first, face, SplitterMenu.Control.INPUT, 0, Integer.toString(rate))
                    && west.edit(second, face, SplitterMenu.Control.OUTPUT, 0, Integer.toString(rate + 20))
                    && east.edit(first, face, SplitterMenu.Control.TAG, 0, "#minecraft:logs")
                    && west.edit(second, face, SplitterMenu.Control.ITEM, 4, "minecraft:iron_ingot"),
                    "independent field edits from two viewers");
        }
        var tag = splitter.saveWithFullMetadata(t.getLevel().registryAccess());
        splitter.loadWithComponents(tag, t.getLevel().registryAccess());
        for (var face : Direction.Plane.HORIZONTAL) {
            var valve = west.splitter.valve(face);
            t.assertTrue(valve.inputRate() == face.get3DDataValue() && valve.outputRate() == face.get3DDataValue() + 20
                    && valve.rule(0).matches(new ItemStack(Items.OAK_LOG)) && valve.rule(4).matches(new ItemStack(Items.IRON_INGOT)),
                    "both viewers' writes survive reload on " + face);
        }
        t.succeed();
    }
}
