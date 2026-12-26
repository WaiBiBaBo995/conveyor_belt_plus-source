package pureneko.conveyor_belt_plus.util;

import java.util.Arrays;

/**
 * Accrue twentieths of an item, not floating point fractions. A sliding window
 * bounds bursts even when the previous packet had to wait for belt spacing.
 * No polling is needed on idle splitters.
 */
public final class ItemRate {
    public static final int UNLIMITED = -1;
    public static final int MAX = 1_048_576;
    private static final int SECOND = 20;
    private final int[] sent = new int[SECOND];
    private long tick = Long.MIN_VALUE;
    private int rate = UNLIMITED, credits, used;

    public int limit() { return rate; }

    public void set(int value) {
        if (value < UNLIMITED || value > MAX) throw new IllegalArgumentException("Item rate");
        if (rate == value) return;
        rate = value;
        tick = Long.MIN_VALUE;
        credits = used = 0;
        Arrays.fill(sent, 0);
    }

    public int available(long now, boolean splitBatch) {
        if (rate == UNLIMITED) return Integer.MAX_VALUE;
        if (rate == 0) return 0;
        if (tick == Long.MIN_VALUE || now < tick) {
            Arrays.fill(sent, 0);
            used = 0;
            // A capped share of a batch may be dispatched alongside an unrestricted
            // output. Otherwise a slow port would never receive infrequent batches.
            credits = splitBatch ? rate * SECOND : rate;
        } else if (now > tick) {
            int elapsed = (int) Math.min(SECOND, now - tick);
            for (int i = 1; i <= elapsed; i++) {
                int slot = Math.floorMod(tick + i, SECOND);
                used -= sent[slot];
                sent[slot] = 0;
            }
            if (elapsed > 1 && !splitBatch) credits = 0; // no idle catch-up on a fresh offer
            credits = Math.min(rate * SECOND, credits + (splitBatch ? elapsed : 1) * rate);
        }
        tick = now;
        return Math.min(credits / SECOND, rate - used);
    }

    public void consume(int amount) {
        if (rate == UNLIMITED || amount == 0) return;
        if (amount < 0 || amount > credits / SECOND || used + amount > rate)
            throw new IllegalArgumentException("Transfer exceeds available item quota");
        sent[Math.floorMod(tick, SECOND)] += amount;
        used += amount;
        credits -= amount * SECOND;
    }
}
