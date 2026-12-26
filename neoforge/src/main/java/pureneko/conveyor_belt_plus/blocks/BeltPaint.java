package pureneko.conveyor_belt_plus.blocks;

import java.util.Arrays;
import java.util.TreeMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

/**
 * Piecewise constant RGB along the normalized arc length of a single output route.
 * The first color starts at 0, each subsequent one at the next boundary.
 * No registry or enum references survive here, even for modded dyes.
 */
public final class BeltPaint {
    public static final int CLEAR = -1;
    public static final BeltPaint EMPTY = new BeltPaint(new double[0], new int[] { CLEAR });
    private static final double EPS = 1e-9;
    private final double[] starts;
    private final int[] colors;

    private BeltPaint(double[] starts, int[] colors) {
        this.starts = starts;
        this.colors = colors;
    }

    public boolean isEmpty() { return this == EMPTY; }
    public double[] boundaries() { return starts.clone(); }

    public int colorAt(double progress) {
        int i = Arrays.binarySearch(starts, progress);
        return colors[i >= 0 ? i + 1 : -i - 1];
    }

    /** Merge adjacent equal runs. In particular, washing the last run clears the NBT. */
    private static BeltPaint compact(TreeMap<Double, Integer> changes) {
        var edges = new double[changes.size() - 1];
        var palette = new int[changes.size()];
        palette[0] = changes.get(0d);
        int n = 0;
        for (var entry : changes.entrySet()) {
            if (palette[n] == entry.getValue()) continue;
            edges[n] = entry.getKey();
            palette[++n] = entry.getValue();
        }
        if (n == 0 && palette[0] == CLEAR) return EMPTY;
        return new BeltPaint(Arrays.copyOf(edges, n), Arrays.copyOf(palette, n + 1));
    }

    public BeltPaint fill(double from, double to, int rgb) {
        if (!(0 <= from && from < to && to <= 1) || rgb < CLEAR || rgb > 0xffffff)
            throw new IllegalArgumentException("Invalid belt color range");
        if (from == 0 && to == 1)
            return rgb == CLEAR ? EMPTY : new BeltPaint(new double[0], new int[] { rgb });
        var changes = new TreeMap<Double, Integer>();
        changes.put(0d, colors[0]);
        for (int i = 0; i < starts.length; i++) {
            if (starts[i] < from - EPS || starts[i] > to + EPS)
                changes.put(starts[i], colors[i + 1]);
        }
        changes.put(from, rgb);
        if (to < 1) changes.put(to, colorAt(to + EPS));
        return compact(changes);
    }

    /** Match the same arc window that BeltShape retains on a partial cut. */
    public BeltPaint slice(double from, double to) {
        if (starts.length == 0 || from == 0 && to == 1) return this;
        var changes = new TreeMap<Double, Integer>();
        changes.put(0d, colorAt(from + EPS));
        for (int i = 0; i < starts.length; i++) {
            if (starts[i] > from + EPS && starts[i] < to - EPS)
                changes.put((starts[i] - from) / (to - from), colors[i + 1]);
        }
        return compact(changes);
    }

    void write(CompoundTag nbt) {
        if (isEmpty()) return;
        var runs = new ListTag();
        for (int i = 0; i < colors.length; i++) {
            var run = new CompoundTag();
            run.putDouble("from", i == 0 ? 0 : starts[i - 1]);
            run.putInt("rgb", colors[i]);
            runs.add(run);
        }
        nbt.put("beltPaint", runs);
    }

    static BeltPaint read(CompoundTag nbt) {
        if (!nbt.contains("beltPaint", Tag.TAG_LIST)) return EMPTY;
        var changes = new TreeMap<Double, Integer>();
        changes.put(0d, CLEAR);
        for (var item : nbt.getList("beltPaint", Tag.TAG_COMPOUND)) {
            var run = (CompoundTag) item;
            double t = run.getDouble("from");
            int rgb = run.getInt("rgb");
            if (t >= 0 && t < 1 && rgb >= CLEAR && rgb <= 0xffffff
                    && run.contains("from", Tag.TAG_DOUBLE) && run.contains("rgb", Tag.TAG_INT))
                changes.put(t == 0 ? 0d : t, rgb);
        }
        return compact(changes);
    }

    @Override public boolean equals(Object obj) {
        return this == obj || obj instanceof BeltPaint p
                && Arrays.equals(starts, p.starts) && Arrays.equals(colors, p.colors);
    }

    @Override public int hashCode() { return 31 * Arrays.hashCode(starts) + Arrays.hashCode(colors); }
}
