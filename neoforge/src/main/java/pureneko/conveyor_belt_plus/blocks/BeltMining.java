package pureneko.conveyor_belt_plus.blocks;

import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import pureneko.conveyor_belt_plus.registry.BlockContent;
import pureneko.conveyor_belt_plus.util.BeltHitPath;

/** A hold packet is a heartbeat, never an amount of work or a client-supplied hit coordinate. */
public final class BeltMining {
    private BeltMining() {}
    private record Work(BeltLink link, boolean whole, BlockPos hit, ItemStack tool,
                        long tick, float progress, ChuteBlockEntity.BeltData data) {}
    private static final WeakHashMap<Player, Work> digging = new WeakHashMap<>();

    public static void cancel(Player player) { digging.remove(player); }

    public static float speed(Player player, BlockPos hit) {
        return player.isCreative() ? 1 : BlockContent.CONVEYOR_SUPPORT_BLOCK.get().defaultBlockState()
                .getDestroyProgress(player, player.level(), hit);
    }

    public static BeltHitPath.Hit trace(Player player, ChuteBlockEntity.BeltData data) {
        if (data == null || player.isSpectator() || !player.isAlive() || !player.getAbilities().mayBuild
                || player.isUsingItem() || player.containerMenu != player.inventoryMenu) return null;
        var eye = player.getEyePosition();
        var end = eye.add(player.getLookAngle().scale(player.blockInteractionRange()));
        var ray = data.interactionPath().raycast(eye, end);
        if (ray == null || !BeltPickup.unobstructed(player, eye, ray.point())) return null;
        return ProjectileUtil.getEntityHitResult(player, eye, end, new AABB(eye, end).inflate(1),
                entity -> !entity.isSpectator() && entity.isPickable(), eye.distanceToSqr(ray.point())) == null ? ray : null;
    }

    public static boolean hold(Player player, BeltLink.Key key, boolean whole) {
        if (!(player.level() instanceof ServerLevel world)) return false;
        var owner = ConveyorNodeUtil.route(world, key.owner(), key.port());
        var access = owner == null ? null : owner.pickupAccess(key.port());
        var ray = access == null ? null : trace(player, access.data());
        var link = owner == null ? null : owner.link(key.port());
        if (ray == null || link == null) { cancel(player); return false; }
        var hit = BlockPos.containing(ray.point());
        if (!world.hasChunkAt(hit) || !world.mayInteract(player, hit)) { cancel(player); return false; }
        long now = world.getGameTime();
        var previous = digging.get(player);
        var held = player.getMainHandItem();
        boolean same = previous != null && previous.whole == whole && previous.link.equals(link)
                && previous.data == access.data() && previous.hit.equals(hit)
                && ItemStack.isSameItemSameComponents(previous.tool, held);
        if (same && previous.tick == now) return false;
        float progress = (same && now - previous.tick <= 2 ? previous.progress : 0) + speed(player, hit);
        if (progress < 1) {
            digging.put(player, new Work(link, whole, hit, held.copy(), now, progress, access.data()));
            return false;
        }
        cancel(player);
        if (!BeltRemoval.mine(player, key, ray.progress(), whole, hit)) return false;
        var state = BlockContent.CONVEYOR_SUPPORT_BLOCK.get().defaultBlockState();
        if (!player.isCreative()) held.mineBlock(world, state, hit, player);
        world.levelEvent(2001, hit, net.minecraft.world.level.block.Block.getId(state));
        return true;
    }
}
