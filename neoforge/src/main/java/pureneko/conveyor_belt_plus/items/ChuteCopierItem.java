package pureneko.conveyor_belt_plus.items;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity;
import pureneko.conveyor_belt_plus.blocks.ChuteConfiguration;
import pureneko.conveyor_belt_plus.blocks.SharedSupport;
import pureneko.conveyor_belt_plus.registry.ComponentContent;

import java.util.List;
import java.util.Locale;

/** All writes use the held server stack. No client-supplied block entity snapshots are accepted. */
public final class ChuteCopierItem extends Item {
    private static final String KEY = "message.conveyor_belt_plus.copier.";
    public ChuteCopierItem(Properties properties) { super(properties); }

    @Override public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var tool = context.getItemInHand();
        if (player == null || !level.hasChunkAt(pos) || !(level.getBlockEntity(pos) instanceof ChuteBlockEntity chute)
                || SharedSupport.hitSupport(context)) return InteractionResult.PASS;
        if (player.isSpectator() || !player.mayBuild() || !level.mayInteract(player, pos)
                || !player.canInteractWithBlock(pos, 0) || player.getItemInHand(context.getHand()) != tool)
            return InteractionResult.FAIL;
        if (!level.isClientSide) {
            var type = ComponentContent.CHUTE_CONFIGURATION.get();
            String action;
            try {
                if (player.isShiftKeyDown()) {
                    tool.set(type, ChuteConfiguration.copy(chute, level.registryAccess()));
                    action = "copied";
                } else {
                    var copy = tool.get(type);
                    action = copy == null ? "empty" : chute.pasteConfiguration(copy).name().toLowerCase(Locale.ROOT);
                }
            } catch (IllegalArgumentException ex) {
                action = "invalid";
            }
            player.displayClientMessage(Component.translatable(KEY + action), true);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        var tool = player.getItemInHand(hand);
        // Idle blocks can fall through to Item.use, so check that the player is actually aiming at air.
        if (!player.isShiftKeyDown() || player.isSpectator()
                || getPlayerPOVHitResult(level, player, ClipContext.Fluid.NONE).getType() != HitResult.Type.MISS)
            return InteractionResultHolder.pass(tool);
        if (!level.isClientSide) {
            tool.remove(ComponentContent.CHUTE_CONFIGURATION.get());
            player.displayClientMessage(Component.translatable(KEY + "cleared"), true);
        }
        return InteractionResultHolder.sidedSuccess(tool, level.isClientSide);
    }

    @Override public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        var copy = stack.get(ComponentContent.CHUTE_CONFIGURATION.get());
        if (copy != null) {
            String kind = copy.items().isEmpty() ? "fluid_chute" : copy.fluids().isEmpty() ? "item_chute" : "universal_chute";
            tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.copier.saved",
                    Component.translatable("block.conveyor_belt_plus." + kind)).withStyle(ChatFormatting.AQUA));
        }
        tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.copier.use").withStyle(ChatFormatting.GRAY));
        tooltip.add(Component.translatable("tooltip.conveyor_belt_plus.copier.clear").withStyle(ChatFormatting.GRAY));
    }
}
