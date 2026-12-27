package pureneko.conveyor_belt_plus.util;

/** Route odometer and the shared presentation timeline for its tread and cargo. */
public final class BeltVisualState {
    // Two normal chute updates plus half a tick for integer arrival timestamps.
    public static final double BUFFER_TICKS = 4.5;
    private double distance;
    private double step;
    private long movementTick = Long.MIN_VALUE;
    private ProgressAnimation animation = new ProgressAnimation(0);
    private long latestTick = Long.MIN_VALUE;
    private double lastClientTick;
    private double presentation;
    private double serverRate;
    private double playbackRate;

    public void advance(double distanceMoved, long serverTick) {
        step = Math.max(0, distanceMoved);
        distance += step;
        movementTick = serverTick;
    }

    public double distance() { return distance; }
    public double step(long serverTick) { return movementTick == serverTick ? step : 0; }

    /** Chunk updates can be broadcast after game time advances but before block entities tick. */
    public double snapshotStep(long serverTick) {
        return movementTick == serverTick || movementTick == serverTick - 1 ? step : 0;
    }

    public void restore(double savedDistance) {
        distance = Math.max(0, savedDistance);
        step = 0;
        movementTick = Long.MIN_VALUE;
        latestTick = Long.MIN_VALUE;
        animation = new ProgressAnimation(distance);
    }

    public void receive(double value, double lastStep, long serverTick, double clientTick) {
        if (serverTick < latestTick) return;
        if (latestTick == Long.MIN_VALUE || serverTick - latestTick > BUFFER_TICKS) {
            // No updates are sent while idle. Skip the idle interval, keeping the first step.
            presentation = serverTick - BUFFER_TICKS;
            lastClientTick = clientTick;
            playbackRate = serverRate = 1;
        } else if (serverTick > latestTick) {
            // Spend elapsed time against the old sample limit. A late arrival cannot suddenly
            // consume the whole new interval, even after the server has stalled for seconds.
            presentationTick(clientTick);
            double buffered = serverTick - presentation;
            // Allow a tick of late delivery and one coalesced two-tick update. Correcting every
            // early packet would empty the buffer again just before the next late one.
            double error = buffered - net.minecraft.util.Mth.clamp(buffered, BUFFER_TICKS - 1, BUFFER_TICKS + 2);
            // Track sustained server slowdown separately from short-term buffer corrections.
            serverRate = net.minecraft.util.Mth.clamp(serverRate + error / 10, .25, 1);
            playbackRate = net.minecraft.util.Mth.clamp(serverRate + error / 4, .25, 1.25);
        }
        // A stationary period is a plateau, not one slow interpolation across the entire idle gap.
        double previous = Math.max(0, value - lastStep);
        if (latestTick == Long.MIN_VALUE) animation.reset(previous, serverTick - 1);
        else animation.update(previous, serverTick - 1);
        latestTick = serverTick;
        animation.update(value, serverTick);
        distance = value;
    }

    public double presentationTick(double clientTick) {
        if (latestTick == Long.MIN_VALUE) return clientTick;
        if (clientTick > lastClientTick) {
            presentation = Math.min(latestTick, presentation + (clientTick - lastClientTick) * playbackRate);
            lastClientTick = clientTick;
        }
        return presentation;
    }

    public double renderedDistance(double presentationTick) { return animation.value(presentationTick); }
}
