package pureneko.conveyor_belt_plus;

import pureneko.conveyor_belt_plus.util.BeltVisualState;
import pureneko.conveyor_belt_plus.util.ProgressAnimation;

/** Play back real two-tick chute updates and one-tick splitter updates at fractional frame times. */
final class BeltMotionTests {
    static void run() {
        for (int fps : new int[]{120, 60, 144, 30}) {
            moving(fps, 20, 2);
            moving(fps, 20, 1);
            moving(fps, 15, 2);
            moving(fps, 10, 2);
        }
        stalledServer();
        idleRoute();
        broadcastTiming();
        unevenDelivery();
    }

    private static void moving(int fps, int tps, int interval) {
        var route = new BeltVisualState();
        var server = new BeltVisualState();
        var item = new ProgressAnimation(0);
        int next = 0, frozen = 0;
        double previous = 0, peak = 0;
        for (int frame = 0; frame < fps * 10; frame++) {
            double now = frame * 20.0 / fps;
            // Alternating 0/1 tick delay produces 3/1 tick gaps on ordinary belts.
            while (true) {
                double arrival = Math.ceil(next * 20.0 / tps) + (next / interval % 2);
                if (arrival > now) break;
                if (next > 0) {
                    for (int tick = next - interval; tick < next; tick++) server.advance(.05, tick);
                }
                route.receive(server.distance(), server.snapshotStep(next), next, arrival);
                if (next > 0) item.update((next - 1) * .001, next - 1);
                item.update(next * .001, next);
                next += interval;
            }
            double time = route.presentationTick(now);
            double shown = item.value(time) * 1000;
            require(Math.abs(route.renderedDistance(time) - shown * .05) < 1e-7, "item and tread diverged");
            require(shown >= previous - 1e-7 && shown <= next - interval + 1e-7, "rewind or prediction");
            if (frame >= fps / 2) {
                double speed = (shown - previous) * fps / 20;
                if (speed < 1e-6) frozen++;
                peak = Math.max(peak, speed);
            }
            previous = shown;
        }
        System.out.printf(java.util.Locale.ROOT, "Motion %d FPS, %d TPS, sync interval %d: %d/%d frozen, peak %.3fx%n",
                fps, tps, interval, frozen, fps * 10 - fps / 2, peak);
        require(frozen == 0 && peak <= 1.25 + 1e-6, "delivery jitter caused a freeze or jump");
        require(previous >= next - interval - 6, "presentation fell behind the server");
    }

    private static void unevenDelivery() {
        // Sixty seconds with 0..150 ms jitter. Ordered transport can deliver multiple snapshots at once.
        var random = new java.util.Random(7201);
        var route = new BeltVisualState();
        int next = 0, arrival = 0;
        double previous = 0;
        for (int frame = 0; frame < 7200; frame++) {
            double now = frame / 6.0;
            while (now >= arrival) {
                route.receive(next, next == 0 ? 0 : 1, next, arrival);
                next += 2;
                arrival = Math.max(arrival, next + random.nextInt(4));
            }
            double shown = route.renderedDistance(route.presentationTick(now));
            if (frame >= 120) {
                require(shown > previous && shown - previous <= 1.25 / 6 + 1e-7, "burst caused a stall or jump");
                require(shown <= next - 2 && shown >= next - 12, "burst exceeded the snapshot window");
            }
            previous = shown;
        }
    }

    private static void stalledServer() {
        var route = new BeltVisualState();
        route.receive(10, 1, 10, 0);
        require(route.presentationTick(40) == 10, "stalled server must stop at the last sample");
        double previous = 10;
        for (int frame = 0; frame < 120; frame++) {
            double now = 40 + frame / 6.0;
            if (frame % 12 == 0) {
                int tick = 12 + frame / 6;
                route.receive(tick, 1, tick, now);
            }
            double shown = route.presentationTick(now);
            require(shown >= previous && shown - previous <= 1.25 / 6 + 1e-7, "jump on stall recovery");
            require(shown == route.presentationTick(now), "render passes advanced the same frame twice");
            previous = shown;
        }
        require(previous > 24, "stall recovery took too long");
        require(route.presentationTick(100) == 30, "last update never finished");
    }

    private static void idleRoute() {
        var route = new BeltVisualState();
        route.receive(12, 0, 100, 0);
        route.receive(13, 1, 500, 400);
        require(route.renderedDistance(route.presentationTick(400)) == 12, "idle gap became movement");
        require(route.renderedDistance(route.presentationTick(406)) == 13, "late restart after idle");
        route.restore(0);
        route.receive(0, 0, 1, 410);
        require(route.presentationTick(420) == 1, "old timeline leaked into a replacement route");
    }

    private static void broadcastTiming() {
        var route = new BeltVisualState();
        route.advance(.05, 100);
        require(route.snapshotStep(100) == .05 && route.snapshotStep(101) == .05, "step lost at broadcast");
        require(route.step(101) == 0 && route.snapshotStep(102) == 0, "stale step after idle");
        route.advance(0, 101);
        require(route.snapshotStep(101) == 0, "stationary sample reused a moving step");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
