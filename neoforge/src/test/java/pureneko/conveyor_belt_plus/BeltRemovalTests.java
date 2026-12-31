package pureneko.conveyor_belt_plus;

import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import pureneko.conveyor_belt_plus.blocks.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import pureneko.conveyor_belt_plus.config.ConveyorConfig;
import pureneko.conveyor_belt_plus.registry.*;
import pureneko.conveyor_belt_plus.util.BeltLayout;
import pureneko.conveyor_belt_plus.util.FluidPackets;
import static net.minecraft.core.Direction.*;

@GameTestHolder(ConveyorBeltPlus.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BeltRemovalTests {
    // Isolate single-tick cutting, veto and refund tests from ordinary mining time.
    private static boolean fastMine(Player player, BeltLink.Key key, boolean whole) {
        if (!player.isCreative()) player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 20, 30));
        try { return BeltMining.hold(player, key, whole); }
        finally { player.removeEffect(MobEffects.DIG_SPEED); }
    }

    private static Player lookDown(GameTestHelper t, BlockPos point) {
        var player = t.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(point.getCenter().add(0, 1.5, 0));
        player.setXRot(90);
        player.setYRot(0);
        player.setYHeadRot(0);
        player.setOnGround(true);
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_PICKAXE));
        return player;
    }

    private static void join(GameTestHelper t, BlockPos a, Direction dir, BlockPos b, List<BlockPos> braces, int cost) {
        var level = t.getLevel();
        var source = ConveyorNodeUtil.get(level, a);
        var target = ConveyorNodeUtil.get(level, b);
        t.assertTrue(source.connectOutgoing(dir, b, dir.getOpposite(), List.of(), 1), "join test nodes");
        target.connectIncoming(dir.getOpposite(), a);
        source.installMounts(dir, BeltMounts.capture(level, cost, braces, List.of()));
    }


    private static int drops(GameTestHelper t, BlockPos pos, net.minecraft.world.item.Item item) {
        return t.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(1)).stream()
                .filter(e -> e.getItem().is(item)).mapToInt(e -> e.getItem().getCount()).sum();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void thirtyTwoPlusEight(GameTestHelper t) {
        var w = t.getLevel();
        int y = 75;
        for (int distance : new int[]{5, 20, 36, -5, -20, -36}) {
            var a = t.absolutePos(new BlockPos(1, y, 2));
            y += 5;
            var bend = a.east(6);
            var mid = a.east(16);
            var anchor = a.east(32);
            var end = a.east(40);
            var other = end.south(5);
            var chute = BeltBuildTests.chute(t, a, EAST);
            for (var pos : List.of(bend, mid, anchor)) w.setBlockAndUpdate(pos, BeltLayout.support(EAST));
            var relay = (ConveyorSupportBlockEntity) w.getBlockEntity(anchor);
            var splitter = SplitterValveTests.splitter(t, end);
            BeltBuildTests.chute(t, other, NORTH);
            t.assertTrue(chute.connectOutgoing(EAST, anchor, WEST, List.of(bend), 1), "first run");
            relay.connectIncoming(WEST, a);
            chute.installMounts(EAST, BeltMounts.capture(w, 2, List.of(bend, mid), List.of(bend)).withCuts(List.of(mid)));
            join(t, anchor, EAST, end, List.of(), 1);
            join(t, end, SOUTH, other, List.of(), 1);
            t.assertTrue(splitter.acceptFromBelt(new ItemStack(Items.COAL, 21), WEST), "seed buffer");
            chute.retainCargo(EAST, .2f, new ItemStack(Items.DIAMOND, 96));
            chute.retainCargo(EAST, .75f, FluidPackets.create(new FluidStack(Fluids.LAVA, 1234)));
            relay.retainCargo(EAST, .6f, new ItemStack(Items.IRON_INGOT, 17));
            var at = a.east(Math.abs(distance));
            var player = lookDown(t, at);
            var key = new BeltLink.Key(Math.abs(distance) > 32 ? anchor : a, EAST);
            t.assertTrue(fastMine(player, key, distance < 0), "mine at " + distance);
            t.assertTrue(drops(t, at, ItemContent.BELT.get()) == (distance < 0 ? 3 : 1)
                    && drops(t, at, Items.IRON_INGOT) == (distance < 0 || distance == 36 ? 17 : 0)
                    && drops(t, at, Items.DIAMOND) == (distance < 0 || distance == 5 ? 96 : 0), "refund " + distance);
            var fluid = w.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(1)).stream()
                    .mapToInt(e -> FluidPackets.amount(e.getItem())).sum();
            t.assertTrue(fluid == (distance < 0 || distance == 20 ? 1234 : 0), "fluid parcel " + distance);
            t.assertTrue(w.getBlockEntity(a) == chute && w.getBlockEntity(bend) != null && w.getBlockEntity(mid) != null
                    && w.getBlockEntity(anchor) == relay && w.getBlockEntity(end) == splitter && splitter.isPortUsed(SOUTH)
                    && splitter.getCachedItemCount() == 21 && w.getBlockEntity(other) != null, "parts, branch and cache");
            var stand = (ConveyorSupportBlockEntity) w.getBlockEntity(mid);
            if (distance == 5) {
                t.assertTrue(chute.link(EAST) == null && stand.link(EAST).target().equals(anchor)
                        && FluidPackets.amount(stand.pickupAccess(EAST).items().getFirst().stack) == 1234, "downstream retained");
                float before = stand.pickupAccess(EAST).items().getFirst().progress;
                stand.tick(w, mid, stand.getBlockState(), stand);
                t.assertTrue(stand.pickupAccess(EAST).items().getFirst().progress > before, "downstream moves");
            } else if (distance == 20) {
                var original = chute.getBeltData().arcPath().position(.33);
                chute.loadWithComponents(chute.saveWithFullMetadata(w.registryAccess()), w.registryAccess());
                t.assertTrue(chute.link(EAST).target().equals(mid) && chute.link(EAST).mounts().units() == 1
                        && original.distanceToSqr(chute.getBeltData().arcPath().position(.33)) < 1e-9
                        && relay.inputs().isEmpty() && relay.link(EAST) != null, "retained arc and ports after reload");
                var waiting = chute.pickupAccess(EAST).items().getFirst();
                waiting.progress(1);
                chute.tick(w, a, chute.getBlockState(), chute);
                t.assertTrue(chute.pickupAccess(EAST).items().size() == 1 && waiting.stack.getCount() == 96, "wait");
                player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.BELT.get()));
                t.assertTrue(BeltBuildTests.click(player, mid, UP), "start at cut");
                player.setShiftKeyDown(true);
                t.assertTrue(BeltBuildTests.click(player, anchor, UP)
                        && player.getMainHandItem().isEmpty(), "rejoin costs a belt");
                chute.tick(w, a, chute.getBlockState(), chute);
                t.assertTrue(chute.pickupAccess(EAST).items().isEmpty() && stand.pickupAccess(EAST).items().size() == 1
                        && stand.pickupAccess(EAST).items().getFirst().stack.getCount() == 96, "resumes once");
            } else if (distance == 36) {
                t.assertTrue(chute.link(EAST).target().equals(anchor) && relay.link(EAST) == null, "last only");
            } else t.assertTrue(chute.link(EAST) == null && !stand.anchored() && !relay.anchored()
                    && !splitter.isPortUsed(WEST), "Ctrl stops at splitter");
        }
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void bracesAndLostAnchors(GameTestHelper t) {
        var w = t.getLevel();
        for (int i = 0; i < 4; i++) {
            var a = t.absolutePos(new BlockPos(1, 111 + i * 4, 4));
            var mid = a.east(16);
            var b = a.east(32);
            var c = b.east(8);
            var source = BeltBuildTests.chute(t, a, EAST);
            w.setBlockAndUpdate(mid, BeltLayout.support(EAST));
            w.setBlockAndUpdate(b, BeltLayout.support(EAST));
            BeltBuildTests.chute(t, c, WEST);
            var stand = (ConveyorSupportBlockEntity) w.getBlockEntity(mid);
            var relay = (ConveyorSupportBlockEntity) w.getBlockEntity(b);
            t.assertTrue(source.connectOutgoing(EAST, b, WEST, List.of(mid), 1), "manual guide");
            relay.connectIncoming(WEST, a);
            source.installMounts(EAST, BeltMounts.capture(w, 2, List.of(mid), List.of(mid)));
            if (i == 0 || i == 1) {
                if (i == 1) w.removeBlock(mid, false);
                var at = a.east(20);
                t.assertTrue(fastMine(lookDown(t, at), new BeltLink.Key(a, EAST), false)
                        && drops(t, at, ItemContent.BELT.get()) == i + 1
                        && (i == 1 ? source.link(EAST) == null : source.link(EAST).target().equals(mid)),
                        "dual-purpose guide or missing boundary " + i);
            } else {
                source.retainCargo(EAST, .8f, new ItemStack(Items.DIAMOND, 32));
                if (i == 2) join(t, b, EAST, c, List.of(), 1);
                w.removeBlock(b, false);
                t.assertTrue(stand.inputs().get(WEST).equals(a) && source.link(EAST).target().equals(mid)
                        && drops(t, b, ItemContent.BELT.get()) == (i == 3 ? 1 : 2)
                        && drops(t, b, Items.DIAMOND) == 32, "lost adjacent sections " + i);
            }
        }
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void shortBendAndCreative(GameTestHelper t) {
        var w = t.getLevel();
        for (int i = 0; i < 2; i++) {
            var a = t.absolutePos(new BlockPos(1, 54 + i * 5, 4));
            var b = a.east(12);
            var guide = a.east(6).south();
            var chute = BeltBuildTests.chute(t, a, EAST);
            var end = BeltBuildTests.chute(t, b, WEST);
            w.setBlockAndUpdate(guide, BeltLayout.support(EAST));
            t.assertTrue(chute.connectOutgoing(EAST, b, WEST, List.of(guide), 1), "short bend");
            end.connectIncoming(WEST, a);
            chute.installMounts(EAST, BeltMounts.capture(w, 1, List.of(guide), List.of(guide)));
            chute.retainCargo(EAST, .8f, new ItemStack(Items.DIAMOND, 20));
            var point = chute.getBeltData().arcPath().position(i == 0 ? .24 : .76);
            var player = i == 0 ? lookDown(t, a) : t.makeMockPlayer(GameType.CREATIVE);
            player.setPos(point.add(0, 1.5, 0));
            player.setXRot(90);
            var hit = BlockPos.containing(point);
            t.assertTrue(fastMine(player, new BeltLink.Key(a, EAST), false) && chute.link(EAST) == null
                    && w.getBlockEntity(guide) != null && drops(t, hit, Items.DIAMOND) == 20
                    && drops(t, hit, ItemContent.BELT.get()) == 1 - i, "short bend / creative " + i);
        }
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void bothSidesOfGapSurviveReload(GameTestHelper t) {
        var w = t.getLevel();
        var a = t.absolutePos(new BlockPos(-24, 145, 3));
        var end = a.east(64);
        var source = BeltBuildTests.chute(t, a, EAST);
        var target = BeltBuildTests.chute(t, end, WEST);
        var cuts = List.of(a.east(16), a.east(32), a.east(48));
        for (var pos : cuts) w.setBlockAndUpdate(pos, BeltLayout.support(EAST));
        join(t, a, EAST, end, cuts, 4);
        source.retainCargo(EAST, .10f, new ItemStack(Items.REDSTONE, 28));
        source.retainCargo(EAST, .40f, new ItemStack(Items.GOLD_INGOT, 70));
        source.retainCargo(EAST, .70f, FluidPackets.create(new FluidStack(Fluids.WATER, 947)));
        source.retainCargo(EAST, .95f, new ItemStack(Items.SNOWBALL, 64));
        var hit = a.east(26);
        t.assertTrue(fastMine(lookDown(t, hit), new BeltLink.Key(a, EAST), false)
                && drops(t, hit, Items.GOLD_INGOT) == 70 && drops(t, hit, ItemContent.BELT.get()) == 1,
                "only the second span drops");
        var tail = ConveyorNodeUtil.support(w, a.east(32));
        for (var node : List.of(source, tail, target))
            node.loadWithComponents(node.saveWithFullMetadata(w.registryAccess()), w.registryAccess());
        t.assertTrue(source.link(EAST).target().equals(a.east(16)) && tail.link(EAST).target().equals(end)
                && tail.link(EAST).mounts().units() == 2 && target.inputs().get(WEST).equals(a.east(32))
                && source.pickupAccess(EAST).items().getFirst().stack.getCount() == 28
                && tail.pickupAccess(EAST).items().size() == 2, "both sides and new ownership");
        hit = a.east(54);
        t.assertTrue(fastMine(lookDown(t, hit), new BeltLink.Key(a.east(32), EAST), false),
                "can mine reloaded fragment " + tail.link(EAST));
        t.assertTrue(drops(t, hit, Items.SNOWBALL) == 64 && drops(t, hit, ItemContent.BELT.get()) == 1,
                "recut drops " + drops(t, hit, Items.SNOWBALL) + " snowballs and " + drops(t, hit, ItemContent.BELT.get()) + " belts");
        t.assertTrue(tail.link(EAST) != null && tail.link(EAST).target().equals(a.east(48))
                && tail.link(EAST).mounts().units() == 1, "reindexed brace " + tail.link(EAST));
        t.assertTrue(FluidPackets.amount(tail.pickupAccess(EAST).items().getFirst().stack) == 947,
                "recut a saved fragment without duplicating a packet");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void rejoinOffCentreCuts(GameTestHelper t) {
        var w = t.getLevel();
        for (var dir : List.of(EAST, WEST, SOUTH, NORTH)) {
            int rise = dir == SOUTH ? 1 : dir == NORTH ? -1 : 0;
            var side = dir.getClockWise();
            // Aim down above the template's barrier roof, including on the uphill lane.
            var middle = t.absolutePos(new BlockPos(7, 165 + 5 * dir.get2DDataValue(), 7));
            var a = middle.relative(dir.getOpposite(), 6);
            var first = a.relative(dir, 4);
            var second = a.relative(dir, 8).relative(side).above(rise);
            var b = second.relative(dir, 4);
            for (var pos : List.of(a, first, second, b)) w.setBlockAndUpdate(pos, BeltLayout.support(dir));

            // A three-unit receipt with four-block spans keeps both cuts in the same test area.
            join(t, a, dir, b, List.of(first, second), 3);
            var source = ConveyorNodeUtil.support(w, a);
            var left = ConveyorNodeUtil.support(w, first);
            var right = ConveyorNodeUtil.support(w, second);
            var arc = source.pickupAccess(dir).data().arcPath();
            var player = lookDown(t, middle);
            player.setPos(arc.position(.5).add(0, 1.5, 0));
            t.assertTrue(fastMine(player, new BeltLink.Key(a, dir), false), "cut middle span " + dir);
            var before = source.pickupAccess(dir).data();
            var after = right.pickupAccess(dir).data();
            t.assertTrue(before.arcPath().position(1).distanceTo(first.getCenter()) > .1
                    && after.arcPath().position(0).distanceTo(second.getCenter()) > .1, "off-centre cuts " + dir);

            player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ItemContent.BELT.get()));
            // Repair both slopes from downstream, retaining one forward Shift-click compatibility case.
            boolean reverse = rise != 0;
            t.assertTrue(BeltBuildTests.click(player, reverse ? second : first, UP), "start at retained end " + dir);
            player.setShiftKeyDown(dir == WEST);
            t.assertTrue(BeltBuildTests.click(player, reverse ? first : second, UP) && player.getMainHandItem().isEmpty(),
                    "complete missing span " + dir);
            var bridge = left.pickupAccess(dir).data();
            assertJoin(t, before, bridge, "first " + dir);
            assertJoin(t, bridge, after, "second " + dir);
            var loaded = reloadPath(left, dir);
            assertJoin(t, reloadPath(source, dir), loaded, "reloaded first " + dir);
            assertJoin(t, loaded, reloadPath(right, dir), "reloaded second " + dir);

            // Simulate an already repaired world saved by the centre-snapping builder.
            var old = ChuteBlockEntity.BeltData.createAt(first, dir, second, dir.getOpposite(),
                    List.of(), false, 0, 0, first.getCenter(), second.getCenter());
            var paint = BeltPaint.EMPTY.fill(0, .5, 0x0080ff);
            left.setBeltPaint(dir, paint);
            left.retainCargo(dir, .05f, new ItemStack(Items.DIAMOND, 7));
            var saved = left.saveWithFullMetadata(w.registryAccess());
            left.link(dir).mounts().withShape(old).write(
                    saved.getList("outgoing", net.minecraft.nbt.Tag.TAG_COMPOUND).getCompound(0));
            left.loadWithComponents(saved, w.registryAccess());
            t.assertTrue(left.pickupAccess(dir).data().arcPath().position(0).equals(first.getCenter()),
                    "old bridge starts at block centre");
            for (int i = 0; i < 40; i++) left.tick(w, first, left.getBlockState(), left);
            var repaired = reloadPath(left, dir);
            assertJoin(t, before, repaired, "old save first " + dir);
            assertJoin(t, repaired, after, "old save second " + dir);
            t.assertTrue(left.link(dir).mounts().paint().equals(paint) && left.link(dir).mounts().units() == 1
                    && left.pickupAccess(dir).items().size() == 1
                    && left.pickupAccess(dir).items().getFirst().stack.getCount() == 7,
                    "aligning an old repair keeps paint, cost and cargo");
        }
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void shortRetainedSpans(GameTestHelper t) {
        var world = t.getLevel();
        for (boolean keepStart : List.of(true, false)) {
            var start = t.absolutePos(new BlockPos(2, keepStart ? 190 : 195, 3));
            var end = start.east(9).south(2);
            var cut = keepStart ? start.east() : end.west();
            for (var pos : List.of(start, cut, end)) world.setBlockAndUpdate(pos, BeltLayout.support(EAST));
            join(t, start, EAST, end, List.of(cut), 2);
            var source = ConveyorNodeUtil.support(world, start);
            var original = source.pickupAccess(EAST).data();
            var player = lookDown(t, start);
            player.setPos(original.arcPath().position(.5).add(0, 1.5, 0));
            t.assertTrue(fastMine(player, new BeltLink.Key(start, EAST), false), "mine longer span");
            var kept = keepStart ? source : ConveyorNodeUtil.support(world, cut);
            var live = kept.pickupAccess(EAST).data();
            for (var data : List.of(live, reloadPath(kept, EAST))) {
                t.assertTrue(data.totalLength() > .9 && data.totalLength() < 1, "sub-block arc between adjacent stands");
                var first = data.allPoints().getFirst();
                var last = data.allPoints().getLast();
                t.assertTrue((keepStart ? first : last).getB().equals(
                        (keepStart ? original.allPoints().getFirst() : original.allPoints().getLast()).getB()),
                        "uncut port keeps its exact tangent");
                var cutTangent = (keepStart ? last : first).getB();
                t.assertTrue(cutTangent.x > .95 && cutTangent.z > .01
                        && Math.abs(cutTangent.length() - 1) < 1e-8, "curved cut direction " + cutTangent);
            }
        }

        // An even smaller window can fit entirely within a single cached edge.
        var a = new BlockPos(0, 0, 0);
        for (var dir : List.of(EAST, UP, DOWN)) {
            var b = dir == EAST ? a.east(8).above(3) : a.relative(dir, 8);
            var original = ChuteBlockEntity.BeltData.createAt(a, dir, b, dir.getOpposite(),
                    List.of(), false, 0, 0, a.getCenter(), b.getCenter());
            var tiny = BeltShape.of(original).slice(.25, .75).slice(.5, .500001).path();
            var travel = tiny.arcPath().position(1).subtract(tiny.arcPath().position(0));
            t.assertTrue(travel.length() > 0 && travel.length() < 1e-4
                    && tiny.isVertical() == dir.getAxis().isVertical(), "tiny incline or lift " + dir);
            for (var point : tiny.allPoints())
                t.assertTrue(Math.abs(point.getB().length() - 1) < 1e-8
                        && point.getB().dot(travel) > .999 * travel.length(), "short slice faces forward " + dir);
        }
        t.succeed();
    }

    private static void assertJoin(GameTestHelper t, ChuteBlockEntity.BeltData before,
                                   ChuteBlockEntity.BeltData after, String label) {
        var end = before.allPoints().getLast();
        var start = after.allPoints().getFirst();
        t.assertTrue(before.arcPath().position(1).distanceToSqr(after.arcPath().position(0)) < 1e-12,
                label + " position " + end.getA() + " / " + start.getA());
        t.assertTrue(end.getB().distanceToSqr(start.getB()) < 1e-8,
                label + " tangent " + end.getB() + " / " + start.getB());
    }

    private static ChuteBlockEntity.BeltData reloadPath(ConveyorSupportBlockEntity stand, Direction dir) {
        // A fresh instance cannot reuse the old route's cached geometry.
        var copy = new ConveyorSupportBlockEntity(stand.getBlockPos(), stand.getBlockState());
        copy.setLevel(stand.getLevel());
        var registry = stand.getLevel().registryAccess();
        copy.loadWithComponents(stand.saveWithFullMetadata(registry), registry);
        return copy.pickupAccess(dir).data();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void independentMiningHardness(GameTestHelper t) {
        var world = t.getLevel();
        var at = t.absolutePos(new BlockPos(2, 2, 2));
        var player = lookDown(t, at);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        var support = BlockContent.CONVEYOR_SUPPORT_BLOCK.get().defaultBlockState();
        var splitter = BlockContent.SPLITTER.get().defaultBlockState();
        var chute = BlockContent.CHUTE_BLOCK.get().defaultBlockState();
        float baseBelt = BeltMining.speed(player, at);
        float baseSupport = support.getDestroyProgress(player, world, at);
        float baseSplitter = splitter.getDestroyProgress(player, world, at);
        float baseChute = chute.getDestroyProgress(player, world, at);
        t.assertTrue(Math.abs(60 * baseBelt - 1) < .0001 && baseBelt == baseSupport
                && Math.abs(90 * baseChute - 1) < .0001 && baseChute == baseSplitter,
                "default bare-hand times for belt, support, chutes and splitter");
        var settings = List.of(ConveyorConfig.CHUTE_HARDNESS, ConveyorConfig.BELT_HARDNESS,
                ConveyorConfig.SPLITTER_HARDNESS, ConveyorConfig.SUPPORT_HARDNESS);
        var saved = settings.stream().map(entry -> entry.get()).toList();
        try {
            ConveyorConfig.CHUTE_HARDNESS.set(6.0);
            ConveyorConfig.BELT_HARDNESS.set(0.5);
            ConveyorConfig.SPLITTER_HARDNESS.set(1.0);
            ConveyorConfig.SUPPORT_HARDNESS.set(8.0);
            int chutes = 0;
            for (var entry : BlockContent.BLOCKS.getEntries()) {
                var state = entry.get().defaultBlockState();
                if (state.getBlock() instanceof ChuteBlock) {
                    t.assertTrue(state.getDestroyProgress(player, world, at) == baseChute / 2, "chute " + entry.getId());
                    chutes++;
                }
            }
            t.assertTrue(chutes == 9 && BeltMining.speed(player, at) == baseBelt * 4
                    && support.getDestroyProgress(player, world, at) == baseSupport / 4
                    && splitter.getDestroyProgress(player, world, at) == baseSplitter * 3,
                    "independent server settings affect actual progress");
            ConveyorConfig.SUPPORT_HARDNESS.set(0.25);
            t.assertTrue(BeltMining.speed(player, at) == baseBelt * 4, "belt ignores support hardness");
        } finally {
            for (int i = 0; i < settings.size(); i++) settings.get(i).set(saved.get(i));
        }
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID, timeoutTicks = 120)
    public static void heldWorkIsServerTimed(GameTestHelper t) {
        var a = t.absolutePos(new BlockPos(2, 64, 6));
        var b = a.east(9);
        var source = BeltBuildTests.chute(t, a, EAST);
        BeltBuildTests.chute(t, b, WEST);
        join(t, a, EAST, b, List.of(), 1);
        var key = new BeltLink.Key(a, EAST);
        var at = a.east(4);
        var player = lookDown(t, at);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        int ticks = (int) Math.ceil(1 / BeltMining.speed(player, at));
        t.assertTrue(ticks == 60, "default hand break time is three seconds");
        for (int i = 0; i < 50; i++) t.assertFalse(BeltMining.hold(player, key, false), "one tick cannot be replayed");
        t.runAtTickTime(1, () -> {
            player.setXRot(-90);
            t.assertFalse(BeltMining.hold(player, key, false), "looking away cancels");
            player.setXRot(90);
        });
        for (int i = 0; i < ticks; i++) {
            final int elapsed = i + 1;
            t.runAtTickTime(i + 2, () -> {
                boolean done = BeltMining.hold(player, key, false);
                t.assertTrue(done == (elapsed == ticks), "server mining tick " + elapsed + "/" + ticks);
                if (done) {
                    t.assertTrue(source.link(EAST) == null && drops(t, at, ItemContent.BELT.get()) == 1,
                            "only one bare hand refund");
                    t.succeed();
                }
            });
        }
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void miningSpeedProtectionAndRace(GameTestHelper t) {
        var w = t.getLevel();
        var a = t.absolutePos(new BlockPos(1, 41, 4));
        var b = a.east(9);
        var chute = BeltBuildTests.chute(t, a, EAST);
        BeltBuildTests.chute(t, b, WEST);
        join(t, a, EAST, b, List.of(), 1);
        var key = new BeltLink.Key(a, EAST);
        var at = a.east(4);
        var player = lookDown(t, at);
        var rival = lookDown(t, at);
        float gold = BeltMining.speed(player, at);
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        float hand = BeltMining.speed(player, at);
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, 1));
        t.assertTrue(BeltMining.speed(player, at) > hand && gold > hand && hand > 0, "haste/pick/hand");
        player.removeAllEffects();
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, 60, 0));
        t.assertTrue(BeltMining.speed(player, at) < hand, "fatigue");
        player.removeAllEffects();
        var pick = new ItemStack(Items.IRON_PICKAXE);
        player.setItemInHand(InteractionHand.MAIN_HAND, pick);
        float plain = BeltMining.speed(player, at);
        pick.enchant(w.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.ENCHANTMENT)
                .getOrThrow(net.minecraft.world.item.enchantment.Enchantments.EFFICIENCY), 3);
        player.tick();
        player.setOnGround(true);
        t.assertTrue(BeltMining.speed(player, at) > plain, "efficiency");
        player.setPos(at.getCenter().add(0, 10, 0));
        t.assertFalse(BeltMining.hold(player, key, false), "range");
        player.setPos(at.getCenter().add(0, 1.5, 0));
        w.setBlockAndUpdate(at.above(), Blocks.STONE.defaultBlockState());
        t.assertFalse(BeltMining.hold(player, key, false), "obstacle");
        w.removeBlock(at.above(), false);
        Consumer<BlockEvent.BreakEvent> deny = event -> { if (event.getPos().equals(at)) event.setCanceled(true); };
        NeoForge.EVENT_BUS.addListener(deny);
        try { t.assertFalse(fastMine(player, key, false), "veto"); }
        finally { NeoForge.EVENT_BUS.unregister(deny); }
        chute.retainCargo(EAST, .5f, new ItemStack(Items.GOLD_INGOT, 85));
        t.assertTrue(fastMine(rival, key, false) && !fastMine(player, key, false)
                && drops(t, at, Items.GOLD_INGOT) == 85 && drops(t, at, ItemContent.BELT.get()) == 1, "no double refund");
        t.succeed();
    }
}
