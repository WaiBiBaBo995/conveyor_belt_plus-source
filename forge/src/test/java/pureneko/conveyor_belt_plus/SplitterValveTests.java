package pureneko.conveyor_belt_plus;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import pureneko.conveyor_belt_plus.blocks.ConveyorSplitterBlockEntity;
import pureneko.conveyor_belt_plus.filter.FilterRule;
import pureneko.conveyor_belt_plus.registry.BlockContent;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;
import pureneko.conveyor_belt_plus.screen.SplitterMenu;
import pureneko.conveyor_belt_plus.screen.SplitterMenu.Control;
import pureneko.conveyor_belt_plus.util.FluidPackets;
import static net.minecraft.core.Direction.*;

@GameTestHolder(ConveyorBeltPlus.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SplitterValveTests {
    static ConveyorSplitterBlockEntity splitter(GameTestHelper t, BlockPos pos) {
        t.getLevel().setBlockAndUpdate(pos, BlockContent.SPLITTER.get().defaultBlockState());
        return (ConveyorSplitterBlockEntity) t.getLevel().getBlockEntity(pos);
    }

    private static ConveyorSplitterBlockEntity setup(GameTestHelper t) {
        var pos = t.absolutePos(new BlockPos(5, 5, 5));
        var splitter = splitter(t, pos);
        var source = BeltBuildTests.chute(t, pos.west(4), EAST);
        t.assertTrue(source.connectOutgoing(EAST, pos, WEST, List.of(), 1), "inbound test belt");
        splitter.connectIncoming(WEST, source.getBlockPos());
        for (var dir : List.of(EAST, NORTH)) {
            var chute = BeltBuildTests.chute(t, pos.relative(dir, 4), dir.getOpposite());
            t.assertTrue(splitter.connectOutgoing(dir, chute.getBlockPos(), dir.getOpposite(), List.of(), 1), "outbound test belt");
            chute.connectIncoming(dir.getOpposite(), pos);
        }
        return splitter;
    }

    private static void dispatch(ConveyorSplitterBlockEntity s) {
        s.tick(s.getLevel(), s.getBlockPos(), s.getBlockState(), s);
    }

    /** Forge 3.8 stored one item prototype plus an integer count, with no valves or build receipts. */
    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void legacyForgeSplitter(GameTestHelper t) {
        var pos = t.absolutePos(new BlockPos(5, 5, 5));
        var splitter = splitter(t, pos);
        var source = BeltBuildTests.chute(t, pos.west(4), EAST);
        var target = BeltBuildTests.chute(t, pos.east(4), WEST);
        t.assertTrue(source.connectOutgoing(EAST, pos, WEST, List.of(), 1), "old source");
        target.connectIncoming(WEST, pos);
        var old = new CompoundTag();
        old.put("cache", new ItemStack(Items.IRON_INGOT).save(new CompoundTag()));
        old.putInt("cacheCount", 19);
        old.putIntArray("cacheBatches", new int[]{12, 7});
        var inputs = new ListTag();
        var in = new CompoundTag();
        in.putLong("source", source.getBlockPos().asLong());
        in.putByte("port", (byte) WEST.get3DDataValue());
        inputs.add(in);
        old.put("incoming", inputs);
        var route = new CompoundTag();
        route.putByte("port", (byte) EAST.get3DDataValue());
        route.putLong("target", target.getBlockPos().asLong());
        route.putByte("targetPort", (byte) WEST.get3DDataValue());
        route.putInt("beltTier", 2);
        route.put("supports", new ListTag());
        var packet = new CompoundTag();
        packet.put("stack", new ItemStack(Items.COPPER_INGOT).save(new CompoundTag()));
        packet.putInt("stackCount", 128);
        packet.putFloat("progress", .375f);
        packet.putLong("id", 42);
        var moving = new ListTag();
        moving.add(packet);
        route.put("moving", moving);
        var routes = new ListTag();
        routes.add(route);
        old.put("outgoing", routes);
        splitter.configure(EAST, false, 0, 0, true);
        splitter.load(old);
        t.assertTrue(splitter.valve(EAST).isDefault() && splitter.inputs().get(WEST).equals(source.getBlockPos())
                && splitter.link(EAST).mounts().units() == 1 && splitter.outgoingBeltTier(EAST) == 2,
                "legacy routes default to one belt and unrestricted valves");
        var saved = splitter.saveWithFullMetadata();
        t.assertTrue(java.util.Arrays.equals(saved.getIntArray("cacheBatches"), new int[]{12, 7}), "preserved batch boundaries");
        splitter.load(saved);
        var cargo = splitter.pickupAccess(EAST).items();
        t.assertTrue(splitter.getCachedItemCount() == 19 && splitter.getCachedItemSnapshot().is(Items.IRON_INGOT)
                && cargo.size() == 1 && cargo.getFirst().id == 42 && cargo.getFirst().progress == .375f
                && cargo.getFirst().stack.is(Items.COPPER_INGOT) && cargo.getFirst().stack.getCount() == 128,
                "Forge legacy cache and oversized packet survive a second save");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void splitTwentyAndSave(GameTestHelper t) {
        var s = setup(t);
        s.configure(EAST, true, 7, 2, true);
        s.setRule(EAST, 0, FilterRule.item(new ItemStack(Items.IRON_INGOT), false));
        s.configure(SOUTH, false, 0, 4, false);
        s.setRule(WEST, 2, FilterRule.tag("minecraft:logs"));
        var tag = s.saveWithFullMetadata();
        s.load(tag);
        t.assertTrue(!s.valve(SOUTH).enabled() && s.valve(SOUTH).inputRate() == 0 && s.valve(EAST).inputRate() == 7
                && s.valve(EAST).outputRate() == 2 && s.valve(EAST).whitelist() && s.valve(NORTH).outputRate() == -1,
                "independent face configuration survives save and load");
        var log = new ItemStack(Items.OAK_LOG, 6);
        t.assertFalse(s.acceptPartialFromBelt(log, WEST), "tag blacklist refuses logs");
        t.assertTrue(log.getCount() == 6 && s.getCachedItemCount() == 0, "refusal keeps stack");
        t.assertTrue(s.acceptPartialFromBelt(new ItemStack(Items.IRON_INGOT, 20), WEST), "unrestricted input");
        dispatch(s);
        t.assertTrue(s.pickupAccess(EAST).items().getFirst().stack.getCount() == 2
                && s.pickupAccess(NORTH).items().getFirst().stack.getCount() == 18
                && s.getCachedItemCount() == 0, "two to constrained port, eighteen to unrestricted port");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void noMarkersPassInBothModes(GameTestHelper t) {
        var s = setup(t);
        s.configure(WEST, true, -1, -1, true);
        s.configure(NORTH, true, -1, -1, true);
        s.configure(EAST, true, -1, -1, false);
        var iron = new ItemStack(Items.IRON_INGOT, 4);
        s.setRule(WEST, 4, FilterRule.tag("minecraft:logs"));
        t.assertFalse(s.acceptPartialFromBelt(iron, WEST), "configured whitelist still rejects other items");
        s.setRule(WEST, 4, FilterRule.EMPTY);
        t.assertTrue(s.acceptPartialFromBelt(iron, WEST) && iron.isEmpty(), "clearing the last rule opens an input");
        dispatch(s);
        t.assertTrue(s.pickupAccess(NORTH).items().getFirst().stack.getCount() == 2
                && s.pickupAccess(EAST).items().getFirst().stack.getCount() == 2
                && s.getCachedItemCount() == 0, "blank white and black list outputs share equally");
        s.configure(WEST, false, -1, -1, true);
        t.assertFalse(s.acceptFromBelt(new ItemStack(Items.IRON_INGOT), WEST), "valve switch takes precedence");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void valvesBlockOnlyItems(GameTestHelper t) {
        var s = setup(t);
        for (var dir : List.of(EAST, NORTH, WEST)) s.configure(dir, false, 0, 0, true);
        t.assertFalse(s.acceptFromBelt(new ItemStack(Items.GOLD_INGOT), WEST), "off means no items");
        var fluid = FluidPackets.create(new FluidStack(Fluids.WATER, 2000));
        t.assertTrue(s.acceptPartialFromBelt(fluid, WEST), "closed item valve bypassed by fluid");
        dispatch(s);
        for (var dir : List.of(EAST, NORTH))
            t.assertTrue(FluidPackets.amount(s.pickupAccess(dir).items().getFirst().stack) == 1000, "fluid remains equally divided");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void filterAndBackpressure(GameTestHelper t) {
        var s = setup(t);
        s.configure(EAST, true, -1, -1, true);
        s.setRule(EAST, 0, FilterRule.item(new ItemStack(Items.IRON_INGOT), false));
        s.configure(NORTH, true, -1, 0, false);
        t.assertTrue(s.acceptFromBelt(new ItemStack(Items.GOLD_INGOT, 11), WEST), "receive gold");
        dispatch(s);
        t.assertTrue(s.getCachedItemCount() == 11 && s.pickupAccess(EAST).items().isEmpty()
                && s.pickupAccess(NORTH).items().isEmpty(), "closed ports hold the buffer");
        var iron = new ItemStack(Items.IRON_INGOT, 20);
        t.assertFalse(s.acceptPartialFromBelt(iron, WEST), "single-type buffer blocks second type");
        t.assertTrue(iron.getCount() == 20, "waiting input stays on belt");
        s.configure(NORTH, true, -1, -1, false);
        dispatch(s);
        t.assertTrue(s.pickupAccess(NORTH).items().getFirst().stack.getCount() == 11 && s.getCachedItemCount() == 0, "resume");
        t.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void pacedPartialInput(GameTestHelper t) {
        var s = setup(t);
        s.configure(WEST, true, 5, -1, false);
        s.configure(EAST, false, -1, -1, false);
        s.configure(NORTH, true, -1, 0, false);
        var stack = new ItemStack(Items.COPPER_INGOT, 64);
        for (int i = 1; i <= 20; i++) {
            int elapsed = i;
            t.runAtTickTime(i, () -> {
                t.assertFalse(s.acceptPartialFromBelt(stack, WEST), "partial input retains its packet");
                t.assertTrue(s.getCachedItemCount() == elapsed / 4 && stack.getCount() == 64 - elapsed / 4,
                        "five items per second paced and conserved at tick " + elapsed);
                if (elapsed == 20) t.succeed();
            });
        }
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void loneEligibleOutputStaysPaced(GameTestHelper t) {
        var s = setup(t);
        s.configure(EAST, true, -1, 5, false);
        s.configure(NORTH, true, -1, -1, true);
        s.setRule(NORTH, 0, FilterRule.item(new ItemStack(Items.IRON_INGOT), false));
        for (int i = 1; i <= 40; i++) {
            int elapsed = i;
            t.runAtTickTime(i, () -> {
                if (elapsed == 1)
                    t.assertTrue(s.acceptFromBelt(new ItemStack(Items.COPPER_INGOT, 64), WEST), "load for paced output");
                dispatch(s);
                t.assertTrue(s.pickupAccess(NORTH).items().isEmpty()
                                && s.getCachedItemCount() == 64 - elapsed / 4,
                        "a filtered second exit must not accelerate dispatch at tick " + elapsed);
                // Simulate a fast downstream consumer, isolating the valve from physical spacing.
                s.pickupAccess(EAST).items().clear();
                if (elapsed == 40) t.succeed();
            });
        }
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void menuScope(GameTestHelper t) {
        var s = setup(t);
        var player = t.makeMockSurvivalPlayer();
        player.setPos(s.getBlockPos().getCenter().add(2, 0, 0));
        var menu = new SplitterMenu(2, player.getInventory(), s.getBlockPos(), NORTH);
        t.assertFalse(menu.edit(player, NORTH, Control.INPUT, 0, "50"), "not the active menu");
        player.containerMenu = menu;
        t.assertTrue(menu.edit(player, NORTH, Control.OUTPUT, 0, "16")
                && menu.edit(player, NORTH, Control.ITEM, 4, "minecraft:diamond"), "active menu may edit this block");
        t.assertTrue(s.valve(NORTH).outputRate() == 16 && s.valve(NORTH).rule(4).matches(new ItemStack(Items.DIAMOND))
                && player.getInventory().isEmpty(), "non-consuming marker");
        t.assertFalse(menu.edit(player, UP, Control.ENABLED, 0, "false"), "vertical faces rejected");
        t.assertFalse(menu.edit(player, WEST, Control.ITEM, 5, "minecraft:iron_ingot"), "invalid slot");
        t.assertFalse(menu.edit(player, WEST, Control.ENABLED, 0, "X"), "malformed switches rejected");
        t.assertFalse(menu.edit(player, WEST, Control.INPUT, 0, "99999999"), "overflow");
        t.assertFalse(menu.edit(player, WEST, Control.TAG, 0, "!"), "invalid tag");
        player.setPos(s.getBlockPos().getCenter().add(16, 0, 0));
        t.assertFalse(menu.edit(player, NORTH, Control.OUTPUT, 0, "10"), "out of range");
        t.succeed();
    }
}
