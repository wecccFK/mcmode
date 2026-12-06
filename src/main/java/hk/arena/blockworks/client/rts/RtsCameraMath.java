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

    public static double clamp(double value, double min, double max) {
        return value < min ? min : Math.min(value, max);
    }

    public static double normalizeYaw(double yawDegrees) {
        double y = yawDegrees % 360.0D;
        if (y < 0) y += 360.0D;
        return y;
    }

    public static double rotate(double yawDegrees, double deltaPixels, double degreesPerPixel) {
        return normalizeYaw(yawDegrees + deltaPixels * degreesPerPixel);
    }

    /** Scroll up (positive delta) lowers the camera towards the ground. */
    public static double zoomByWheel(double zoom, double scrollDelta, double step) {
        return clamp(zoom - scrollDelta * step, 0.0D, 1.0D);
    }

    /** Exponential mapping keeps both the low and the high end usable. */
    public static double heightForZoom(double zoom, double minHeight, double maxHeight) {
        double z = clamp(zoom, 0.0D, 1.0D);
        return minHeight * Math.pow(maxHeight / minHeight, z);
    }

    /** The higher the camera, the steeper it looks down: 35 degrees at the bottom, 89 at the top. */
    public static double pitchForZoom(double zoom) {
        return clamp(35.0D + 54.0D * clamp(zoom, 0.0D, 1.0D), -89.0D, 89.0D);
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
