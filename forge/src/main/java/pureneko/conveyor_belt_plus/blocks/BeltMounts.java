package pureneko.conveyor_belt_plus.blocks;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Tuple;
import net.minecraft.world.level.Level;

/**
 * Construction receipt stored on the source of a route. Braces are positions on
 * the original curve, not new curve controls. A removed guide must not change
 * an existing curve after reloading the world or reprice a route on upgrade.
 */
public record BeltMounts(int units, List<BlockPos> braces, List<Direction> guideDirections,
                         List<BlockPos> cuts, BeltShape shape, BeltPaint paint) {
    public BeltMounts(int units, List<BlockPos> braces, List<Direction> guideDirections) {
        this(units, braces, guideDirections, List.of(), null, BeltPaint.EMPTY);
    }

    public BeltMounts withCuts(List<BlockPos> positions) {
        return new BeltMounts(units, braces, guideDirections, positions, shape, paint);
    }

    public BeltMounts withShape(ChuteBlockEntity.BeltData data) {
        return new BeltMounts(units, braces, guideDirections, cuts, BeltShape.of(data), paint);
    }

    public BeltMounts withPaint(BeltPaint colors) {
        return new BeltMounts(units, braces, guideDirections, cuts, shape, colors);
    }

    public static final BeltMounts LEGACY = new BeltMounts(1, List.of(), List.of());

    public BeltMounts {
        braces = List.copyOf(braces);
        cuts = List.copyOf(cuts);
        guideDirections = List.copyOf(guideDirections);
    }

    public static BeltMounts capture(Level world, int units, List<BlockPos> braces, List<BlockPos> guides) {
        return new BeltMounts(units, braces, guides.stream().map(pos ->
                ConveyorNodeUtil.support(world, pos).facing()).toList());
    }

    public List<Tuple<BlockPos, Direction>> guides(Level world, List<BlockPos> points) {
        var result = new ArrayList<Tuple<BlockPos, Direction>>(points.size());
        for (int i = 0; i < points.size(); i++) {
            var pos = points.get(i);
            if (i < guideDirections.size()) {
                result.add(new Tuple<>(pos, guideDirections.get(i)));
            } else if (world.hasChunkAt(pos)) {
                var support = ConveyorNodeUtil.support(world, pos);
                if (support != null) result.add(new Tuple<>(pos, support.facing()));
            }
        }
        return result;
    }

    public void write(CompoundTag nbt) {
        nbt.putInt("beltUnits", units);
        if (shape != null) shape.write(nbt);
        paint.write(nbt);
        if (!cuts.isEmpty()) nbt.putLongArray("beltCuts", cuts.stream().mapToLong(BlockPos::asLong).toArray());
        if (!braces.isEmpty()) nbt.putLongArray("beltBraces", braces.stream().mapToLong(BlockPos::asLong).toArray());
        if (!guideDirections.isEmpty())
            nbt.putIntArray("guideDirections", guideDirections.stream().mapToInt(Direction::get3DDataValue).toArray());
    }

    public static BeltMounts read(CompoundTag nbt) {
        if (!nbt.contains("beltUnits")) return LEGACY;
        return new BeltMounts(Math.max(1, nbt.getInt("beltUnits")),
                Arrays.stream(nbt.getLongArray("beltBraces")).mapToObj(BlockPos::of).toList(),
                Arrays.stream(nbt.getIntArray("guideDirections")).mapToObj(Direction::from3DDataValue).toList(),
                Arrays.stream(nbt.getLongArray("beltCuts")).mapToObj(BlockPos::of).toList(), BeltShape.read(nbt), BeltPaint.read(nbt));
    }
}
