package pureneko.conveyor_belt_plus.util;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import pureneko.conveyor_belt_plus.blocks.BeltPickup;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity;

/** Cached narrow belt envelopes, shared by client selection and authoritative server ray checks. */
public final class BeltHitPath {
    public record Hit(Vec3 point, float progress) {}
    private final Vec3[] points;
    private final AABB[] segments;
    private final AABB bounds;
    private final boolean vertical;

    public BeltHitPath(ChuteBlockEntity.BeltData data) {
        int count = Math.max(1, Math.min(4096, (int) Math.ceil(data.totalLength() / .375)));
        points = new Vec3[count + 1];
        segments = new AABB[count];
        vertical = data.isVertical();
        for (int i = 0; i <= count; i++) {
            points[i] = SplineUtil.getPositionOnSpline(data, i / (float) count);
            points[i] = vertical ? BeltGeometry.surfacePoint(data, points[i]) : points[i].add(0, -.045, 0);
        }
        AABB all = null;
        for (int i = 0; i < count; i++) {
            var a = points[i]; var b = points[i + 1];
            var box = new AABB(a, b).inflate(.36);
            segments[i] = box;
            all = all == null ? box : all.minmax(box);
        }
        bounds = all;
    }

    /** Server-side interaction with a belt surface behind neither blocks nor entities. */
    public Hit visibleHit(Player player, Vec3 eye, Vec3 end) {
        var ray = raycast(eye, end);
        if (ray == null || !BeltPickup.unobstructed(player, eye, ray.point())) return null;
        return ProjectileUtil.getEntityHitResult(player, eye, end, new AABB(eye, end).inflate(1),
                entity -> !entity.isSpectator() && entity.isPickable(), eye.distanceToSqr(ray.point())) == null ? ray : null;
    }

    public Hit raycast(Vec3 eye, Vec3 end) {
        if (BeltPickup.rayHit(bounds, eye, end) == null) return null;
        Hit nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (int i = 0; i < segments.length; i++) {
            if (BeltPickup.rayHit(segments[i], eye, end) == null) continue;
            // Test the visible ribbon in its own frame. A world-aligned box alone can intercept
            // a click intended for the support beneath a slope or for an adjacent interface.
            var delta = points[i + 1].subtract(points[i]);
            double length = delta.length();
            if (length < 1e-8) continue;
            var forward = delta.scale(1 / length);
            var side = vertical ? new Vec3(1, 0, 0) : forward.cross(new Vec3(0, 1, 0)).normalize();
            var normal = vertical ? new Vec3(0, 0, 1) : side.cross(forward);
            var a = eye.subtract(points[i]);
            var b = end.subtract(points[i]);
            double overlap = Math.min(.045, length * .14);
            var box = new AABB(-.334, -.154, i == 0 ? 0 : -overlap,
                    .334, .004, i == segments.length - 1 ? length : length + overlap);
            var local = BeltPickup.rayHit(box, new Vec3(a.dot(side), a.dot(normal), a.dot(forward)),
                    new Vec3(b.dot(side), b.dot(normal), b.dot(forward)));
            if (local == null) continue;
            var hit = points[i].add(side.scale(local.x)).add(normal.scale(local.y)).add(forward.scale(local.z));
            if (eye.distanceToSqr(hit) >= distance) continue;
            double along = net.minecraft.util.Mth.clamp(local.z / length, 0, 1);
            nearest = new Hit(hit, (float) ((i + along) / segments.length));
            distance = eye.distanceToSqr(hit);
        }
        return nearest;
    }
}
