package pureneko.conveyor_belt_plus.client.renderers;

import pureneko.conveyor_belt_plus.registry.ComponentContent;
import pureneko.conveyor_belt_plus.util.ChutePlacementPlan;
import pureneko.conveyor_belt_plus.util.BeltLayout;
import pureneko.conveyor_belt_plus.util.BeltConnection;
import pureneko.conveyor_belt_plus.util.BeltSupplies;
import pureneko.conveyor_belt_plus.registry.ItemContent;
import pureneko.conveyor_belt_plus.blocks.ConveyorSupportBlockEntity;
import pureneko.conveyor_belt_plus.items.BeltItem;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity.BeltData;
import pureneko.conveyor_belt_plus.blocks.ConveyorNodeUtil;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Tuple;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/** A translucent projection of the very same mesh used by a constructed belt. */
public class BeltOutlineRenderer {
    private record PreviewKey(ClientLevel world, long tick, BlockPos clicked, Direction face, Direction look,
                              BlockPos start, Direction startFacing, Direction approach, Object item, Object midpoints,
                              int chutes, boolean sneak, boolean miss, boolean supportStart, boolean supportEnd, boolean reverse) {}
    private static long previewFrames;
    public static long previewFrames() { return previewFrames; }
    public static boolean previewValid() { return plannedValid; }
    private static long upgradeFrames;
    public static long upgradeFrames() { return upgradeFrames; }
    private static PreviewKey previewKey;
    private static ChuteBlockEntity.BeltData plannedData;
    private static BlockPos plannedOrigin;
    private static pureneko.conveyor_belt_plus.util.BeltQuad[] plannedMesh;
    private static boolean plannedValid;
    private static BeltLayout layout;
    private static long lastPreview;
    private static int available(LocalPlayer player, ItemStack stack, net.minecraft.world.item.Item item) {
        int local = BeltSupplies.available(player, stack, item);
        return net.minecraftforge.fml.ModList.get().isLoaded("rtsbuilding")
                ? pureneko.conveyor_belt_plus.compat.rts.RtsClient.available(item, local) : local;
    }
    public static void drawCost(net.minecraftforge.client.event.RenderGuiEvent.Post event) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (player == null || player.isSpectator() || client.screen != null || client.options.hideGui
                || layout == null || client.level != previewKey.world() || lastPreview + 150_000_000L < System.nanoTime()) return;
        var held = player.getMainHandItem();
        if (held.getItem() != previewKey.item() || !previewKey.start().equals(ComponentContent.BELT_START.get(held))) return;
        var text = Component.empty().append(cost("belts", layout.units(), available(player, held, held.getItem())))
                .append("   ").append(cost("supports", layout.supports(), available(player, held, ItemContent.CONVEYOR_SUPPORT.get())))
                .append("   ").append(cost("chutes", layout.chutes(), previewKey.chutes()));
        var graphics = event.getGuiGraphics();
        int half = client.font.width(text) / 2 + 5;
        var gui = client.gui;
        // Forge has already accounted for heart rows, armour, air, hunger and mount health.
        int height = gui instanceof net.minecraftforge.client.gui.overlay.ForgeGui forge
                ? Math.max(forge.leftHeight, forge.rightHeight) : 59;
        int occupied = height - 10;
        if (visible(ITEM_NAME, gui)) occupied = Math.max(occupied, Math.max(height, 59) - (player.isCreative() ? 14 : 0));
        if (visible(ACTION_BAR, gui)) occupied = Math.max(height + 9, 68) + 4;
        graphics.pose().pushPose();
        graphics.pose().translate(graphics.guiWidth() / 2f, Math.max(4, graphics.guiHeight() - occupied - 14), 0);
        graphics.pose().scale(.8f, .8f, 1);
        graphics.fill(-half, -3, half, 11, 0xB0101318);
        graphics.drawCenteredString(client.font, text, 0, 0, 0xFFFFFF);
        graphics.pose().popPose();
    }

    private static Component cost(String type, int need, int available) {
        var label = Component.translatable("message.conveyor_belt_plus.cost." + type, need);
        return available < need ? label.withStyle(net.minecraft.ChatFormatting.RED, net.minecraft.ChatFormatting.BOLD) : label;
    }

    // Gui has no public visibility query for these two timed layers. If unavailable, reserve both rows.
    private static final java.lang.reflect.Field ITEM_NAME = timer("toolHighlightTimer", "f_92993_");
    private static final java.lang.reflect.Field ACTION_BAR = timer("overlayMessageTime", "f_92991_");
    private static java.lang.reflect.Field timer(String... names) {
        for (var name : names) {
            try {
                var field = Gui.class.getDeclaredField(name);
                if (field.trySetAccessible()) return field;
            } catch (ReflectiveOperationException | SecurityException ignored) {
                // Forge 1.20.1 uses SRG field names outside the development workspace.
            }
        }
        return null;
    }
    private static boolean visible(java.lang.reflect.Field timer, Gui gui) {
        try { return timer == null || timer.getInt(gui) > 0; }
        catch (IllegalAccessException ignored) { return true; }
    }
    public static void clear() {
        layout = null; previewKey = null; plannedData = cachedData = null;
        plannedMesh = cachedMesh = null; plannedOrigin = cachedOrigin = null;
    }
    private static ChuteBlockEntity.BeltData cachedData;
    private static BlockPos cachedOrigin;
    private static pureneko.conveyor_belt_plus.util.BeltQuad[] cachedMesh;
    public static void renderUpgrade(ClientLevel world, Camera camera, PoseStack matrices, MultiBufferSource consumers) {
        var target = pureneko.conveyor_belt_plus.client.BeltPickupTarget.currentUpgrade();
        if (target == null) {
            var client = Minecraft.getInstance();
            var player = client.player;
            var remote = net.minecraftforge.fml.ModList.get().isLoaded("rtsbuilding") ? pureneko.conveyor_belt_plus.compat.rts.RtsClient.view() : null;
            var selected = remote == null ? (player == null ? ItemStack.EMPTY : player.getMainHandItem()) : remote.stack();
            var cursor = remote == null ? client.hitResult : remote.hit();
            if (player == null || !(remote == null ? player.isShiftKeyDown() : net.minecraft.client.gui.screens.Screen.hasShiftDown()) || player.isSpectator() || !player.getAbilities().mayBuild
                    || !(selected.getItem() instanceof BeltItem held)
                    || !(cursor instanceof BlockHitResult hit)) return;
            var node = ConveyorNodeUtil.at(world, hit);
            var port = node instanceof ChuteBlockEntity chute ? chute.getOwnFacing()
                    : hit.getDirection().getAxis().isHorizontal() ? hit.getDirection() : player.getDirection().getOpposite();
            if (node instanceof ConveyorSupportBlockEntity support) {
                if (ComponentContent.BELT_START.contains(selected)) return;
                port = support.continuation(port);
            }
            var access = node == null ? null : node.pickupAccess(port);
            if (access == null || access.data() == null || !pureneko.conveyor_belt_plus.util.TierUpgrade.isUpgrade(access.tier(), held.getBeltTier())) return;
            target = new pureneko.conveyor_belt_plus.client.BeltPickupTarget.UpgradeTarget(hit.getBlockPos(), port, access.data(), access.tier(), held.getBeltTier());
        }
        if (cachedData != target.data() || !target.owner().equals(cachedOrigin)) {
            cachedData = target.data();
            cachedOrigin = target.owner();
            cachedMesh = ChuteBeltRenderer.createSplineModel(cachedData, cachedOrigin);
        }
        upgradeFrames++;
        float pulse = .5f + .5f * (float)Math.sin(pureneko.conveyor_belt_plus.util.BeltRenderClock.now(world) * .65);
        int alpha = (int)(65 + 125 * pulse);
        matrices.pushPose();
        var cameraPos = camera.getPosition();
        matrices.translate(cachedOrigin.getX() - cameraPos.x, cachedOrigin.getY() - cameraPos.y + (target.data().isVertical() ? 0 : .003), cachedOrigin.getZ() - cameraPos.z + (target.data().isVertical() ? .003 : 0));
        BeltMeshRenderer.draw(world, cachedMesh, matrices, consumers, target.tier(), 0, OverlayTexture.NO_OVERLAY,
                alpha << 24 | 0xFFFFFF, true, target.data().isVertical());
        matrices.popPose();
    }

    public static void renderPlannedBelt(ClientLevel world, Camera camera, PoseStack matrices,
                                         MultiBufferSource consumers) {
        var client = Minecraft.getInstance();
        var player = client.player;
        if (world == null || player == null || client.hitResult == null) return;
        var endpoint = player.getEyePosition().add(player.getLookAngle().scale(player.getBlockReach()));
        var hit = client.hitResult instanceof BlockHitResult block ? block
                : BlockHitResult.miss(endpoint, player.getDirection().getOpposite(), BlockPos.containing(endpoint));
        var stack = player.getMainHandItem();
        renderPlannedBelt(world, camera, matrices, consumers, stack, hit, player.getDirection(), player.isShiftKeyDown());
    }

    public static void renderPlannedBelt(ClientLevel world, Camera camera, PoseStack matrices,
                                         MultiBufferSource consumers, net.minecraft.world.item.ItemStack stack,
                                         BlockHitResult hit, Direction horizontalFacing) {
        renderPlannedBelt(world, camera, matrices, consumers, stack, hit, horizontalFacing, Minecraft.getInstance().player != null && Minecraft.getInstance().player.isShiftKeyDown());
    }

    public static void renderPlannedBelt(ClientLevel world, Camera camera, PoseStack matrices,
            MultiBufferSource consumers, ItemStack stack, BlockHitResult hit, Direction horizontalFacing, boolean sneak) {
        var player = Minecraft.getInstance().player;
        if (world == null || player == null || hit == null || !(stack.getItem() instanceof BeltItem beltItem)) return;
        boolean miss = hit.getType() == HitResult.Type.MISS;
        boolean hasStart = ComponentContent.BELT_START.contains(stack) && ComponentContent.BELT_DIR.contains(stack);
        boolean reverse = hasStart && Boolean.TRUE.equals(ComponentContent.BELT_REVERSE.get(stack));
        var clicked = hit.getBlockPos();
        var node = miss ? null : ConveyorNodeUtil.at(world, hit);
        var port = node != null && hit.getDirection().getAxis().isVertical()
                ? horizontalFacing.getOpposite() : hit.getDirection();
        if (node instanceof ChuteBlockEntity chute) port = chute.getOwnFacing();
        else if (node == null) port = BeltLayout.facing(world, clicked, hit.getDirection(), horizontalFacing, sneak, !hasStart || reverse);
        if (node instanceof ConveyorSupportBlockEntity support && !hasStart)
            port = support.continuation(sneak ? hit.getDirection() : horizontalFacing);
        if (sneak && node != null && !(hasStart && node instanceof ConveyorSupportBlockEntity)
                && node.outgoingBeltTier(port) > 0) return;
        int availableChutes = player.isCreative() ? Integer.MAX_VALUE
                : ChutePlacementPlan.count(ChutePlacementPlan.orderedInventory(player));

        var start = ComponentContent.BELT_START.get(stack);
        var startFacing = ComponentContent.BELT_DIR.get(stack);
        var approach = ComponentContent.BELT_APPROACH.get(stack);
        boolean supportStart = ComponentContent.BELT_SUPPORT.contains(stack);
        boolean isSupport = node instanceof ConveyorSupportBlockEntity;
        var key = new PreviewKey(world, world.getGameTime(), clicked, hit.getDirection(), horizontalFacing,
                start, startFacing, approach, stack.getItem(), ComponentContent.MIDPOINTS.get(stack), availableChutes, sneak, miss, supportStart, isSupport, reverse);
        lastPreview = System.nanoTime();
        if (key.equals(previewKey)) {
            draw(world, plannedData, plannedOrigin, camera, matrices, consumers, plannedValid, beltItem.getBeltTier());
            return;
        }
        layout = null;
        previewKey = key;
        plannedData = null;
        plannedMesh = null;
        plannedValid = false;

        if (start == null || startFacing == null) {
            if (miss) return;
            var position = node != null ? clicked : clicked.relative(hit.getDirection());
            var kind = BeltLayout.endpoint(world, position, port, clicked);
            boolean upstream = node instanceof ConveyorSupportBlockEntity stand && stand.openUpstream();
            if (upstream) port = port.getOpposite();
            boolean valid = node != null ? !node.isPortUsed(port)
                    && (upstream ? node.hasInputPort(port) : node.hasOutputPort(port))
                    && !(node instanceof ConveyorSupportBlockEntity stand && stand.carriesThroughBelt())
                    : BeltLayout.replaceable(world, position) && (kind == BeltLayout.End.CHUTE
                    ? availableChutes >= 1 : available(player, stack, ItemContent.CONVEYOR_SUPPORT.get()) > 0);
            var control = upstream ? BeltLayout.endControl(world, position, port, kind, port, true)
                    : BeltLayout.startControl(world, position, port, kind, isSupport);
            var tangent = control.getB();
            var from = upstream ? control.getA().subtract(tangent.scale(.8)) : control.getA();
            var data = new ChuteBlockEntity.BeltData(
                    List.of(new Tuple<>(from, tangent), new Tuple<>(from.add(tangent.scale(.8)), tangent)),
                    new double[]{.8});
            draw(world, data, position, camera, matrices, consumers, valid, beltItem.getBeltTier());
            return;
        }

        var position = node != null || miss ? clicked : clicked.relative(hit.getDirection());
        if (start.equals(position)) return;
        var origin = ComponentContent.BELT_ORIGIN.get(stack);
        if (origin != null && !origin.dimension().equals(world.dimension())) return;
        var guides = BeltItem.getStoredMidpoints(stack, world);
        var connection = BeltConnection.resolve(world, stack, clicked, position, port, node, guides);
        layout = miss ? null : connection.plan(world);
        var validData = layout == null ? null : layout.path();
        boolean valid = layout != null && layout.blocked() == null
                && connection.error(world, layout) == null
                && connection.guides().size() == java.util.Objects.requireNonNullElse(ComponentContent.MIDPOINTS.get(stack), List.of()).size()
                && availableChutes >= layout.chutes()
                && available(player, stack, stack.getItem()) >= layout.units()
                && available(player, stack, ItemContent.CONVEYOR_SUPPORT.get()) >= layout.supports()
                && pureneko.conveyor_belt_plus.util.SplineUtil.meetsMinimumIncline(validData.arcPath(),
                        pureneko.conveyor_belt_plus.config.ConveyorConfig.minimumBeltAngle());
        var data = validData;
        if (!miss && data == null) {
            var a = connection.start();
            var b = connection.end();
            var out = connection.out();
            var in = connection.in();
            var startKind = BeltLayout.endpoint(world, a, out, connection.origin() == null ? null : connection.origin().pos());
            var endKind = BeltLayout.endpoint(world, b, in, connection.clickedEnd());
            var next = connection.guides().isEmpty() ? b : connection.guides().get(0).getA();
            var turn = connection.turn();
            out = BeltLayout.outlet(startKind, connection.source(world), a, next, out, in, reverse ? turn : null);
            var tangent = reverse || turn == null || out.getAxis().isVertical() || in.getAxis().isVertical() ? in : turn;
            // A rejected turn is still drawn at the clicked anchor in cargo order.
            var from = BeltLayout.startControl(world, a, out, startKind, connection.supportStart());
            var to = BeltLayout.endControl(world, b, in, endKind, tangent, connection.supportEnd());
            data = BeltData.createAt(a, out, b, tangent, connection.guides(), false, 0, 0, from, to);
        }
        if (data == null) {
            var a = miss && reverse ? hit.getLocation() : BeltData.anchor(world, connection.start(), connection.out());
            var b = miss && !reverse ? hit.getLocation() : BeltData.anchor(world, connection.end(), connection.in());
            if (a.distanceToSqr(b) < .0001) b = a.add(Vec3.atLowerCornerOf(startFacing.getNormal()).scale(.8));
            var tangent = b.subtract(a).normalize();
            data = new BeltData(List.of(new Tuple<>(a,tangent),new Tuple<>(b,tangent)),new double[]{a.distanceTo(b)});
        }
        draw(world, data, connection.start(), camera, matrices, consumers, valid, beltItem.getBeltTier());
    }

    private static void draw(ClientLevel world, ChuteBlockEntity.BeltData data, BlockPos origin, Camera camera,
                             PoseStack matrices, MultiBufferSource consumers, boolean valid, int tier) {
        if (data == null || data.totalLength() < 0.001 || !Double.isFinite(data.totalLength())) return;
        if (plannedData != data || !origin.equals(plannedOrigin)) {
            plannedData = data;
            plannedOrigin = origin;
            plannedValid = valid;
            plannedMesh = ChuteBeltRenderer.createSplineModel(data, origin);
        }
        var quads = plannedMesh;
        if (quads == null) return;
        previewFrames++;
        matrices.pushPose();
        var cameraPos = camera.getPosition();
        matrices.translate(origin.getX() - cameraPos.x, origin.getY() - cameraPos.y,
                origin.getZ() - cameraPos.z);
        BeltMeshRenderer.draw(world, quads, matrices, consumers, tier, 0, OverlayTexture.NO_OVERLAY,
                valid ? 0xA060FFD0 : 0xB0FF6060, true, data.isVertical());
        matrices.popPose();
        if (layout != null && !layout.toPlace().isEmpty()) drawSupports(world, matrices, consumers, cameraPos, valid);
    }

    /** Show the exact stand footprints and highlight a blocked position before committing. */
    private static void drawSupports(ClientLevel world, PoseStack matrices, MultiBufferSource consumers,
                                     Vec3 camera, boolean valid) {
        var lines = consumers.getBuffer(net.minecraft.client.renderer.RenderType.lines());
        for (var entry : layout.toPlace().entrySet()) {
            var pos = entry.getKey();
            if (pos.distToCenterSqr(camera) > 128 * 128) continue;
            matrices.pushPose();
            matrices.translate(pos.getX() - camera.x, pos.getY() - camera.y, pos.getZ() - camera.z);
            if (pos.equals(layout.blocked())) {
                net.minecraft.client.renderer.LevelRenderer.renderLineBox(matrices, lines,
                        -.005, -.005, -.005, 1.005, 1.005, 1.005, 1f, .2f, .12f, 1f);
            } else {
                BeltLayout.support(entry.getValue()).getShape(world, pos).forAllBoxes((x1, y1, z1, x2, y2, z2) ->
                        net.minecraft.client.renderer.LevelRenderer.renderLineBox(matrices, lines, x1, y1, z1, x2, y2, z2,
                                valid ? .45f : 1f, valid ? 1f : .38f, valid ? .83f : .36f, .93f));
            }
            matrices.popPose();
        }
    }
}
