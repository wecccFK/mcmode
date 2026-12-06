package hk.arena.blockworks.client.rts;
import java.util.*;
public final class RtsCameraMathTest {
    private static int count;
    private static void check(boolean value) { count++; if (!value) throw new AssertionError("Check " + count); }
    private static void near(double actual, double expected) { check(Math.abs(actual - expected) < 1.0E-6D); }
    public static void main(String[] args) {
        // Yaw convention: 0 faces +Z, 90 faces -X.
        double[] south = RtsCameraMath.forward(0); near(south[0], 0); near(south[1], 1);
        double[] west = RtsCameraMath.forward(90); near(west[0], -1); near(west[1], 0);
        double[] rightOfSouth = RtsCameraMath.right(0); near(rightOfSouth[0], -1); near(rightOfSouth[1], 0);
        double[] rightOfWest = RtsCameraMath.right(90); near(rightOfWest[0], 0); near(rightOfWest[1], -1);

        // Pan is unit length for any diagonal input and empty for no input.
        double[] diagonal = RtsCameraMath.pan(0, 1, 1); near(Math.hypot(diagonal[0], diagonal[1]), 1);
        double[] idle = RtsCameraMath.pan(37, 0, 0); near(idle[0], 0); near(idle[1], 0);
        double[] strafing = RtsCameraMath.pan(0, 0, 1); near(strafing[0], -1); near(strafing[1], 0);

        // Yaw is continuous, so interpolation never sweeps the long way round.
        near(RtsCameraMath.normalizeYaw(-90), 270); near(RtsCameraMath.normalizeYaw(450), 90); near(RtsCameraMath.normalizeYaw(360), 0);
        near(RtsCameraMath.rotate(350, 20, 0.3D), 356); near(RtsCameraMath.rotate(10, -100, 0.3D), -20);
        near(RtsCameraMath.rotate(355, 100, 0.3D), 385); near(RtsCameraMath.rotate(0, -1000, 0.3D), -300);
        near(RtsCameraMath.lerpAngle(350, 370, 0.5D), 360); near(RtsCameraMath.lerpAngle(10, 10, 0.5D), 10);
        near(RtsCameraMath.lerpAngle(-20, 20, 0.25D), -10);

        // Height is its own state: the wheel moves it multiplicatively, the keys linearly.
        near(RtsCameraMath.heightByWheel(16, 1, 1.15D, 8, 64), 16 / 1.15D);
        check(RtsCameraMath.heightByWheel(16, -1, 1.15D, 8, 64) > 16);
        near(RtsCameraMath.heightByWheel(8, 5, 1.15D, 8, 64), 8);
        near(RtsCameraMath.heightByWheel(64, -5, 1.15D, 8, 64), 64);
        near(RtsCameraMath.heightByWheel(30, 0, 1.15D, 8, 64), 30);
        near(RtsCameraMath.heightByWheel(30, 1, 1.0D, 8, 64), 30);
        near(RtsCameraMath.heightByStep(20, 2, 8, 64), 22);
        near(RtsCameraMath.heightByStep(63, 5, 8, 64), 64);
        near(RtsCameraMath.heightByStep(9, -5, 8, 64), 8);

        // Pitch is free in both directions and stops short of the poles.
        near(RtsCameraMath.pitchByDrag(55, 100, 0.3D), 85);
        near(RtsCameraMath.pitchByDrag(0, 0, 0.3D), 0);
        near(RtsCameraMath.pitchByDrag(85, 100, 0.3D), RtsCameraMath.MAX_PITCH);
        near(RtsCameraMath.pitchByDrag(-85, -100, 0.3D), -RtsCameraMath.MAX_PITCH);
        check(RtsCameraMath.pitchByDrag(0, 100000, 0.3D) < 90);
        check(RtsCameraMath.pitchByDrag(0, -100000, 0.3D) > -90);
        check(RtsCameraMath.pitchByDrag(-20, 100, 0.3D) > 0);

        // Radius and area limits, with per-axis sliding.
        RtsCameraMath.AreaTest everywhere = (x, z) -> true;
        double[] free = RtsCameraMath.move(0, 0, 3, 4, 0, 0, 48, everywhere); near(free[0], 3); near(free[1], 4);
        double[] blocked = RtsCameraMath.move(0, 0, 3, 4, 0, 0, 48, (x, z) -> x <= 1);
        near(blocked[0], 0); near(blocked[1], 4);
        double[] slidX = RtsCameraMath.move(47, 0, 3, 0, 0, 0, 48, everywhere); near(slidX[0], 47); near(slidX[1], 0);
        double[] slidZ = RtsCameraMath.move(0, 47, 0, 3, 0, 0, 48, everywhere); near(slidZ[0], 0); near(slidZ[1], 47);
        double[] stopped = RtsCameraMath.move(47, 47, 3, 3, 0, 0, 48, everywhere); near(stopped[0], 47); near(stopped[1], 47);
        check(RtsCameraMath.withinRadius(48, 0, 0, 0, 48)); check(!RtsCameraMath.withinRadius(48.5D, 0, 0, 0, 48));
        check(RtsCameraMath.withinRadius(30, 30, 0, 0, 48));
        System.out.println("PASS: " + count + " RTS camera assertions");
    }
}
