package pureneko.conveyor_belt_plus.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.resources.model.ModelBakery;
import net.minecraft.core.BlockPos;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import pureneko.conveyor_belt_plus.util.BeltQuad;
import pureneko.conveyor_belt_plus.util.BeltVertex;
import net.minecraftforge.client.event.InputEvent;
import pureneko.conveyor_belt_plus.network.NetworkChannel;
import pureneko.conveyor_belt_plus.blocks.BeltLink;
import pureneko.conveyor_belt_plus.blocks.BeltMining;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity.BeltData;
import pureneko.conveyor_belt_plus.blocks.ConveyorNodeUtil;
import pureneko.conveyor_belt_plus.client.renderers.ChuteBeltRenderer;
import pureneko.conveyor_belt_plus.network.MiningNetworking.Hold;

public final class BeltMiningClient {
    private BeltMiningClient() {}
    private static BeltLink.Key active;
    private static BlockPos cell;
    private static boolean whole, captured;
    private static float progress;
    private static ItemStack tool = ItemStack.EMPTY;
    private static BeltData curve;
    private static BeltQuad[] mesh;
    private static Vec3 focus;
    private static int stage = -1;
    public static int renderedStage() { return stage; }

    public static void attack(InputEvent.InteractionKeyMappingTriggered event) {
        if (!event.isAttack() || !captured && BeltPickupTarget.surface() == null) return;
        event.setSwingHand(false);
        event.setCanceled(true);
        // Keep the block behind a freshly removed belt safe until mouse-up.
        if (!captured) {
            captured = true;
            if (Minecraft.getInstance().player.isCreative()) update();
        }
    }

    public static void tick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        var mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !mc.options.keyAttack.isDown()) {
            captured = false;
            clear();
        } else if (captured && !mc.player.isCreative()) update();
    }

    private static void clear() {
        if (active != null && Minecraft.getInstance().getConnection() != null)
            NetworkChannel.sendToServer(new Hold(null, false));
        active = null;
        mesh = null;
        curve = null;
        progress = 0;
        stage = -1;
    }

    private static void update() {
        var mc = Minecraft.getInstance();
        var key = BeltPickupTarget.surface();
        if (key == null || mc.player == null || mc.level == null) { clear(); return; }
        var owner = ConveyorNodeUtil.route(mc.level, key.owner(), key.port());
        var access = owner == null ? null : owner.pickupAccess(key.port());
        var ray = access == null ? null : BeltMining.trace(mc.player, access.data());
        if (ray == null) { clear(); return; }
        var at = BlockPos.containing(ray.point());
        var held = mc.player.getMainHandItem();
        boolean ctrl = Screen.hasControlDown();
        if (!key.equals(active) || !at.equals(cell) || whole != ctrl || access.data() != curve
                || !ItemStack.isSameItemSameTags(held, tool)) {
            clear();
            active = key;
            cell = at;
            whole = ctrl;
            curve = access.data();
            tool = held.copy();
            mesh = ChuteBeltRenderer.createSplineModel(curve, key.owner());
            mc.gameMode.stopDestroyBlock();
        }
        focus = curve.arcPath().position(ray.progress()).subtract(Vec3.atLowerCornerOf(key.owner()));
        progress = Math.min(1, progress + BeltMining.speed(mc.player, cell));
        NetworkChannel.sendToServer(new Hold(key, ctrl));
        mc.player.swing(InteractionHand.MAIN_HAND);
    }

    /** Draw vanilla destroy stages on the same quads, including the two skirts and underside. */
    public static void cracks(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || mesh == null || active == null
                || progress <= 0 || !active.equals(BeltPickupTarget.surface())) return;
        var buffers = Minecraft.getInstance().renderBuffers().crumblingBufferSource();
        var pose = event.getPoseStack();
        int index = Math.min(9, (int) (progress * 10));
        var type = ModelBakery.DESTROY_TYPES.get(index);
        var vertices = buffers.getBuffer(type);
        var origin = active.owner();
        var camera = event.getCamera().getPosition();
        pose.pushPose();
        pose.translate(origin.getX() - camera.x, origin.getY() - camera.y, origin.getZ() - camera.z);
        if (!curve.isVertical()) pose.translate(0, -.045, 0);
        var entry = pose.last();
        for (var quad : mesh) {
            double x = (quad.a().x() + quad.c().x()) * .5;
            double y = (quad.a().y() + quad.c().y()) * .5;
            double z = (quad.a().z() + quad.c().z()) * .5;
            if (focus.distanceToSqr(x, y, z) > .75) continue;
            stage = index;
            for (var v : new BeltVertex[]{quad.a(), quad.b(), quad.c(), quad.d()}) {
                vertices.vertex(entry.pose(), v.x(), v.y(), v.z()).color(255, 255, 255, 255)
                        .uv(v.u(), v.v()).uv2(LightTexture.FULL_BRIGHT).normal(entry.normal(), 0, 1, 0).endVertex();
            }
        }
        pose.popPose();
        buffers.endBatch(type);
    }
}
