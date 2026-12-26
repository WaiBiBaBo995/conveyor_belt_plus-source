package pureneko.conveyor_belt_plus.util;

/** Conserves a whole input batch and rotates the remainder between outputs. */
public final class SplitDistribution {
    private SplitDistribution() {}

    public record Result(int[] counts, int nextIndex) {}

    /** Water-fill available ports and redistribute a saturated port's unused share. */
    public static Result capped(int total, int[] capacities, int startIndex) {
        int n = capacities.length;
        if (total < 0 || n < 1 || n > 4) throw new IllegalArgumentException();
        var counts = new int[n];
        int next = Math.floorMod(startIndex, n);
        while (total > 0) {
            int open = 0;
            for (int i = 0; i < n; i++) if (counts[i] < capacities[i]) open++;
            if (open == 0) break;
            int share = Math.max(1, total / open);
            int start = next;
            for (int i = 0; i < n && total > 0; i++) {
                int index = (start + i) % n;
                int amount = Math.min(share, capacities[index] - counts[index]);
                if (amount <= 0) continue;
                counts[index] += amount;
                total -= amount;
                next = (index + 1) % n;
            }
        }
        return new Result(counts, next);
    }

    public static Result divide(int total, int outputs, int startIndex) {
        if (total < 0 || outputs < 1 || outputs > 4) throw new IllegalArgumentException();
        int start = Math.floorMod(startIndex, outputs);
        int[] counts = new int[outputs];
        for (int offset = 0; offset < outputs; offset++)
            counts[(start + offset) % outputs] = total / outputs + (offset < total % outputs ? 1 : 0);
        return new Result(counts, (start + total % outputs) % outputs);
    }
}
