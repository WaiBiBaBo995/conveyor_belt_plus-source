package pureneko.conveyor_belt_plus;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.neoforged.neoforge.items.ItemStackHandler;
import pureneko.conveyor_belt_plus.blocks.ChuteBlock;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity;
import pureneko.conveyor_belt_plus.config.ConveyorConfig;
import pureneko.conveyor_belt_plus.registry.BlockContent;
import pureneko.conveyor_belt_plus.registry.ConveyorBeltPlus;
import pureneko.conveyor_belt_plus.util.RedstoneControl.Mode;

import java.util.List;
import java.util.HashMap;
import java.util.Map;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.WEST;

@GameTestHolder(ConveyorBeltPlus.MOD_ID)
@PrefixGameTestTemplate(false)
@EventBusSubscriber(modid = ConveyorBeltPlus.MOD_ID, bus = EventBusSubscriber.Bus.MOD)
public final class ChuteBatchTests {
    private static final Map<BlockPos, ItemStackHandler> STORAGE = new HashMap<>();

    @SubscribeEvent public static void capabilities(RegisterCapabilitiesEvent event) {
        event.registerBlock(Capabilities.ItemHandler.BLOCK, (world, pos, state, be, side) -> STORAGE.get(pos), Blocks.EMERALD_BLOCK);
    }

    @GameTest(template = "empty", templateNamespace = ConveyorBeltPlus.MOD_ID)
    public static void individualItemsAndPartialPulse(GameTestHelper test) {
        var world = test.getLevel();
        var pos = test.absolutePos(new BlockPos(3, 2, 6));
        var end = pos.east(9);
        var stock = new ItemStackHandler(66);
        STORAGE.put(pos.west(), stock);
        double oldSpeed = ConveyorConfig.SPEEDS[0].get();
        try {
            ConveyorConfig.SPEEDS[0].set(64.0);
            world.setBlockAndUpdate(pos.west(), Blocks.EMERALD_BLOCK.defaultBlockState());
            world.setBlockAndUpdate(pos, BlockContent.ULTIMATE_UNIVERSAL_CHUTE.get().defaultBlockState().setValue(ChuteBlock.FACING, EAST));
            world.setBlockAndUpdate(end, BlockContent.CHUTE_BLOCK.get().defaultBlockState().setValue(ChuteBlock.FACING, WEST));
            world.setBlockAndUpdate(end.east(), Blocks.CHEST.defaultBlockState());
            var source = (ChuteBlockEntity) world.getBlockEntity(pos);
            var target = (ChuteBlockEntity) world.getBlockEntity(end);
            var chest = (ChestBlockEntity) world.getBlockEntity(end.east());
            test.assertTrue(source.connectOutgoing(EAST, end, WEST, List.of(), 1), "batch route established");
            target.connectIncoming(WEST, pos);
            var queue = source.pickupAccess(EAST).items();
            for (var item : List.of(Items.IRON_INGOT, Items.SNOWBALL, Items.ENDER_PEARL, Items.IRON_SWORD)) {
                queue.clear();
                for (int i = 0; i < stock.getSlots(); i++) stock.setStackInSlot(i, ItemStack.EMPTY);
                int perSlot = Math.min(32, item.getDefaultInstance().getMaxStackSize());
                for (int i = 0; i < 64 / perSlot + 1; i++) stock.setStackInSlot(i, new ItemStack(item, perSlot));
                var different = new ItemStack(item);
                different.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME, net.minecraft.network.chat.Component.literal("keep separate"));
                stock.setStackInSlot(1, different);
                stock.setStackInSlot(65, new ItemStack(item));
                source.tick(world, pos, source.getBlockState(), source);
                test.assertTrue(queue.size() == 1 && queue.getFirst().stack.getCount() == 64
                        && ItemStack.isSameItemSameComponents(queue.getFirst().stack, item.getDefaultInstance()),
                        "64 individual, component-identical items in one batch: " + item);
                int remainder = 0;
                for (int i = 0; i < stock.getSlots(); i++) remainder += stock.getStackInSlot(i).getCount();
                test.assertTrue(remainder == 2 && ItemStack.matches(stock.getStackInSlot(1), different)
                        && stock.getStackInSlot(65).getCount() == 1, "different component and excess remain in source");
            }
            source.setRedstoneMode(Mode.NEVER);
            target.setRedstoneMode(Mode.PULSE);
            queue.getFirst().progress(1);
            pulse(test, end);
            source.tick(world, pos, source.getBlockState(), source);
            test.assertTrue(chest.countItem(Items.IRON_SWORD) == 27 && queue.getFirst().stack.getCount() == 37,
                    "ordinary chest accepts 27 swords and leaves 37 in transit");
            for (int slot = 0; slot < 27; slot++) test.assertTrue(chest.getItem(slot).getCount() == 1, "valid sword stack");
            var saved = source.saveWithFullMetadata(world.registryAccess());
            source.loadWithComponents(saved, world.registryAccess());
            queue = source.pickupAccess(EAST).items();
            test.assertTrue(queue.getFirst().stack.getCount() == 37 && queue.getFirst().progress == 1,
                    "oversized sword packet survives reload at belt end");
            var first = chest.removeItemNoUpdate(0);
            source.tick(world, pos, source.getBlockState(), source);
            test.assertTrue(chest.getItem(0).isEmpty() && queue.getFirst().stack.getCount() == 37, "partial fill consumed pulse");
            chest.setItem(0, first);
            pulse(test, end);
            source.tick(world, pos, source.getBlockState(), source);
            var blocked = target.saveWithFullMetadata(world.registryAccess());
            test.assertTrue(blocked.getBoolean("redstonePulsePending"), "blocked chest retains pending pulse");
            target.loadWithComponents(blocked, world.registryAccess());
            chest.clearContent();
            source.tick(world, pos, source.getBlockState(), source);
            test.assertTrue(chest.countItem(Items.IRON_SWORD) == 27 && queue.getFirst().stack.getCount() == 10,
                    "saved pulse fills another 27 slots once");
            chest.clearContent();
            pulse(test, end);
            source.tick(world, pos, source.getBlockState(), source);
            test.assertTrue(queue.isEmpty() && chest.countItem(Items.IRON_SWORD) == 10, "27 + 27 + 10, no lost or duplicated swords");
        } finally {
            ConveyorConfig.SPEEDS[0].set(oldSpeed);
            STORAGE.remove(pos.west());
        }
        test.succeed();
    }

    private static void pulse(GameTestHelper test, BlockPos pos) {
        test.getLevel().setBlockAndUpdate(pos.above(), Blocks.AIR.defaultBlockState());
        test.getLevel().setBlockAndUpdate(pos.above(), Blocks.REDSTONE_BLOCK.defaultBlockState());
    }
}
