package pureneko.conveyor_belt_plus.blocks;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity.BeltData;
import pureneko.conveyor_belt_plus.util.BeltGeometry;

/** Local pixel coordinates. The same oriented parts determine the visual model and the selection boxes. */
public record SupportPose(Vec3 surface, Vec3 tangent, Vec3 normal, boolean lift,
                          List<Part> parts, VoxelShape shape) {
    public static final double CLEARANCE = 12;
    private static final Vec3 X = new Vec3(1, 0, 0), Y = new Vec3(0, 1, 0), Z = new Vec3(0, 0, 1);

    public enum Finish { FOOT, STEEL, RAIL, PAD, PISTON, ORANGE, RIVET, RUBBER }

    /** Half-axes allow both the renderer and the server to handle pitched, skewed and offset braces. */
    public record Part(Vec3 centre, Vec3 x, Vec3 y, Vec3 z, Finish finish) {
        Vec3 radius() {
            return new Vec3(Math.abs(x.x) + Math.abs(y.x) + Math.abs(z.x),
                    Math.abs(x.y) + Math.abs(y.y) + Math.abs(z.y),
                    Math.abs(x.z) + Math.abs(y.z) + Math.abs(z.z));
        }

        VoxelShape bounds() {
            var r = radius();
            var min = centre.subtract(r).scale(1 / 16d);
            var max = centre.add(r).scale(1 / 16d);
            return Shapes.box(min.x, min.y, min.z, max.x, max.y, max.z);
        }
    }

    public static SupportPose create(BlockPos pos, Direction facing, BeltData path) {
        boolean lift = path != null && path.isVertical();
        Vec3 point = new Vec3(8, 8, 8);
        Vec3 tangent = Vec3.atLowerCornerOf(facing.getNormal());
        if (path != null && path.totalLength() > .001) {
            var arc = path.arcPath();
            double t = arc.nearestProgress(pos.getCenter());
            point = BeltGeometry.surfacePoint(path, arc.position(t)).subtract(Vec3.atLowerCornerOf(pos)).scale(16);
            double delta = .075 / path.totalLength();
            var window = arc.sampleWindow(t - delta, t + delta);
            tangent = window[1].subtract(window[0]).normalize();
        }
        if (!lift) point = point.add(0, -.045 * 16, 0); // BeltMeshRenderer's horizontal surface offset
        if (lift) tangent = Y;
        var right = lift ? X : tangent.cross(Y).normalize();
        var up = lift ? Z : right.cross(tangent).normalize();

        var boxes = new ArrayList<Part>();
        var base = new Frame(boxes, lift ? new Vec3(8, 0, 1.2) : new Vec3(8, 0, 8), X, Y, Z);
        double depth = lift ? 2.3 : 8;
        var shape = base.box(0, .575, 0, 10, 1.15, depth, Finish.FOOT).bounds();
        for (int end : new int[]{-1, 1}) {
            for (int side : new int[]{-1, 1})
                base.box(end * 4, 1.27, side * (lift ? .57 : 3), .88, .33, .88, Finish.RIVET);
        }

        // The belt skirt is .15 blocks deep. Keep its bearing surface just clear of the moving mesh.
        var cradle = new Frame(boxes, point, right, up, tangent.scale(-1));
        var joint = point.add(up.scale(-3.55));
        var axis = joint.subtract(base.origin.add(0, 1, 0));
        double length = axis.length();
        if (length > .15) {
            var pole = axis.normalize();
            var across = Math.abs(pole.dot(Z)) > .95 ? Y.cross(pole).normalize() : pole.cross(Z).normalize();
            var post = new Frame(boxes, base.origin.add(0, 1, 0), across, pole, across.cross(pole));
            var shaft = post.box(0, length * .51, 0, 2.55, length * 1.08, lift ? 1.5 : 2.55, Finish.PISTON);
            post.box(0, length * .245, 0, 3.55, length * .49, lift ? 2 : 3.55, Finish.STEEL);
            post.box(0, length * .48, 0, 3.75, .46, lift ? 2.15 : 3.75, Finish.RUBBER);
            shape = Shapes.or(shape, shaft.bounds());
        }

        var rail = cradle.box(0, -3.32, 0, 15, 1.59, 4, Finish.RAIL);
        cradle.box(0, -2.6, 0, CLEARANCE, .36, 3.5, Finish.PAD);
        shape = Shapes.or(shape, rail.bounds());
        for (int side : new int[]{-1, 1}) {
            var jaw = cradle.box(side * 6.75, -1.1, 0, 1.5, 3, 4, Finish.STEEL);
            cradle.box(side * 6.75, .37, 0, 1.5, .36, 3.98, Finish.ORANGE);
            cradle.box(side * 7.6, -1.36, 0, .27, .87, 2.16, Finish.ORANGE);
            for (int end : new int[]{-1, 1})
                cradle.box(side * 5.35, -3.3, end * 2.06, .8, .76, .2, Finish.RIVET);
            shape = Shapes.or(shape, jaw.bounds());
        }
        return new SupportPose(point, tangent, up, lift, List.copyOf(boxes), shape.optimize());
    }

    /** Visual bridge from an existing free end to the mouth of a newly fitted interface. */
    SupportPose dock(BlockPos pos, Direction face, BeltData path) {
        if (lift || path == null || !face.getAxis().isHorizontal()
                || path.arcPath().position(1).distanceToSqr(pos.getCenter()) > .0001
                || tangent.dot(Vec3.atLowerCornerOf(face.getOpposite().getNormal())) < .999) return this;
        var boxes = new ArrayList<>(parts);
        var tray = new Frame(boxes, surface, tangent.cross(Y).normalize(), normal, tangent.scale(-1));
        tray.box(0, -1.22, -3.57, 10.5, 1.75, 7.14, Finish.RAIL);
        for (int i = 0; i < 4; i++)
            tray.box(0, -.29, -1 - 1.55 * i, 8.72, .62, 1.04, Finish.PISTON);
        for (int side : new int[]{-1, 1}) {
            tray.box(side * 4.91, -.54, -3.19, .94, 1.48, 6.38, Finish.STEEL);
            tray.box(side * 4.91, .23, -2.37, .93, .14, 1.25, Finish.ORANGE);
        }
        return new SupportPose(surface, tangent, normal, false, List.copyOf(boxes), shape);
    }

    private record Frame(List<Part> parts, Vec3 origin, Vec3 x, Vec3 y, Vec3 z) {
        Part box(double px, double py, double pz, double w, double h, double d, Finish finish) {
            var box = new Part(origin.add(x.scale(px)).add(y.scale(py)).add(z.scale(pz)),
                    x.scale(w * .5), y.scale(h * .5), z.scale(d * .5), finish);
            parts.add(box);
            return box;
        }
    }
}
