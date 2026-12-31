package pureneko.conveyor_belt_plus.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.Direction;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity;
import pureneko.conveyor_belt_plus.blocks.ConveyorNodeUtil;
import pureneko.conveyor_belt_plus.blocks.ConveyorSupportBlockEntity;
import pureneko.conveyor_belt_plus.compat.rts.RtsClient;
import pureneko.conveyor_belt_plus.items.BeltItem;
import pureneko.conveyor_belt_plus.network.BeltTurn;
import pureneko.conveyor_belt_plus.registry.ComponentContent;
import pureneko.conveyor_belt_plus.util.BeltLayout;

/** The wheel follows the loose end of a draft, including a new upstream outlet. */
public final class BeltTurnInput {
    private BeltTurnInput() {}

    public static void scroll(InputEvent.MouseScrollingEvent event) {
        var mc = Minecraft.getInstance();
        if (mc.screen != null || mc.player == null || mc.player.isShiftKeyDown() || Screen.hasShiftDown()) return;
        if (turn(mc.player.getMainHandItem(), mc.hitResult instanceof BlockHitResult hit ? hit : null,
                mc.player.getDirection(), event.getScrollDeltaY(), false)) event.setCanceled(true);
    }

    public static void scrollRemote(ScreenEvent.MouseScrolled.Pre event) {
        if (Screen.hasShiftDown()) return;
        var view = RtsClient.view();
        if (view != null && turn(view.stack(), view.hit(), view.facing(), event.getScrollDeltaY(), true))
            event.setCanceled(true);
    }

    private static boolean turn(ItemStack stack, BlockHitResult hit, Direction look, double scroll, boolean remote) {
        var mc = Minecraft.getInstance();
        if (scroll == 0 || mc.player == null || mc.player.isSpectator() || !mc.player.getAbilities().mayBuild
                || !(stack.getItem() instanceof BeltItem)) return false;
        var start = stack.get(ComponentContent.BELT_START.get());
        var facing = stack.get(ComponentContent.BELT_DIR.get());
        var origin = stack.get(ComponentContent.BELT_ORIGIN.get());
        if (start == null || facing == null || facing.getAxis().isVertical()
                || origin != null && !origin.dimension().equals(mc.level.dimension())) return false;
        Direction base = stack.get(ComponentContent.BELT_APPROACH.get());
        boolean reverse = stack.getOrDefault(ComponentContent.BELT_REVERSE.get(), false);
        if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
            var node = ConveyorNodeUtil.at(mc.level, hit);
            if (node instanceof ConveyorSupportBlockEntity stand && stand.anchored()) return true;
            if (reverse && (node instanceof ChuteBlockEntity
                    || node == null && BeltLayout.isDevice(mc.level, hit.getBlockPos(), hit.getDirection()))) return true;
        }
        if (base == null) {
            var points = BeltItem.getStoredMidpoints(stack, mc.level);
            var previous = points.isEmpty() ? start : points.getLast().getA();
            base = facing.getOpposite();
            if (hit != null && hit.getType() == HitResult.Type.BLOCK) {
                var node = ConveyorNodeUtil.at(mc.level, hit);
                var clicked = hit.getBlockPos();
                var side = hit.getDirection();
                if (node instanceof ChuteBlockEntity chute) base = chute.getOwnFacing();
                else if (node instanceof ConveyorSupportBlockEntity)
                    base = BeltItem.supportInlet(previous, clicked, base);
                else if (node != null) base = side.getAxis().isHorizontal() ? side : look.getOpposite();
                else {
                    var end = clicked.relative(side);
                    base = BeltLayout.facing(mc.level, clicked, side, look, false, reverse);
                    if (BeltLayout.endpoint(mc.level, end, base, clicked) == BeltLayout.End.SUPPORT)
                        base = BeltLayout.direction(previous.getCenter().subtract(end.getCenter()), base);
                }
            }
        }
        if (base.getAxis().isVertical()) return false;
        var inlet = scroll > 0 ? base.getClockWise() : base.getCounterClockWise();
        // Predict immediately for rapid consecutive wheel events. The next inventory sync is authoritative.
        stack.set(ComponentContent.BELT_APPROACH.get(), inlet);
        if (remote) RtsClient.setDraft(stack);
        PacketDistributor.sendToServer(new BeltTurn(start, inlet, remote));
        return true;
    }
}
