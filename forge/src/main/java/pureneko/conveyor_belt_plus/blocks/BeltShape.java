package pureneko.conveyor_belt_plus.blocks;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Tuple;
import net.minecraft.world.phys.Vec3;
import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity.BeltData;
import pureneko.conveyor_belt_plus.util.SplineUtil;

/** A window on the original Hermite curve. Splitting never retangents or re-prices the route. */
public record BeltShape(List<Vec3> controls, double from, double to) {
    public static BeltShape of(BeltData data) {
        var vectors = new ArrayList<Vec3>();
        for (var point : data.allPoints()) {
            vectors.add(point.getA());
            vectors.add(point.getB());
        }
        return new BeltShape(List.copyOf(vectors), 0, 1);
    }

    public BeltShape slice(double a, double b) {
        return new BeltShape(controls, from + (to - from) * a, from + (to - from) * b);
    }

    public BeltData path() {
        var points = new ArrayList<Tuple<Vec3, Vec3>>();
        for (int i = 0; i < controls.size(); i += 2)
            points.add(new Tuple<>(controls.get(i), controls.get(i + 1)));
        var arc = SplineUtil.ArcLengthPath.create(points);
        if (from == 0 && to == 1) return new BeltData(points, arc);
        var part = arc.slice(from, to);
        // Uncut ends keep the exact port tangent, including a previous repair's angled joint.
        var start = points.get(0).getB();
        var end = points.get(points.size() - 1).getB();
        return new BeltData(List.of(
                new Tuple<>(part.position(0), from == 0 ? start : part.endpointTangent(true, start)),
                new Tuple<>(part.position(1), to == 1 ? end : part.endpointTangent(false, end))), part);
    }

    void write(CompoundTag tag) {
        var list = new ListTag();
        for (var v : controls) {
            var vector = new CompoundTag();
            vector.putDouble("x", v.x);
            vector.putDouble("y", v.y);
            vector.putDouble("z", v.z);
            list.add(vector);
        }
        tag.put("curve", list);
        tag.putDouble("fromArc", from);
        tag.putDouble("toArc", to);
    }

    static BeltShape read(CompoundTag tag) {
        var list = tag.getList("curve", Tag.TAG_COMPOUND);
        if (list.size() < 4 || list.size() % 2 != 0) return null;
        var controls = new ArrayList<Vec3>();
        for (int i = 0; i < list.size(); i++) {
            var v = list.getCompound(i);
            controls.add(new Vec3(v.getDouble("x"), v.getDouble("y"), v.getDouble("z")));
        }
        double a = tag.getDouble("fromArc"), b = tag.getDouble("toArc");
        return a >= 0 && b <= 1 && a < b ? new BeltShape(List.copyOf(controls), a, b) : null;
    }
}
