package pureneko.conveyor_belt_plus;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.neoforge.fluids.FluidStack;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import pureneko.conveyor_belt_plus.blocks.ChuteBlock;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity;
import pureneko.conveyor_belt_plus.blocks.ChuteConfiguration;
import pureneko.conveyor_belt_plus.filter.FilterRule;
import pureneko.conveyor_belt_plus.registry.BlockContent;
import pureneko.conveyor_belt_plus.registry.ComponentContent;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;
import pureneko.conveyor_belt_plus.registry.ItemContent;
import pureneko.conveyor_belt_plus.util.ExtractionSide;
import pureneko.conveyor_belt_plus.util.RedstoneControl.Mode;

import java.util.List;
import java.util.Optional;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.WEST;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

@GameTestHolder(ConveyorBeltPlus.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ChuteCopierTests {
    private static ChuteBlockEntity place(GameTestHelper test, BlockPos pos, Block block, Direction face) {
        test.getLevel().setBlockAndUpdate(pos, block.defaultBlockState().setValue(ChuteBlock.FACING, face));
        return (ChuteBlockEntity) test.getLevel().getBlockEntity(pos);
    }

    private static void click(GameTestHelper test, Player player, ChuteBlockEntity chute, boolean shift) {
        player.setShiftKeyDown(shift);
        var pos = chute.getBlockPos();
        var hit = new BlockHitResult(pos.getCenter(), chute.getOwnFacing(), pos, false);
        var action = player.getMainHandItem().useOn(new UseOnContext(player, MAIN_HAND, hit));
        test.assertTrue(action.consumesAction(), "copier interaction handled on server");
    }

    private static void configure(ChuteBlockEntity source) {
        if (source.getKind().supports(false)) {
            var sword = new ItemStack(Items.IRON_SWORD);
            sword.setDamageValue(7);
            source.setRule(false, 0, FilterRule.item(sword, true));
            source.setRule(false, 2, FilterRule.tag("c:ingots/iron"));
            source.setWhitelistMode(false, true);
            source.setRedstoneMode(false, Mode.HIGH);
            source.setExtractionSides(false, ExtractionSide.RIGHT.bit() | ExtractionSide.BOTTOM.bit());
        }
        if (source.getKind().supports(true)) {
            source.setRule(true, 0, FilterRule.fluid(new FluidStack(Fluids.WATER, 1000)));
            source.setRule(true, 3, FilterRule.fluidTag("minecraft:lava"));
            source.setWhitelistMode(true, true);
            source.setRedstoneMode(true, Mode.LOW);
            source.setExtractionSides(true, ExtractionSide.LEFT.bit());
        }
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void recipeTransferAndAllChutes(GameTestHelper test) {
        var world = test.getLevel();
        var lookup = world.registryAccess();
        var type = ComponentContent.CHUTE_CONFIGURATION.get();
        var input = CraftingInput.of(2, 2, List.of(new ItemStack(Items.PAPER), ItemStack.EMPTY,
                new ItemStack(Items.REDSTONE), new ItemStack(Items.COPPER_INGOT)));
        var recipe = world.getRecipeManager().getRecipeFor(RecipeType.CRAFTING, input, world).orElseThrow();
        var tool = recipe.value().assemble(input, lookup);
        test.assertTrue(tool.is(ItemContent.CHUTE_COPIER.get()) && tool.getCount() == 1 && !tool.isDamageableItem(),
                "shapeless copper, redstone and paper yield one reusable copier");
        var blocks = List.of(BlockContent.CHUTE_BLOCK.get(), BlockContent.ADVANCED_CHUTE.get(), BlockContent.ULTIMATE_CHUTE.get(),
                BlockContent.FLUID_CHUTE.get(), BlockContent.ADVANCED_FLUID_CHUTE.get(), BlockContent.ULTIMATE_FLUID_CHUTE.get(),
                BlockContent.UNIVERSAL_CHUTE.get(), BlockContent.ADVANCED_UNIVERSAL_CHUTE.get(), BlockContent.ULTIMATE_UNIVERSAL_CHUTE.get());
        var start = test.absolutePos(new BlockPos(4, 2, 7));
        var end = start.east(4);
        var owner = test.makeMockPlayer(GameType.SURVIVAL);
        var other = test.makeMockPlayer(GameType.SURVIVAL);
        owner.setPos(start.getCenter().add(1, 0, 0));
        other.setPos(end.getCenter().add(-1, 0, 0));
        world.setBlockAndUpdate(start.south(3), Blocks.CHEST.defaultBlockState());
        var chest = (ChestBlockEntity) world.getBlockEntity(start.south(3));
        for (var from : blocks) {
            var source = place(test, start, from, EAST);
            configure(source);
            owner.setItemInHand(MAIN_HAND, tool);
            click(test, owner, source, true);
            var copy = tool.get(type);
            test.assertTrue(copy != null && copy.equals(ChuteConfiguration.copy(source, lookup)), "configuration stored on tool");
            owner.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
            chest.setItem(0, tool);
            var saved = chest.saveWithFullMetadata(lookup);
            chest.clearContent();
            chest.loadWithComponents(saved, lookup);
            tool = chest.removeItemNoUpdate(0);
            test.assertTrue(copy.equals(tool.get(type)), "tool retains data through chest NBT");
            var buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), lookup);
            try {
                ItemStack.STREAM_CODEC.encode(buffer, tool);
                test.assertTrue(copy.equals(ItemStack.STREAM_CODEC.decode(buffer).get(type)), "tool synced with item packet");
            } finally { buffer.release(); }
            other.setItemInHand(MAIN_HAND, tool);
            for (var to : blocks) {
                var target = place(test, end, to, WEST);
                target.setRule(false, 4, FilterRule.tag("minecraft:logs"));
                target.setRule(true, 4, FilterRule.fluidTag("minecraft:water"));
                var before = target.saveWithFullMetadata(lookup);
                click(test, other, target, false);
                test.assertTrue(target.getBlockState().is(to) && target.getOwnFacing() == WEST, "target tier and orientation unchanged");
                boolean compatible = false;
                for (boolean fluid : new boolean[]{false, true}) {
                    if (!target.getKind().supports(fluid)) continue;
                    if (!source.getKind().supports(fluid)) {
                        test.assertTrue(!target.getRule(fluid, 4).isEmpty() && !target.isWhitelistMode(fluid)
                                && target.getRedstoneMode(fluid) == Mode.ALWAYS, "unrelated target tab preserved");
                        continue;
                    }
                    compatible = true;
                    test.assertTrue(target.getExtractionSides(fluid) == source.getExtractionSides(fluid)
                            && target.getRedstoneMode(fluid) == source.getRedstoneMode(fluid)
                            && target.isWhitelistMode(fluid), "selected relative faces, redstone and whitelist copied");
                    for (int slot = 0; slot < target.getFilterSlotCount(fluid); slot++)
                        test.assertTrue(target.getRule(fluid, slot).sameRule(source.getRule(fluid, slot)),
                                "item components and fluid/tag positions copied");
                }
                if (!compatible) test.assertTrue(before.equals(target.saveWithFullMetadata(lookup)), "disjoint domains rejected atomically");
            }
            other.setItemInHand(MAIN_HAND, ItemStack.EMPTY);
        }
        other.setItemInHand(MAIN_HAND, tool);
        other.setShiftKeyDown(true);
        // Look along the empty north aisle, below the GameTest barrier ceiling.
        other.setXRot(0);
        other.setYRot(180);
        test.assertTrue(other.pick(other.blockInteractionRange(), 1, false).getType() == net.minecraft.world.phys.HitResult.Type.MISS,
                "air-use fixture must point away from the test structure");
        tool.use(world, other, MAIN_HAND);
        test.assertTrue(!tool.has(type) && tool.getCount() == 1, "shift-use in air clears only stored settings");
        test.succeed();
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void atomicCapacityAndRuntimeState(GameTestHelper test) {
        var world = test.getLevel();
        var lookup = world.registryAccess();
        var pos = test.absolutePos(new BlockPos(3, 2, 5));
        var source = place(test, pos.south(3), BlockContent.ULTIMATE_UNIVERSAL_CHUTE.get(), EAST);
        var target = place(test, pos, BlockContent.UNIVERSAL_CHUTE.get(), EAST);
        place(test, pos.east(8), BlockContent.UNIVERSAL_CHUTE.get(), WEST);
        test.assertTrue(target.connectOutgoing(EAST, pos.east(8), WEST, List.of(), 2), "target has active belt");
        var cargo = new ChuteBlockEntity.BeltItem(.5f, 32, new ItemStack(Items.IRON_SWORD, 37));
        target.pickupAccess(EAST).items().add(cargo);
        target.setRedstoneMode(false, Mode.PULSE);
        world.setBlockAndUpdate(pos.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
        var before = target.saveWithFullMetadata(lookup);
        test.assertTrue(before.getBoolean("redstonePulsePending"), "pending pulse at target");
        configure(source);
        for (int i = 0; i < 6; i++) {
            source.setRule(false, i, FilterRule.tag("c:item_" + i));
            source.setRule(true, i, FilterRule.fluidTag("c:fluid_" + i));
        }
        test.assertTrue(target.pasteConfiguration(ChuteConfiguration.copy(source, lookup)) == ChuteConfiguration.Result.TOO_MANY_ITEMS
                && before.equals(target.saveWithFullMetadata(lookup)), "six item rules into five slots reject both pages");
        source.setRule(false, 1, FilterRule.EMPTY);
        test.assertTrue(target.pasteConfiguration(ChuteConfiguration.copy(source, lookup)) == ChuteConfiguration.Result.TOO_MANY_FLUIDS
                && before.equals(target.saveWithFullMetadata(lookup)), "six fluid rules into five slots reject both pages");
        source.setRule(true, 5, FilterRule.EMPTY);
        var copy = ChuteConfiguration.copy(source, lookup);
        var corrupt = new ChuteConfiguration(copy.items(), Optional.of(new ChuteConfiguration.Page(true, 1, 0, List.of("bad"))));
        try {
            target.pasteConfiguration(corrupt);
            throw new AssertionError("malformed copy accepted");
        } catch (IllegalArgumentException expected) {
            test.assertTrue(before.equals(target.saveWithFullMetadata(lookup)), "invalid second tab leaves first tab untouched");
        }
        test.assertTrue(target.pasteConfiguration(copy) == ChuteConfiguration.Result.BOTH
                && target.getRule(false, 1).sameRule(source.getRule(false, 5)), "sparse rules fit smaller target without loss");
        var after = target.saveWithFullMetadata(lookup);
        test.assertTrue(after.getBoolean("redstonePulsePending") && after.getBoolean("redstonePowered")
                && target.getRedstoneMode() == Mode.HIGH && target.getTarget().equals(pos.east(8))
                && target.getBeltTier() == 2 && target.pickupAccess(EAST).items().getFirst() == cargo,
                "paste preserves pulse and belt cargo identity");
        var player = test.makeMockPlayer(GameType.SURVIVAL);
        player.setPos(pos.getCenter().add(16, 0, 0));
        player.setItemInHand(MAIN_HAND, new ItemStack(ItemContent.CHUTE_COPIER.get()));
        player.setShiftKeyDown(true);
        var hit = new BlockHitResult(pos.getCenter(), EAST, pos, false);
        player.getMainHandItem().useOn(new UseOnContext(player, MAIN_HAND, hit));
        test.assertFalse(player.getMainHandItem().has(ComponentContent.CHUTE_CONFIGURATION.get()), "out-of-reach copy denied");
        test.succeed();
    }
}
