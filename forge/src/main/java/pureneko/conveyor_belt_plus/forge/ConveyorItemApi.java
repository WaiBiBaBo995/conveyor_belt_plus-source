package pureneko.conveyor_belt_plus.forge;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import java.util.function.Predicate;
import org.jetbrains.annotations.Nullable;

/** The MinecraftForge inventory operations used by chute extraction and insertion. */
public final class ConveyorItemApi {
    private ConveyorItemApi() {}

    public static @Nullable InventoryStorage find(Level world, BlockPos pos, Direction direction) {
        if (!world.hasChunkAt(pos)) return null;
        var entity = world.getBlockEntity(pos);
        var handler = entity == null ? null : entity.getCapability(ForgeCapabilities.ITEM_HANDLER, direction).orElse(null);
        return handler == null ? null : new InventoryStorage(handler);
    }

    public static final class InventoryStorage {
        private final IItemHandler container;

        private InventoryStorage(IItemHandler container) {
            this.container = container;
        }

        /** Offer legal stacks to each slot and count only committed units. Never give a handler the belt's stack. */
        public int insertBatch(ItemStack batch) {
            int remaining = batch.getCount();
            for (int slot = 0; slot < container.getSlots() && remaining > 0; slot++) {
                while (remaining > 0) {
                    int amount = Math.min(remaining, batch.getMaxStackSize());
                    int leftover = container.insertItem(slot, batch.copyWithCount(amount), false).getCount();
                    if (leftover >= amount) break;
                    remaining -= amount - leftover;
                    if (leftover > 0 || container.getSlotLimit(slot) <= amount) break;
                }
            }
            return batch.getCount() - remaining;
        }

        /** Choose the first accessible, allowed item and combine only exact matches, in one pass. */
        public ItemStack extractBatch(int limit, Predicate<ItemStack> allowed) {
            ItemStack batch = ItemStack.EMPTY;
            for (int slot = 0; slot < container.getSlots() && batch.getCount() < limit; slot++) {
                int remaining = limit - batch.getCount();
                var offer = container.extractItem(slot, remaining, true);
                if (offer.isEmpty() || (batch.isEmpty() ? !allowed.test(offer)
                        : !ItemStack.isSameItemSameTags(batch, offer))) continue;
                var taken = container.extractItem(slot, Math.min(remaining, offer.getCount()), false);
                if (taken.isEmpty()) continue;
                if (batch.isEmpty()) batch = taken.copy();
                else batch.grow(taken.getCount());
            }
            return batch;
        }
    }
}
