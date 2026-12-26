package pureneko.conveyor_belt_plus;

import java.util.HashSet;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import pureneko.conveyor_belt_plus.blocks.*;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;
import pureneko.conveyor_belt_plus.util.BeltLayout;
import static net.minecraft.core.Direction.*;

@GameTestHolder(ConveyorBeltPlus.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BeltDyeTests {
    private static Player aim(GameTestHelper t, BlockPos pos) {
        var player = t.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        player.setPos(pos.getCenter().add(0, 1.5, 0));
        player.setXRot(90);
        player.setYRot(0);
        player.setYHeadRot(0);
        player.setOnGround(true);
        player.setShiftKeyDown(true);
        return player;
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void manualAutomaticContinuationAndWash(GameTestHelper t) {
        var w = t.getLevel();
        var a = t.absolutePos(new BlockPos(1, 116, 3));
        var guide = a.east(5);
        var mid = a.east(16);
        var join = a.east(24);
        var end = a.east(31);
        var side = end.south(5);
        var source = BeltBuildTests.chute(t, a, EAST);
        for (var p : List.of(guide, mid, join)) w.setBlockAndUpdate(p, BeltLayout.support(EAST));
        var relay = ConveyorNodeUtil.support(w, join);
        var split = SplitterValveTests.splitter(t, end);
        var sink = BeltBuildTests.chute(t, side, NORTH);
        t.assertTrue(source.connectOutgoing(EAST, join, WEST, List.of(guide), 1), "source");
        relay.connectIncoming(WEST, a);
        source.installMounts(EAST, BeltMounts.capture(w, 2, List.of(guide, mid), List.of(guide)).withCuts(List.of(mid)));
        t.assertTrue(relay.connectOutgoing(EAST, end, WEST, List.of(), 1), "continuation");
        split.connectIncoming(WEST, join);
        t.assertTrue(split.connectOutgoing(SOUTH, side, NORTH, List.of(), 1), "other branch");
        sink.connectIncoming(NORTH, end);
        var key = new BeltLink.Key(a, EAST);
        var clicked = a.east(10);
        var player = aim(t, clicked);
        var red = new ItemStack(Items.RED_DYE, 4);
        player.setItemInHand(InteractionHand.MAIN_HAND, red);
        source.retainCargo(EAST, .425f, new ItemStack(Items.COAL, 7));
        t.assertTrue(BeltDye.paint(player, key, false), "single dye over cargo");
        var colors = source.getBeltPaint();
        t.assertTrue(colors.boundaries().length == 2 && colors.colorAt(.1) == -1 && colors.colorAt(.8) == -1
                && colors.colorAt(.42) == BeltDye.rgb((DyeItem) red.getItem()), "manual and automatic boundaries");
        t.assertTrue(!BeltDye.paint(player, key, false) && red.getCount() == 3, "same dye costs nothing");
        t.assertTrue(source.upgradeOutgoingBelt(EAST, 2), "tier upgrade");
        source.loadWithComponents(source.saveWithFullMetadata(w.registryAccess()), w.registryAccess());
        t.assertTrue(source.getBeltPaint().equals(colors) && source.pickupAccess(EAST).items().getFirst().stack.getCount() == 7,
                "reload keeps paint and cargo");
        var bucket = new ItemStack(Items.WATER_BUCKET);
        player.setItemInHand(InteractionHand.MAIN_HAND, bucket);
        t.assertTrue(BeltDye.paint(player, key, false) && source.getBeltPaint().isEmpty()
                && bucket.is(Items.WATER_BUCKET), "wash without spilling");
        player.setItemInHand(InteractionHand.MAIN_HAND, red);
        player.setShiftKeyDown(false);
        player.setPos(join.east(3).getCenter().add(0, 1.5, 0));
        var second = new BeltLink.Key(join, EAST);
        t.assertTrue(BeltDye.paint(player, second, true) && red.getCount() == 2
                && source.getBeltPaint().colorAt(.01) == colors.colorAt(.42)
                && relay.link(EAST).mounts().paint().equals(source.getBeltPaint())
                && split.link(SOUTH).mounts().paint().isEmpty(), "walk backward and stop at splitter");
        relay.loadWithComponents(relay.saveWithFullMetadata(w.registryAccess()), w.registryAccess());
        t.assertTrue(relay.link(EAST).mounts().paint().equals(source.getBeltPaint()), "route persisted");
        t.assertTrue(!BeltDye.paint(player, second, true) && red.getCount() == 2, "same whole line is free");
        player.setItemInHand(InteractionHand.MAIN_HAND, bucket);
        player.setPos(clicked.getCenter().add(0, 1.5, 0));
        t.assertTrue(BeltDye.paint(player, key, true) && source.getBeltPaint().isEmpty()
                && relay.link(EAST).mounts().paint().isEmpty() && bucket.getCount() == 1, "forward wash");
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, red);
        w.setBlockAndUpdate(clicked.above(), Blocks.STONE.defaultBlockState());
        t.assertTrue(!BeltDye.paint(player, key, false) && red.getCount() == 2, "blocked ray");
        w.removeBlock(clicked.above(), false);
        player = t.makeMockPlayer(net.minecraft.world.level.GameType.CREATIVE);
        player.setPos(clicked.getCenter().add(0, 1.5, 0));
        player.setXRot(90);
        player.setOnGround(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, red);
        t.assertTrue(BeltDye.paint(player, key, false) && red.getCount() == 2, "creative leaves dye");
        player.setPos(a.east(20).getCenter().add(0, 1.5, 0));
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        player.setShiftKeyDown(false);
        t.assertTrue(BeltMining.hold(player, key, false), "cut last paid span");
        t.assertTrue(source.getBeltPaint().colorAt(.12) == -1 && source.getBeltPaint().colorAt(.65) == colors.colorAt(.42),
                "retained window remaps the two runs");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void registeredDyes(GameTestHelper t) {
        var a = t.absolutePos(new BlockPos(1, 123, 3));
        var b = a.east(8);
        var source = BeltBuildTests.chute(t, a, EAST);
        var end = BeltBuildTests.chute(t, b, WEST);
        t.assertTrue(source.connectOutgoing(EAST, b, WEST, List.of(), 1), "connect");
        end.connectIncoming(WEST, a);
        var player = aim(t, a.east(4));
        var key = new BeltLink.Key(a, EAST);
        var palette = new HashSet<Integer>();
        int vanilla = 0, depot = 0;
        for (var item : BuiltInRegistries.ITEM) {
            if (!(item instanceof DyeItem dye)) continue;
            var id = BuiltInRegistries.ITEM.getKey(item);
            if (id.getNamespace().equals("minecraft")) vanilla++;
            else if (id.getNamespace().equals("dye_depot")) depot++;
            else continue;
            var stack = new ItemStack(dye, 2);
            player.setItemInHand(InteractionHand.MAIN_HAND, stack);
            int rgb = BeltDye.rgb(dye);
            t.assertTrue(palette.add(rgb) && BeltDye.paint(player, key, false) && stack.getCount() == 1
                    && source.getBeltPaint().colorAt(0) == rgb && source.getBeltPaint().colorAt(1) == rgb, "apply " + id);
        }
        boolean required = Boolean.getBoolean("conveyor.testDyeDepot");
        t.assertTrue(vanilla == 16 && (depot == 16 || !required && depot == 0), "check active dye counts");
        ConveyorBeltPlus.LOGGER.info("Belt dye interaction passed for {} vanilla + {} Dye Depot colors", vanilla, depot);
        t.succeed();
    }
}
