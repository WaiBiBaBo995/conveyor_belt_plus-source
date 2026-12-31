package pureneko.conveyor_belt_plus.util;

import pureneko.conveyor_belt_plus.blocks.ChuteBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Tuple;
import net.minecraft.world.phys.Vec3;

public final class SplineUtil {

    private SplineUtil() {}

    private static final int PATH_SAMPLES = 96;
    public static final double DEFAULT_MIN_TURN_RADIUS = 1.25;
    private static final double MIN_ENDPOINT_ALIGNMENT = Math.cos(Math.toRadians(60));

    public static Vec3 getPositionOnSpline(ChuteBlockEntity.BeltData data, double t) {
        return data.arcPath().position(t);
    }

    /** Both ends of a narrow progress window, resolved with one arc-length lookup. */
    public static Vec3[] getWindowOnSpline(ChuteBlockEntity.BeltData data, double from, double to) {
        return data.arcPath().sampleWindow(from, to);
    }

    /** Cached arc-length lookup on the original Hermite geometry; equal progress means equal distance. */
    public static final class ArcLengthPath {
        private final Vec3[] points;
        private final double[] distances;
        private final int[] segmentStarts;
        private final int[] segmentEnds;
        private final double totalLength;

        private ArcLengthPath(Vec3[] points, double[] distances, int[] segmentStarts, int[] segmentEnds) {
            this.points = points;
            this.distances = distances;
            this.segmentStarts = segmentStarts;
            this.segmentEnds = segmentEnds;
            this.totalLength = distances[distances.length - 1];
        }

        public static ArcLengthPath create(List<Tuple<Vec3, Vec3>> controls) {
            return create(controls, getSegmentLengths(controls));
        }

        public static ArcLengthPath create(List<Tuple<Vec3, Vec3>> controls, double[] lengths) {
            var samples = new ArrayList<Vec3>();
            var cumulative = new ArrayList<Double>();
            samples.add(controls.get(0).getA());
            cumulative.add(0d);
            var segmentStarts = new int[controls.size() - 1];
            var segmentEnds = new int[controls.size() - 1];
            double distance = 0;
            for (int segment = 0; segment < controls.size() - 1; segment++) {
                segmentStarts[segment] = samples.size() - 1;
                var from = controls.get(segment);
                var to = controls.get(segment + 1);
                double tangentLength = lengths[segment] * 1.5;
                int count = net.minecraft.util.Mth.clamp((int) Math.ceil(lengths[segment] * 32), 32, 4096);
                for (int step = 1; step <= count; step++) {
                    var point = getPointOnHermiteSpline(from.getA(), from.getB().scale(tangentLength),
                            to.getA(), to.getB().scale(tangentLength), step / (double) count);
                    distance += samples.get(samples.size() - 1).distanceTo(point);
                    samples.add(point);
                    cumulative.add(distance);
                }
                segmentEnds[segment] = samples.size() - 1;
            }
            return new ArcLengthPath(samples.toArray(Vec3[]::new),
                    cumulative.stream().mapToDouble(Double::doubleValue).toArray(),
                    segmentStarts, segmentEnds);
        }

        /** Keep the same sampled polyline and arc-length table, including exact cut points. */
        public ArcLengthPath slice(double from, double to) {
            double start = length() * from, end = length() * to;
            int first = 0, last = points.length;
            while (first < points.length && distances[first] <= start) first++;
            while (last > first && distances[last - 1] >= end) last--;
            int n = last - first + 2;
            Vec3[] samples = new Vec3[n];
            double[] lengths = new double[n];
            samples[0] = position(from);
            samples[n - 1] = position(to);
            lengths[n - 1] = end - start;
            for (int i = first; i < last; i++) {
                samples[1 + i - first] = points[i];
                lengths[1 + i - first] = distances[i] - start;
            }
            return new ArcLengthPath(samples, lengths, new int[]{0}, new int[]{n - 1});
        }

        public double nearestProgress(Vec3 point) {
            double best = Double.POSITIVE_INFINITY, progress = 0;
            for (int i = 1; i < points.length; i++) {
                var delta = points[i].subtract(points[i - 1]);
                if (delta.lengthSqr() < 1e-12) continue;
                double t = net.minecraft.util.Mth.clamp(point.subtract(points[i - 1]).dot(delta) / delta.lengthSqr(), 0, 1);
                double dist = point.distanceToSqr(points[i - 1].lerp(points[i], t));
                if (dist < best) {
                    best = dist;
                    progress = (distances[i - 1] + t * (distances[i] - distances[i - 1])) / length();
                }
            }
            return progress;
        }

        public double length() { return totalLength; }

        /** Travel direction of the first or last edge inside this slice, never across a cut. */
        public Vec3 endpointTangent(boolean atStart, Vec3 fallback) {
            int endpoint = atStart ? 0 : points.length - 1;
            int step = atStart ? 1 : -1;
            for (int i = endpoint + step; i >= 0 && i < points.length; i += step) {
                var delta = points[i].subtract(points[endpoint]);
                double length = delta.length();
                // A cut can land within rounding error of a cached sample. Skip this sliver
                // unless it is the entire slice. Vec3.normalize() discards lengths below 1e-4.
                if (length > 1e-7 || length > 0 && (i == 0 || i == points.length - 1))
                    return delta.scale(step / length);
            }
            return fallback;
        }

        public Vec3 position(double progress) {
            if (progress <= 0 || length() <= 0) return points[0];
            if (progress >= 1) return points[points.length - 1];
            double target = progress * length();
            return sampleAt(java.util.Arrays.binarySearch(distances, target), target);
        }

        /**
         * Samples both ends of a narrow ascending progress window with a single binary search.
         * Rendering uses it to estimate travel direction without resolving the arc length twice.
         */
        public Vec3[] sampleWindow(double fromProgress, double toProgress) {
            double total = length();
            if (total <= 0) return new Vec3[] { points[0], points[0] };
            double from = net.minecraft.util.Mth.clamp(fromProgress, 0, 1) * total;
            int index = java.util.Arrays.binarySearch(distances, from);
            int cursor = Math.max(0, (index >= 0 ? index : -index - 1) - 1);
            return new Vec3[] { sampleAt(index, from), sampleAfter(cursor, net.minecraft.util.Mth.clamp(toProgress, 0, 1) * total) };
        }

        private Vec3 sampleAt(int index, double target) {
            if (index >= 0) return points[index];
            int next = -index - 1;
            int previous = Math.max(0, next - 1);
            double span = distances[next] - distances[previous];
            return points[previous].lerp(points[next], span > 0 ? (target - distances[previous]) / span : 0);
        }

        /** Walks forward from a known segment; both window samples are close together. */
        private Vec3 sampleAfter(int cursor, double target) {
            while (cursor + 1 < distances.length && distances[cursor + 1] <= target) cursor++;
            if (cursor + 1 >= distances.length || distances[cursor] == target) return points[cursor];
            double span = distances[cursor + 1] - distances[cursor];
            return points[cursor].lerp(points[cursor + 1], span > 0 ? (target - distances[cursor]) / span : 0);
        }
    }

    // approximates segment length by sampling 2 points along the line, and returning the total distance
    public static double getLineLength(Vec3 from, Vec3 fromTangent, Vec3 to, Vec3 toTangent) {

        var approxLength = from.distanceTo(to);
        if (fromTangent.distanceToSqr(toTangent) < 0.1)
            approxLength += 1;

        var midPointA = getPointOnHermiteSpline(from, fromTangent.scale(approxLength), to, toTangent.scale(approxLength), 0.33f);
        var midPointB = getPointOnHermiteSpline(from, fromTangent.scale(approxLength), to, toTangent.scale(approxLength), 0.66f);

        return from.distanceTo(midPointA) + midPointA.distanceTo(midPointB) + midPointB.distanceTo(to);
    }

    /** Validates the same cached path used by transport and rendering. */
    public static boolean isPathUsable(ArcLengthPath arc, Vec3 startDir, Vec3 endDir) {
        return isPathUsable(arc, startDir, endDir, DEFAULT_MIN_TURN_RADIUS, 0);
    }

    public static boolean isPathUsable(ArcLengthPath arc, Vec3 startDir, Vec3 endDir,
                                       double minimumAngleDegrees) {
        return isPathUsable(arc, startDir, endDir, DEFAULT_MIN_TURN_RADIUS, minimumAngleDegrees);
    }

    public static boolean isPathUsable(ArcLengthPath arc, Vec3 startDir, Vec3 endDir,
                                       double minimumTurnRadius, double minimumAngleDegrees) {
        var totalLength = arc.length();
        if (!Double.isFinite(totalLength) || totalLength < 0.35) return false;

        var start = arc.position(0);
        var end = arc.position(1);
        var startTravel = arc.position(1 / (double) PATH_SAMPLES).subtract(start);
        var endTravel = end.subtract(arc.position((PATH_SAMPLES - 1) / (double) PATH_SAMPLES));
        if (startTravel.lengthSqr() < 1.0E-8 || endTravel.lengthSqr() < 1.0E-8)
            return false;
        if (startTravel.normalize().dot(startDir.normalize()) < MIN_ENDPOINT_ALIGNMENT
                || endTravel.normalize().dot(endDir.normalize()) < MIN_ENDPOINT_ALIGNMENT)
            return false;

        if (minimumTurnRadius <= 0)
            return minimumAngleDegrees <= 0 || meetsMinimumIncline(arc, minimumAngleDegrees);

        var samples = new Vec3[PATH_SAMPLES + 1];
        samples[0] = start;
        samples[PATH_SAMPLES] = end;
        for (int i = 1; i < PATH_SAMPLES; i++)
            samples[i] = arc.position(i / (double) PATH_SAMPLES);

        for (int segment = 0; segment < arc.segmentStarts.length; segment++) {
            int first = (int) Math.round(arc.distances[arc.segmentStarts[segment]] / totalLength * PATH_SAMPLES);
            int last = (int) Math.round(arc.distances[arc.segmentEnds[segment]] / totalLength * PATH_SAMPLES);
            first = Math.max(0, Math.min(PATH_SAMPLES, first));
            last = Math.max(first, Math.min(PATH_SAMPLES, last));
            for (int i = first + 1; i < last; i++) {
                var incoming = samples[i].subtract(samples[i - 1]);
                var outgoing = samples[i + 1].subtract(samples[i]);
                if (incoming.lengthSqr() < 1.0E-8 || outgoing.lengthSqr() < 1.0E-8) return false;

                var dot = Math.max(-1, Math.min(1,
                        incoming.normalize().dot(outgoing.normalize())));
                var turnAngle = Math.acos(dot);
                if (turnAngle > 0.05) {
                    var localArcLength = (incoming.length() + outgoing.length()) * 0.5;
                    if (minimumTurnRadius > 0 && localArcLength / turnAngle < minimumTurnRadius) return false;
                }
            }
        }
        return minimumAngleDegrees <= 0 || meetsMinimumIncline(arc, minimumAngleDegrees);
    }

    public static boolean meetsMinimumIncline(ArcLengthPath arc, double minimumAngleDegrees) {
        if (!Double.isFinite(minimumAngleDegrees) || minimumAngleDegrees <= 0) return true;
        for (int segment = 0; segment < arc.segmentStarts.length; segment++) {
            var start = arc.points[arc.segmentStarts[segment]];
            var end = arc.points[arc.segmentEnds[segment]];
            double horizontalDistance = Math.hypot(end.x - start.x, end.z - start.z);
            double angle = Math.toDegrees(Math.atan2(Math.abs(end.y - start.y), horizontalDistance));
            if (angle + 1.0E-7 < minimumAngleDegrees) return false;
        }
        return true;
    }

    private static double[] getSegmentLengths(List<Tuple<Vec3, Vec3>> points) {
        var lengths = new double[points.size() - 1];
        for (int i = 0; i < lengths.length; i++) {
            var from = points.get(i);
            var to = points.get(i + 1);
            lengths[i] = getLineLength(from.getA(), from.getB(), to.getA(), to.getB());
        }
        return lengths;
    }

    // calculates the facing of the middle points automatically. Returns a pair for each point with the desired tangent (to the next point)
    public static List<Tuple<Vec3, Vec3>> getPointPairs(Vec3 start, Vec3 startDir, Vec3 end, Vec3 endDir, List<Tuple<Vec3, Vec3>> middlePoints) {

        var pointsWithTangents = new ArrayList<Tuple<Vec3, Vec3>>();
        pointsWithTangents.add(new Tuple<>(start, startDir));

        var currentFrom = start.add(startDir.scale(0.3f));

        for (int index = 0; index <= middlePoints.size(); index++) {
            var pair = index < middlePoints.size()
                    ? middlePoints.get(index) : new Tuple<>(end, endDir);

            if (pair.getA().equals(end)) {
                pointsWithTangents.add(new Tuple<>(end, endDir));
                break;
            }

            var currentTo = pair.getA();
            var distA = currentFrom.distanceTo(pair.getA().add(pair.getB()));
            var distB = currentFrom.distanceTo(pair.getA().subtract(pair.getB()));
            var currentToDir = distA > distB ? pair.getB() : pair.getB().scale(-1);

            currentFrom = currentTo.add(currentToDir.scale(-0.3f));

            pointsWithTangents.add(new Tuple<>(currentTo, currentToDir));
        }

        return pointsWithTangents;

    }

    /**
     * Calculates a point on a cubic Hermite spline.
     *
     * @param pointA   The starting point of the spline (P0).
     * @param tangentA The tangent vector (derivative) at pointA (M0). The curve will start
     *                 moving in this direction with a "velocity" given by its magnitude.
     * @param pointB   The ending point of the spline (P1).
     * @param tangentB The tangent vector (derivative) at pointB (M1). The curve will arrive
     *                 at pointB with this tangent.
     * @param t        The interpolation parameter, ranging from 0.0 (returns pointA) to 1.0 (returns pointB).
     *                 Values outside this range will be clamped.
     * @return A Vec3d representing the point on the Hermite spline at parameter t.
     */
    public static Vec3 getPointOnHermiteSpline(Vec3 pointA, Vec3 tangentA, Vec3 pointB, Vec3 tangentB, double t) {
        // Clamp t to the range [0, 1]
        if (t < 0.0) t = 0.0;
        if (t > 1.0) t = 1.0;

        double t2 = t * t;
        double t3 = t2 * t;

        // Hermite basis functions
        double h00 = 2.0 * t3 - 3.0 * t2 + 1.0;
        double h10 = t3 - 2.0 * t2 + t;
        double h01 = -2.0 * t3 + 3.0 * t2;
        double h11 = t3 - t2;

        // Calculate the point on the spline
        // H(t) = h00(t)*P0 + h10(t)*M0 + h01(t)*P1 + h11(t)*M1
        Vec3 termP0 = pointA.scale(h00);
        Vec3 termM0 = tangentA.scale(h10);
        Vec3 termP1 = pointB.scale(h01);
        Vec3 termM1 = tangentB.scale(h11);

        return termP0.add(termM0).add(termP1).add(termM1);
    }

}
