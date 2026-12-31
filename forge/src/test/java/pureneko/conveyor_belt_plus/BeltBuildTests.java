package pureneko.conveyor_belt_plus;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import pureneko.conveyor_belt_plus.blocks.*;
import pureneko.conveyor_belt_plus.config.ConveyorConfig;
import pureneko.conveyor_belt_plus.registry.*;
import pureneko.conveyor_belt_plus.util.BeltLayout;

@GameTestHolder(ConveyorBeltPlus.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BeltBuildTests {
    private static final String ID = ConveyorBeltPlus.MOD_ID;

    // Forge 1.20.1 places the template underground. Elevated cases need free sky even in normal terrain.
    static BlockPos sky(GameTestHelper t, BlockPos local) {
        return sky(t, local, -2, 66, -4, 6);
    }

    // Curved cuts and reverse extensions may run north or west of the starting point.
    static BlockPos sky(GameTestHelper t, BlockPos local, int minX, int maxX, int minZ, int maxZ) {
        var pos = t.absolutePos(local).atY(156 + local.getY());
        // Forge clears only the 16x6x16 template. These longer lanes live above it.
        // Only the isolated GameTest server may reset a previously saved test lane.
        var world = t.getLevel();
        if (world.getServer() instanceof net.minecraft.gametest.framework.GameTestServer) {
            var from = pos.offset(minX, -1, minZ);
            var to = pos.offset(maxX, local.getY() == 34 ? 10 : 1, maxZ);
            for (var p : BlockPos.betweenClosed(from, to)) {
                if (!world.isEmptyBlock(p)) world.setBlock(p.immutable(), Blocks.AIR.defaultBlockState(), 2 | 32);
            }
            for (var item : world.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                    new net.minecraft.world.phys.AABB(from, to.offset(1, 1, 1))))
                item.discard();
        }
        return pos;
    }

    // Forge invokes ServerPlayer-only criteria when ItemStack.useOn consumes a click.
    static net.minecraftforge.common.util.FakePlayer player(GameTestHelper t) {
        var player = new net.minecraftforge.common.util.FakePlayer(t.getLevel(),
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "ConveyorTest"));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        return player;
    }

    static boolean click(Player player, BlockPos pos, Direction face) {
        var hit = new BlockHitResult(pos.getCenter(), face, pos, false);
        var context = new UseOnContext(player, InteractionHand.MAIN_HAND, hit);
        return player.getMainHandItem().useOn(context).consumesAction();
    }

    static ChuteBlockEntity chute(GameTestHelper test, BlockPos pos, Direction dir) {
        test.getLevel().setBlockAndUpdate(pos, BlockContent.CHUTE_BLOCK.get().defaultBlockState().setValue(ChuteBlock.FACING, dir));
        return (ChuteBlockEntity) test.getLevel().getBlockEntity(pos);
    }

    @GameTest(template = "empty", templateNamespace = ID)
    public static void lengthAndPickaxe(GameTestHelper t) {
        var level = t.getLevel();
        for (var block : BlockContent.BLOCKS.getEntries())
            t.assertTrue(block.get().defaultBlockState().is(BlockTags.MINEABLE_WITH_PICKAXE), "pickaxe tag: " + block.getId());
        t.assertTrue(ConveyorConfig.maxSpan() == 16, "default span");
        int y = 9;
        for (int n : new int[] {1, 12, 16, 17, 32, 33, 48, 64}) {
            var a = BeltBuildTests.sky(t, new BlockPos(2, y++, 4));
            var b = a.east(n);
            level.setBlockAndUpdate(a.west(), Blocks.BARREL.defaultBlockState());
            level.setBlockAndUpdate(b.east(), Blocks.BARREL.defaultBlockState());
            var layout = BeltLayout.plan(level, a, Direction.EAST, b, Direction.WEST, List.of());
            t.assertTrue(layout != null && layout.units() == (n + 15) / 16
                    && layout.supports() == (n - 1) / 16 && layout.chutes() == 2, "bill for " + n + " blocks: " + layout);
            for (int k = 16; k < n; k += 16)
                t.assertTrue(layout.toPlace().containsKey(a.east(k)), "support at exactly " + k);
        }
        var a = BeltBuildTests.sky(t, new BlockPos(3, 18, 6));
        var lift = BeltLayout.plan(level, a, Direction.UP, a.above(32), Direction.DOWN, List.of());
        t.assertTrue(lift != null && lift.units() == 2 && lift.supports() == 3 && lift.braces().containsKey(a.above(16)), "free vertical endpoints and lift brace");
        var slope = BeltLayout.plan(level, a, Direction.EAST, a.east(15).above(10), Direction.WEST, List.of());
        t.assertTrue(slope != null && slope.units() == 2 && slope.braces().size() == 1, "incline uses arc length");
        var nearBoundary = BeltLayout.plan(level, a, Direction.EAST, a.east(16).above(), Direction.WEST, List.of());
        t.assertTrue(nearBoundary != null && nearBoundary.units() == 2 && nearBoundary.braces().size() == 1
                && nearBoundary.braces().containsKey(a.east(15).above()) && nearBoundary.supports() == 3,
                "a slight incline over 16 must not merge the final brace into the end stand");
        var guide = a.east(6).south();
        level.setBlockAndUpdate(guide, BeltLayout.support(Direction.EAST));
        var turn = BeltLayout.plan(level, a, Direction.EAST, a.east(12), Direction.WEST,
                List.of(new net.minecraft.util.Tuple<>(guide, Direction.EAST)));
        t.assertTrue(turn != null && turn.path().totalLength() > 12 && turn.units() == 1
                && turn.supports() == 2 && turn.braces().containsKey(guide), "manual S bend reuses a real guide and costs one belt");
        t.assertTrue(BeltLayout.units(1024, 0) == 1 && BeltLayout.units(32.00000000001, 16) == 2, "disabled limit, float tolerance");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ID)
    public static void useClickedFaceAndRememberFreeStart(GameTestHelper t) {
        var world = t.getLevel();
        var player = BeltBuildTests.player(t);
        player.setYRot(0);
        var start = BeltBuildTests.sky(t, new BlockPos(2, 34, 3));
        var end = start.above(5);
        world.setBlockAndUpdate(start.below(), Blocks.BARREL.defaultBlockState());
        world.setBlockAndUpdate(end.above(), Blocks.BARREL.defaultBlockState());
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.BELT.get(), 3));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ItemContent.CHUTE.get(), 2));
        t.assertTrue(click(player, start.below(), Direction.UP) && click(player, end.above(), Direction.DOWN)
                && world.getBlockEntity(start) instanceof ChuteBlockEntity source && source.link(Direction.UP) != null
                && source.link(Direction.UP).inlet() == Direction.DOWN && player.getOffhandItem().isEmpty(),
                "automatic lift attaches to the actual top and bottom of the two containers");

        var a = start.above(9);
        var b = a.east(6);
        var c = b.east(6);
        world.setBlockAndUpdate(a.below(), Blocks.STONE.defaultBlockState());
        world.setBlockAndUpdate(b.below(), Blocks.STONE.defaultBlockState());
        world.setBlockAndUpdate(a.south(), Blocks.BARREL.defaultBlockState());
        world.setBlockAndUpdate(b.north(), Blocks.BARREL.defaultBlockState());
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ItemContent.CONVEYOR_SUPPORT.get(), 2));
        t.assertTrue(click(player, a.below(), Direction.UP) && click(player, b.below(), Direction.UP)
                && player.getOffhandItem().isEmpty() && world.getBlockEntity(a) instanceof ConveyorSupportBlockEntity stand
                && stand.link(Direction.EAST).target().equals(b), "unrelated adjacent containers do not steal free endpoints");
        world.setBlockAndUpdate(c, BeltLayout.support(Direction.NORTH));
        t.assertTrue(click(player, b, Direction.UP), "start continuation");
        player.setShiftKeyDown(true);
        t.assertTrue(click(player, c, Direction.UP) && player.getMainHandItem().isEmpty()
                && world.getBlockEntity(c) instanceof ConveyorSupportBlockEntity endStand
                && b.equals(endStand.inputs().get(Direction.WEST)), "sneak to finish at an existing stand without another charge");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ID)
    public static void disabledSpanAndLegacyBends(GameTestHelper t) {
        var level = t.getLevel();
        var start = BeltBuildTests.sky(t, new BlockPos(2, 56, 3));
        var end = start.east(32);
        int oldSpan = ConveyorConfig.maxSpan();
        try {
            ConveyorConfig.MAX_SPAN.set(0);
            var layout = BeltLayout.plan(level, start, Direction.EAST, end, Direction.WEST, List.of());
            t.assertTrue(layout != null && layout.units() == 1 && layout.braces().isEmpty()
                    && layout.supports() == 2, "disabled span still anchors both free ends");
        } finally {
            ConveyorConfig.MAX_SPAN.set(oldSpan);
        }
        var source = chute(t, start, Direction.EAST);
        var target = chute(t, end, Direction.WEST);
        var bend = start.east(10).south(3);
        level.setBlockAndUpdate(bend, BeltLayout.support(Direction.EAST));
        t.assertTrue(source.connectOutgoing(Direction.EAST, end, Direction.WEST, List.of(bend), 1), "turn on a guide");
        target.connectIncoming(Direction.WEST, start);
        // Load exactly the old endpoint and guide fields, without a 3.9 construction receipt.
        var old = source.saveWithFullMetadata();
        old.remove("beltUnits");
        old.remove("beltBraces");
        old.remove("guideDirections");
        old.remove("explicitEndpoints");
        old.putLong("sourceBeltPos", 0);
        source.load(old);
        source.tick(level, start, source.getBlockState(), source);
        var receipt = source.link(Direction.EAST);
        t.assertTrue(receipt.mounts().units() == 1 && receipt.mounts().braces().equals(List.of(bend))
                && ((ConveyorSupportBlockEntity) level.getBlockEntity(bend)).crossingLinks().contains(receipt.key()),
                "old guide mapped to original one-belt route");
        var before = source.getBeltData().arcPath().position(.35);
        level.removeBlock(bend, false);
        var saved = source.saveWithFullMetadata();
        var restored = new ChuteBlockEntity(start, source.getBlockState());
        restored.setLevel(level);
        restored.load(saved);
        t.assertTrue(restored.link(Direction.EAST).equals(receipt)
                && restored.getBeltData().arcPath().position(.35).distanceToSqr(before) < 1.0e-8,
                "mining a guide and loading a fresh block entity preserves curve and original cost");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ID)
    public static void buildCostRollbackAndUpgrade(GameTestHelper t) {
        var world = t.getLevel();
        var start = BeltBuildTests.sky(t, new BlockPos(3, 24, 2));
        var end = start.east(32);
        var mid = start.east(16);
        var player = BeltBuildTests.player(t);
        var inv = player.getInventory();
        var held = new ItemStack(ItemContent.BELT.get());
        player.setItemInHand(InteractionHand.MAIN_HAND, held);
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ItemContent.CHUTE.get(), 2));
        world.setBlockAndUpdate(start.west(), Blocks.BARREL.defaultBlockState());
        world.setBlockAndUpdate(end.east(), Blocks.BARREL.defaultBlockState());
        t.assertTrue(click(player, start.west(), Direction.EAST), "begin from container");
        t.assertFalse(click(player, end.east(), Direction.WEST), "one belt short");
        inv.setItem(11, new ItemStack(ItemContent.BELT.get()));
        t.assertFalse(click(player, end.east(), Direction.WEST), "missing support");
        t.assertTrue(inv.getItem(11).getCount() == 1, "second belt slot refunded");
        inv.setItem(12, new ItemStack(ItemContent.CONVEYOR_SUPPORT.get()));
        world.setBlockAndUpdate(mid, Blocks.STONE.defaultBlockState());
        t.assertFalse(click(player, end.east(), Direction.WEST), "intermediate brace obstructed");
        t.assertTrue(world.getBlockState(mid).is(Blocks.STONE), "obstruction intact");
        world.removeBlock(mid, false);
        Consumer<BlockEvent.EntityMultiPlaceEvent> deny = event -> {
            if (event.getEntity() == player) event.setCanceled(true);
        };
        MinecraftForge.EVENT_BUS.addListener(deny);
        try {
            t.assertFalse(click(player, end.east(), Direction.WEST), "protection can veto whole build");
        } finally { MinecraftForge.EVENT_BUS.unregister(deny); }
        t.assertTrue(world.isEmptyBlock(start) && world.isEmptyBlock(end) && world.isEmptyBlock(mid)
                && ComponentContent.BELT_START.contains(held) && held.getCount() == 1
                && inv.getItem(11).getCount() == 1 && inv.getItem(12).getCount() == 1
                && player.getOffhandItem().getCount() == 2, "all positions, draft and real slots restored");
        t.assertTrue(click(player, end.east(), Direction.WEST), "retry from draft");
        t.assertTrue(held.isEmpty() && inv.getItem(11).isEmpty() && inv.getItem(12).isEmpty()
                && player.getOffhandItem().isEmpty(), "two chutes + two belts + one support");
        var source = (ChuteBlockEntity) world.getBlockEntity(start);
        var receipt = source.link(Direction.EAST);
        t.assertTrue(receipt.mounts().units() == 2 && receipt.mounts().braces().equals(List.of(mid)), "receipt installed");
        var data = source.saveWithFullMetadata();
        source.load(data);
        t.assertTrue(source.link(Direction.EAST).equals(receipt), "receipt round trip");
        world.removeBlock(mid, false);
        source.tick(world, start, source.getBlockState(), source);
        t.assertTrue(source.getBeltData() != null && source.link(Direction.EAST) != null, "mined brace doesn't break line");
        player.setShiftKeyDown(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.ADVANCED_BELT.get()));
        t.assertFalse(UpgradeInteractions.belt(world, start, Direction.EAST, player, player.getMainHandItem(), 2), "upgrade needs two units");
        inv.setItem(9, new ItemStack(ItemContent.ADVANCED_BELT.get()));
        t.assertTrue(UpgradeInteractions.belt(world, start, Direction.EAST, player, player.getMainHandItem(), 2)
                && inv.countItem(ItemContent.BELT.get()) == 2 && inv.countItem(ItemContent.ADVANCED_BELT.get()) == 0,
                "upgrade charges and returns actual whole-route cost");
        data.remove("beltUnits"); data.remove("beltBraces");
        source.load(data);
        t.assertTrue(source.link(Direction.EAST).mounts().units() == 1, "old route retains original price");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ID)
    public static void freeEndStopsAndContinues(GameTestHelper t) {
        var world = t.getLevel();
        var a = BeltBuildTests.sky(t, new BlockPos(1, 27, 6));
        var b = a.east(32);
        var c = b.east(6);
        var source = chute(t, a, Direction.EAST);
        chute(t, c, Direction.WEST);
        world.setBlockAndUpdate(b.below(), Blocks.STONE.defaultBlockState());
        var player = BeltBuildTests.player(t);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.BELT.get(), 3));
        player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(ItemContent.CONVEYOR_SUPPORT.get(), 2));
        t.assertTrue(click(player, a, Direction.UP) && click(player, b.below(), Direction.UP), "to free ground");
        var support = (ConveyorSupportBlockEntity) world.getBlockEntity(b);
        t.assertTrue(support != null && support.anchored() && player.getOffhandItem().isEmpty()
                && player.getMainHandItem().getCount() == 1, "free end costs 2 belts and 2 supports");
        var cargo = new ChuteBlockEntity.BeltItem(1, 4, new ItemStack(Items.DIAMOND, 40));
        source.pickupAccess(Direction.EAST).items().add(cargo);
        source.tick(world, a, source.getBlockState(), source);
        t.assertTrue(cargo.stack.getCount() == 40 && source.pickupAccess(Direction.EAST).items().size() == 1, "wait at end");
        t.assertTrue(click(player, b, Direction.UP) && click(player, c, Direction.UP), "continue existing endpoint");
        source.tick(world, a, source.getBlockState(), source);
        t.assertTrue(source.pickupAccess(Direction.EAST).items().isEmpty()
                && support.pickupAccess(Direction.EAST).items().iterator().next().stack.getCount() == 40, "forward without loss");
        t.succeed();
    }
}
