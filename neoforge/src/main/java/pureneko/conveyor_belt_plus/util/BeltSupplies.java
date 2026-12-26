package pureneko.conveyor_belt_plus.util;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import pureneko.conveyor_belt_plus.compat.rts.RtsActions;
import pureneko.conveyor_belt_plus.compat.rts.RtsCompat;
import pureneko.conveyor_belt_plus.registry.ComponentContent;
import pureneko.conveyor_belt_plus.registry.ItemContent;

/** Reserve additional units across stacks. The final held unit still owns the draft. */
public final class BeltSupplies implements AutoCloseable {
    private final Player player;
    private final List<Runnable> undo = new ArrayList<>();

    public BeltSupplies(Player player) { this.player = player; }

    public boolean reserveBelts(ItemStack held, int units) {
        if (player.isCreative() || units == 1) return true;
        int needed = units - 1;
        int fromHand = Math.min(held.getCount() - 1, needed);
        debit(held, fromHand);
        return collect(held.getItem(), needed - fromHand, held);
    }

    public boolean reserveSupports(int count) {
        return player.isCreative() || collect(ItemContent.CONVEYOR_SUPPORT.get(), count, ItemStack.EMPTY);
    }

    public static int available(Player player, ItemStack held, Item item) {
        if (player.isCreative()) return Integer.MAX_VALUE;
        int count = 0;
        for (var stack : ChutePlacementPlan.orderedInventory(player)) {
            if (stack.is(item) && (stack == held || !stack.has(ComponentContent.BELT_START.get())))
                count += stack.getCount();
        }
        return count;
    }

    private boolean collect(Item item, int needed, ItemStack skip) {
        if (needed <= 0) return true;
        for (var stack : ChutePlacementPlan.orderedInventory(player)) {
            if (stack == skip || !stack.is(item) || stack.has(ComponentContent.BELT_START.get())) continue;
            int count = Math.min(needed, stack.getCount());
            debit(stack, count);
            needed -= count;
            if (needed == 0) return true;
        }
        return player instanceof ServerPlayer server && RtsCompat.active(server)
                && RtsActions.reserveLinked(server, item, needed, undo);
    }

    private void debit(ItemStack stack, int count) {
        if (count <= 0) return;
        undo.add(() -> stack.grow(count));
        stack.shrink(count);
    }

    public void commit() { undo.clear(); player.getInventory().setChanged(); }

    @Override public void close() {
        for (var refund : undo.reversed()) refund.run();
        if (!undo.isEmpty()) player.getInventory().setChanged();
        undo.clear();
    }
}
