package pureneko.conveyor_belt_plus.screen;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import pureneko.conveyor_belt_plus.blocks.ConveyorSplitterBlockEntity;
import pureneko.conveyor_belt_plus.blocks.SplitterValve;
import pureneko.conveyor_belt_plus.filter.FilterRule;
import pureneko.conveyor_belt_plus.registry.BlockContent;
import pureneko.conveyor_belt_plus.registry.ScreenContent;

/** Real player slots, virtual markers. The tracked block entity synchronizes edits to all viewers. */
public final class SplitterMenu extends AbstractContainerMenu {
    public static final int INVENTORY_X = 8, INVENTORY_Y = 150;
    public final ConveyorSplitterBlockEntity splitter;
    public final Direction initialFace;
    private final BlockPos pos;

    public SplitterMenu(int id, Inventory inventory, RegistryFriendlyByteBuf buf) {
        this(id, inventory, buf.readBlockPos(), buf.readEnum(Direction.class));
    }

    public SplitterMenu(int id, Inventory inventory, BlockPos pos, Direction face) {
        super(ScreenContent.SPLITTER.get(), id);
        this.pos = pos;
        this.splitter = inventory.player.level().getBlockEntity(pos) instanceof ConveyorSplitterBlockEntity found
                && found.getBlockState().is(BlockContent.SPLITTER.get()) ? found : null;
        this.initialFace = face.getAxis().isHorizontal() ? face : Direction.NORTH;
        for (int row = 0; row < 4; row++) {
            for (int col = 0; col < 9; col++) {
                int index = row == 3 ? col : 9 + row * 9 + col;
                addSlot(new Slot(inventory, index, INVENTORY_X + col * 18, INVENTORY_Y + row * 18 + (row == 3 ? 4 : 0)));
            }
        }
    }

    @Override public boolean stillValid(Player player) {
        return splitter != null && !splitter.isRemoved() && player.isAlive()
                && player.level() == splitter.getLevel() && player.level().hasChunkAt(pos)
                && player.level().getBlockEntity(pos) == splitter && player.distanceToSqr(pos.getCenter()) <= 64;
    }

    @Override public ItemStack quickMoveStack(Player player, int index) {
        if (index < 0 || index >= slots.size()) return ItemStack.EMPTY;
        var slot = slots.get(index);
        var stack = slot.getItem();
        var copy = stack.copy();
        if (stack.isEmpty() || !(index < 27 ? moveItemStackTo(stack, 27, 36, false)
                : moveItemStackTo(stack, 0, 27, false))) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.set(ItemStack.EMPTY);
        else slot.setChanged();
        return copy;
    }

    public enum Control { ENABLED, WHITELIST, INPUT, OUTPUT, ITEM, TAG, CLEAR }

    public boolean edit(Player player, Direction face, Control control, int slot, String value) {
        if (!stillValid(player) || player.containerMenu != this || player.isSpectator()
                || !player.getAbilities().mayBuild || !player.level().mayInteract(player, pos)
                || !face.getAxis().isHorizontal() || slot < 0 || slot >= SplitterValve.SLOTS) return false;
        if ((control == Control.ENABLED || control == Control.WHITELIST)
                && !"true".equals(value) && !"false".equals(value)) return false;
        var valve = splitter.valve(face);
        try {
            return switch (control) {
                case ENABLED -> splitter.configure(face, Boolean.parseBoolean(value),
                        valve.inputRate(), valve.outputRate(), valve.whitelist());
                case WHITELIST -> splitter.configure(face, valve.enabled(),
                        valve.inputRate(), valve.outputRate(), Boolean.parseBoolean(value));
                case INPUT -> splitter.configure(face, valve.enabled(),
                        Integer.parseInt(value), valve.outputRate(), valve.whitelist());
                case OUTPUT -> splitter.configure(face, valve.enabled(),
                        valve.inputRate(), Integer.parseInt(value), valve.whitelist());
                case CLEAR -> splitter.setRule(face, slot, FilterRule.EMPTY);
                case TAG -> splitter.setRule(face, slot, FilterRule.tag(value));
                case ITEM -> {
                    var id = ResourceLocation.tryParse(value);
                    if (id == null) yield false;
                    var item = BuiltInRegistries.ITEM.get(id);
                    yield item != Items.AIR && splitter.setRule(face, slot, FilterRule.item(new ItemStack(item), false));
                }
            };
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }
}
