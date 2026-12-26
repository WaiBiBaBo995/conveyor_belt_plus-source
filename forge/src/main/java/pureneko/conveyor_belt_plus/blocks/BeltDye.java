package pureneko.conveyor_belt_plus.blocks;

import java.util.ArrayDeque;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import pureneko.conveyor_belt_plus.compat.rts.RtsCompat;
import pureneko.conveyor_belt_plus.util.BeltPlacement;

/** The server selects the material, visible run and connected outputs before charging one dye. */
public final class BeltDye {
    private BeltDye() {}

    public static boolean canPaint(ItemStack stack) {
        return !stack.isEmpty() && (stack.getItem() instanceof DyeItem || stack.is(Items.WATER_BUCKET));
    }

    // Use the dye's own material color. Extended DyeColor enums need no optional class references.
    public static int rgb(DyeItem dye) {
        var c = dye.getDyeColor().getTextureDiffuseColors();
        return Math.round(c[0] * 255) << 16 | Math.round(c[1] * 255) << 8 | Math.round(c[2] * 255);
    }

    public static boolean paint(Player player, BeltLink.Key key, boolean whole) {
        var eye = player.getEyePosition();
        return paintAlongRay(player, key, whole, eye,
                eye.add(player.getLookAngle().scale(player.getBlockReach())), false);
    }

    public static boolean paintAlongRay(Player player, BeltLink.Key key, boolean whole,
                                        Vec3 eye, Vec3 end, boolean remote) {
        if (!(player.level() instanceof ServerLevel world) || !player.isAlive() || player.isSpectator()
                || !player.getAbilities().mayBuild || player.isUsingItem()
                || player.containerMenu != player.inventoryMenu || !world.hasChunkAt(key.owner())) return false;
        var held = player.getMainHandItem();
        // Modifier intent travels with the click. Sneak state may arrive a tick later.
        if (!canPaint(held)) return false;
        if (remote && (!RtsCompat.validRay(player, eye, end.subtract(eye).normalize())
                || eye.distanceToSqr(end) > 128 * 128 + .01)) return false;
        var owner = ConveyorNodeUtil.route(world, key.owner(), key.port());
        var access = owner == null ? null : owner.pickupAccess(key.port());
        if (access == null || access.data() == null) return false;
        var hit = access.data().interactionPath().visibleHit(player, eye, end);
        if (hit == null || !BeltPlacement.allowed(player, BlockPos.containing(hit.point()), false)) return false;
        var destination = new BeltInsertion.Destination((BlockEntity) owner, key.port(), hit.point(), hit.progress());
        var item = held.getItem();
        if (!BeltInsertion.allowed(player, destination, held, remote)
                || player.getMainHandItem() != held || !held.is(item) || held.isEmpty()
                || ConveyorNodeUtil.route(world, key.owner(), key.port()) != owner) return false;
        var current = owner.pickupAccess(key.port());
        if (current == null || current.data() != access.data()) return false;
        int color = item instanceof DyeItem dye ? rgb(dye) : BeltPaint.CLEAR;
        var changes = plan(player, key, whole, access.data(), hit.progress(), color);
        if (changes == null || changes.isEmpty()) return false;
        for (var change : changes.entrySet()) {
            var output = change.getKey();
            change.getValue().node.setBeltPaint(output.port(), change.getValue().paint);
        }
        if (color != BeltPaint.CLEAR && !player.isCreative()) {
            held.shrink(1);
            if (!remote) BeltInsertion.syncInventory(player);
        }
        world.playSound(null, BlockPos.containing(hit.point()), color == BeltPaint.CLEAR
                ? SoundEvents.BUCKET_EMPTY : SoundEvents.DYE_USE, SoundSource.BLOCKS, .7f, 1f);
        return true;
    }

    private record Change(ConveyorNode node, BeltPaint paint) {}

    // Traverse through actual continuations only. Crossing braces and other splitter outputs
    // never enter the queue. Unavailable endpoints abort the entire operation before any edits.
    private static Map<BeltLink.Key, Change> plan(Player player, BeltLink.Key first, boolean whole,
                                                  ChuteBlockEntity.BeltData data, double hit, int color) {
        var world = player.level();
        var todo = new ArrayDeque<BeltLink.Key>();
        var visited = new java.util.HashSet<BeltLink.Key>();
        var changes = new LinkedHashMap<BeltLink.Key, Change>();
        todo.add(first);
        while (!todo.isEmpty()) {
            var key = todo.removeFirst();
            if (!visited.add(key)) continue;
            var owner = ConveyorNodeUtil.route(world, key.owner(), key.port());
            var link = owner == null ? null : owner.link(key.port());
            if (link == null || !BeltPlacement.allowed(player, key.owner(), false)
                    || !BeltPlacement.allowed(player, link.target(), false)) return null;
            var target = ConveyorNodeUtil.inlet(world, link.target(), link.inlet());
            if (target == null || !key.owner().equals(target.inputs().get(link.inlet()))) return null;
            if (whole && (!BeltLink.follow(world, owner, todo) || !BeltLink.follow(world, target, todo)))
                return null;
            double from = 0, to = 1;
            for (var pos : link.mounts().braces()) {
                if (!BeltPlacement.allowed(player, pos, false)) return null;
                if (whole) continue;
                // Both manual bends and automatic supports count, but removed stands do not.
                var stand = ConveyorNodeUtil.support(world, pos);
                if (stand == null || !stand.crossingLinks().contains(key)) continue;
                double t = data.arcPath().nearestProgress(pos.getCenter());
                if (t <= 0 || t >= 1) continue;
                if (t <= hit) from = Math.max(from, t);
                else to = Math.min(to, t);
            }
            var original = link.mounts().paint();
            var result = original.fill(from, to, color);
            if (!original.equals(result)) changes.put(key, new Change(owner, result));
        }
        return changes;
    }
}
