package hk.arena.blockworks.client.rts;

/**
 * Engine-independent camera maths for the limited RTS planning view.
 * No Minecraft types, so the whole movement contract is testable without a client.
 */
public final class RtsCameraMath {
    private RtsCameraMath() {}

    /** Minecraft yaw convention: 0 faces +Z, 90 faces -X. Returns {x, z}. */
    public static double[] forward(double yawDegrees) {
        double r = Math.toRadians(yawDegrees);
        return new double[] { -Math.sin(r), Math.cos(r) };
    }

    /** Screen-right direction for a yaw. Returns {x, z}. */
    public static double[] right(double yawDegrees) {
        double r = Math.toRadians(yawDegrees);
        return new double[] { -Math.cos(r), -Math.sin(r) };
    }

    /** forwardInput: +1 = W, -1 = S. strafeInput: +1 = D, -1 = A. Returns a unit {dx, dz}, or zeros. */
    public static double[] pan(double yawDegrees, double forwardInput, double strafeInput) {
        double[] f = forward(yawDegrees), r = right(yawDegrees);
        double dx = f[0] * forwardInput + r[0] * strafeInput;
        double dz = f[1] * forwardInput + r[1] * strafeInput;
        double length = Math.sqrt(dx * dx + dz * dz);
        if (length < 1.0E-6D) return new double[] { 0.0D, 0.0D };
        return new double[] { dx / length, dz / length };
    }

    /** Minecraft pitch convention: positive looks down. Never reaches the poles, so the view never flips. */
    public static final double MAX_PITCH = 89.0D;

    /**
     * Scroll up (positive delta) lowers the camera. The change is multiplicative so that a wheel notch
     * means the same visual step near the ground and high up. A factor of 1 or less is rejected.
     */
    public static double heightByWheel(double height, double scrollDelta, double factor, double min, double max) {
        if (factor <= 1.0D) return clamp(height, min, max);
        return clamp(height * Math.pow(factor, -scrollDelta), min, max);
    }

    /** Linear vertical travel for the raise and lower keys. */
    public static double heightByStep(double height, double deltaBlocks, double min, double max) {
        return clamp(height + deltaBlocks, min, max);
    }

    /** Free pitch for a drag gesture: dragging down looks further down, like the vanilla camera. */
    public static double pitchByDrag(double pitchDegrees, double deltaPixels, double degreesPerPixel) {
        return clamp(pitchDegrees + deltaPixels * degreesPerPixel, -MAX_PITCH, MAX_PITCH);
    }

    public static double clamp(double value, double min, double max) {
        return value < min ? min : Math.min(value, max);
    }

    public static double normalizeYaw(double yawDegrees) {
        double y = yawDegrees % 360.0D;
        if (y < 0) y += 360.0D;
        return y;
    }

    /**
     * Yaw is deliberately left unbounded. The camera entity interpolates between its previous and its
     * current rotation, so a wrap from 359 to 0 would make that interpolation sweep the long way round
     * and the view would snap through a full turn.
     */
    public static double rotate(double yawDegrees, double deltaPixels, double degreesPerPixel) {
        return yawDegrees + deltaPixels * degreesPerPixel;
    }

    /** Plain interpolation, correct because the angles are never wrapped. */
    public static double lerpAngle(double from, double to, double t) {
        return from + (to - from) * t;
    }

    public static boolean withinRadius(double x, double z, double anchorX, double anchorZ, double radius) {
        double dx = x - anchorX, dz = z - anchorZ;
        return dx * dx + dz * dz <= radius * radius;
    }

    public interface AreaTest { boolean allowed(double x, double z); }

    /**
     * Moves with per-axis sliding. The camera never leaves the radius and never enters an area the
     * caller rejects, which is how the view stays inside already loaded terrain.
     */
    public static double[] move(double x, double z, double dx, double dz,
                                double anchorX, double anchorZ, double radius, AreaTest area) {
        double nx = x + dx, nz = z + dz;
        if (withinRadius(nx, nz, anchorX, anchorZ, radius) && area.allowed(nx, nz)) return new double[] { nx, nz };
        if (withinRadius(nx, z, anchorX, anchorZ, radius) && area.allowed(nx, z)) return new double[] { nx, z };
        if (withinRadius(x, nz, anchorX, anchorZ, radius) && area.allowed(x, nz)) return new double[] { x, nz };
        return new double[] { x, z };
    }
}
