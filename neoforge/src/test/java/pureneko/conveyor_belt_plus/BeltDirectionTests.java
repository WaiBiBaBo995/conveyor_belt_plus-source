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
