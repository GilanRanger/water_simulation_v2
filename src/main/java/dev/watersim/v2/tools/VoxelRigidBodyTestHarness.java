package dev.watersim.v2.tools;

import com.hypixel.hytale.math.vector.Rotation3f;
import dev.watersim.v2.physics.VoxelRigidBodyPhysics;
import dev.watersim.v2.wave.SeaState;
import dev.watersim.v2.wave.WaveField;
import org.joml.Quaterniond;
import org.joml.Vector3d;

import java.util.Locale;

/**
 * Headless 30 TPS offline test suite for VoxelRigidBodyPhysics using a 4x3x3 wooden prism (36 voxels).
 */
public final class VoxelRigidBodyTestHarness {

    private static final double DT = 1.0 / 30.0;
    private static final double BASE_Y = 114.875;

    public static void main(String[] args) {
        boolean allPass = true;
        System.out.println("=== WaterSimV2 6-DOF Voxel Rigid-Body Physics Offline Test Suite (4x3x3 Prism, 30 TPS) ===");

        VoxelRigidBodyPhysics.BodyShape woodPrism =
            VoxelRigidBodyPhysics.BodyShape.createPrism(4, 3, 3, 0.55, "Wood_Drywood_Planks");
        VoxelRigidBodyPhysics.BodyShape stonePrism =
            VoxelRigidBodyPhysics.BodyShape.createPrism(4, 3, 3, 2.40, "Rock_Stone");

        // 1. Calm-water exact Archimedes equilibrium test (density 0.55 -> 55% submerged)
        allPass &= testCalmEquilibrium(woodPrism);

        // 2. 10m drop splashdown test
        allPass &= testSplashdown(woodPrism);

        // 3. Tilted 45-deg self-righting stability test
        allPass &= testSelfRighting(woodPrism);

        // 4. Open-ocean JONSWAP Storm 60s float & drift test
        allPass &= testStormWaves(woodPrism);

        // 5. Dense stone 4x3x3 prism sink test
        allPass &= testStoneSinking(stonePrism);

        // 6. Hytale Rotation3f YXZ quaternion roundtrip seam test
        allPass &= testRotationRoundtrip(woodPrism);

        // 7 & 8. Hollow 5x3x7 wooden "bowl" ship hull tests (calm upright + 60s storm upright stability!)
        VoxelRigidBodyPhysics.BodyShape woodBowl =
            VoxelRigidBodyPhysics.BodyShape.createBowl(5, 3, 7, "Wood_Darkwood_Planks", "Wood_Drywood_Planks");
        allPass &= testBowlCalm(woodBowl);
        allPass &= testBowlStorm(woodBowl);

        // 9, 10, 11, 12. Pirate Sloop v2 tests (connectivity, calm self-righting, 60s storm, WASD driving controls!)
        VoxelRigidBodyPhysics.BodyShape pirateSloop = VoxelRigidBodyPhysics.BodyShape.createSloop();
        allPass &= testSloopConnectivity(pirateSloop);
        allPass &= testSloopCalm(pirateSloop);
        allPass &= testSloopStorm(pirateSloop);
        allPass &= testSloopDrivingControls(pirateSloop);

        System.out.println("====================================================================================");
        System.out.println(allPass ? "OVERALL RESULT: ALL 12 VOXEL RIGID-BODY TESTS PASSED!" : "OVERALL RESULT: SOME TESTS FAILED!");
        if (!allPass) System.exit(1);
    }

    private static boolean testCalmEquilibrium(VoxelRigidBodyPhysics.BodyShape shape) {
        WaveField flat = new WaveField(SeaState.OFF);
        VoxelRigidBodyPhysics.BodyState st = new VoxelRigidBodyPhysics.BodyState(0.0, BASE_Y, 0.0);
        VoxelRigidBodyPhysics.StepStats last = null;
        for (int i = 0; i < 30 * 15; i++) {
            last = VoxelRigidBodyPhysics.step(shape, st, BASE_Y, i * DT, 1.0, flat, DT);
        }
        // For height=3.0 and density=0.55, submerged depth = 0.55 * 3.0 = 1.65m -> CoM at BASE_Y - 0.15m
        double expectedY = BASE_Y - 0.15;
        double errY = Math.abs(st.pos.y - expectedY);
        boolean pass = last != null && errY < 0.05 && Math.abs(last.submergedFraction() - 0.55) < 0.03
            && Math.abs(st.vel.y) < 0.02 && Math.abs(Math.toDegrees(last.pitchRad())) < 1.0 && Math.abs(Math.toDegrees(last.rollRad())) < 1.0;
        System.out.printf(Locale.ROOT,
            "[%s] 1. Calm Equilibrium (4x3x3 Wood rho=0.55): comY=%.3f (exp=%.3f) sub=%.1f%% vy=%.4f pitch=%.2fdeg roll=%.2fdeg%n",
            pass ? "PASS" : "FAIL", st.pos.y, expectedY, last.submergedFraction() * 100.0, st.vel.y,
            Math.toDegrees(last.pitchRad()), Math.toDegrees(last.rollRad()));
        return pass;
    }

    private static boolean testSplashdown(VoxelRigidBodyPhysics.BodyShape shape) {
        WaveField flat = new WaveField(SeaState.OFF);
        VoxelRigidBodyPhysics.BodyState st = new VoxelRigidBodyPhysics.BodyState(0.0, BASE_Y + 10.0, 0.0);
        double minY = 9999.0;
        boolean anyNaN = false;
        VoxelRigidBodyPhysics.StepStats last = null;
        for (int i = 0; i < 30 * 20; i++) {
            last = VoxelRigidBodyPhysics.step(shape, st, BASE_Y, i * DT, 1.0, flat, DT);
            if (Double.isNaN(st.pos.y)) { anyNaN = true; break; }
            minY = Math.min(minY, st.pos.y);
        }
        double plungeDepth = BASE_Y - minY;
        boolean pass = !anyNaN && last != null && plungeDepth > 1.0 && plungeDepth < 6.5
            && Math.abs(st.pos.y - (BASE_Y - 0.15)) < 0.08 && Math.abs(st.vel.y) < 0.05;
        System.out.printf(Locale.ROOT,
            "[%s] 2. 10m Drop Splashdown: maxPlunge=%.2fm settledY=%.3f sub=%.1f%% vy=%.4f%n",
            pass ? "PASS" : "FAIL", plungeDepth, st.pos.y, last.submergedFraction() * 100.0, st.vel.y);
        return pass;
    }

    private static boolean testSelfRighting(VoxelRigidBodyPhysics.BodyShape shape) {
        WaveField flat = new WaveField(SeaState.OFF);
        VoxelRigidBodyPhysics.BodyState st = new VoxelRigidBodyPhysics.BodyState(0.0, BASE_Y, 0.0);
        st.rot.rotationYXZ(0.3, Math.toRadians(35.0), Math.toRadians(40.0));
        VoxelRigidBodyPhysics.StepStats last = null;
        for (int i = 0; i < 30 * 20; i++) {
            last = VoxelRigidBodyPhysics.step(shape, st, BASE_Y, i * DT, 1.0, flat, DT);
        }
        // Check that one of the stable faces (or upright) settled cleanly with low angular velocity
        double endAngSpd = st.angVel.length();
        boolean pass = last != null && endAngSpd < 0.05 && Math.abs(last.submergedFraction() - 0.55) < 0.05;
        System.out.printf(Locale.ROOT,
            "[%s] 3. Tilted 35/40deg Stability: endPitch=%.1fdeg endRoll=%.1fdeg endOmega=%.4f sub=%.1f%%%n",
            pass ? "PASS" : "FAIL", Math.toDegrees(last.pitchRad()), Math.toDegrees(last.rollRad()), endAngSpd, last.submergedFraction() * 100.0);
        return pass;
    }

    private static boolean testStormWaves(VoxelRigidBodyPhysics.BodyShape shape) {
        WaveField storm = new WaveField(SeaState.MODERATE);
        double initWave = storm.sampleHeightOnly(0.0, 0.0, 0.0, 1.0);
        VoxelRigidBodyPhysics.BodyState st = new VoxelRigidBodyPhysics.BodyState(0.0, BASE_Y + initWave - 0.15, 0.0);

        double maxPitch = 0.0, maxRoll = 0.0, maxSpd = 0.0, sumSub = 0.0;
        double yawAccum = 0.0;
        float prevYaw = 0.0f;
        boolean anyNaN = false;
        int steps = 30 * 60;

        for (int i = 0; i < steps; i++) {
            VoxelRigidBodyPhysics.StepStats r = VoxelRigidBodyPhysics.step(shape, st, BASE_Y, i * DT, 1.0, storm, DT);
            if (Double.isNaN(st.pos.x) || Double.isNaN(st.pos.y) || Double.isNaN(st.pos.z) || Double.isNaN(st.rot.w)) {
                anyNaN = true;
                break;
            }
            maxPitch = Math.max(maxPitch, Math.abs(Math.toDegrees(r.pitchRad())));
            maxRoll = Math.max(maxRoll, Math.abs(Math.toDegrees(r.rollRad())));
            maxSpd = Math.max(maxSpd, st.vel.length());
            sumSub += r.submergedFraction();
            if (i > 0) {
                double dy = r.yawRad() - prevYaw;
                while (dy > Math.PI) dy -= Math.PI * 2.0;
                while (dy < -Math.PI) dy += Math.PI * 2.0;
                yawAccum += Math.toDegrees(dy);
            }
            prevYaw = r.yawRad();
        }
        double drift = Math.hypot(st.pos.x, st.pos.z);
        double avgSub = sumSub / steps;
        boolean pass = !anyNaN && drift > 10.0 && maxPitch > 10.0 && maxRoll > 10.0
            && avgSub > 0.35 && avgSub < 0.80 && maxSpd < 16.0;
        System.out.printf(Locale.ROOT,
            "[%s] 4. Open Storm Waves (60s): drift=%.1fm avgSub=%.1f%% maxSpd=%.2fm/s maxP=%.1fdeg maxR=%.1fdeg dYaw=%+.1fdeg%n",
            pass ? "PASS" : "FAIL", drift, avgSub * 100.0, maxSpd, maxPitch, maxRoll, yawAccum);
        return pass;
    }

    private static boolean testStoneSinking(VoxelRigidBodyPhysics.BodyShape stone) {
        WaveField flat = new WaveField(SeaState.OFF);
        VoxelRigidBodyPhysics.BodyState st = new VoxelRigidBodyPhysics.BodyState(0.0, BASE_Y, 0.0);
        VoxelRigidBodyPhysics.StepStats last = null;
        for (int i = 0; i < 30 * 5; i++) {
            last = VoxelRigidBodyPhysics.step(stone, st, BASE_Y, i * DT, 1.0, flat, DT);
        }
        double sunkDist = BASE_Y - st.pos.y;
        boolean pass = last != null && sunkDist > 10.0 && last.submergedFraction() > 0.99 && st.vel.y < -1.0;
        System.out.printf(Locale.ROOT,
            "[%s] 5. Stone Prism Sink Test (rho=2.4): sunk=%.1fm vy=%.2fm/s sub=%.1f%%%n",
            pass ? "PASS" : "FAIL", sunkDist, st.vel.y, last.submergedFraction() * 100.0);
        return pass;
    }

    private static boolean testRotationRoundtrip(VoxelRigidBodyPhysics.BodyShape shape) {
        Quaterniond q = new Quaterniond().rotationYXZ(1.15, 0.48, -0.72);
        Vector3d euler = q.getEulerAnglesYXZ(new Vector3d());
        Rotation3f hytaleRot = new Rotation3f((float) euler.x, (float) euler.y, (float) euler.z);
        Quaterniond qBack = hytaleRot.getQuaternion(new Quaterniond());

        double maxErr = 0.0;
        for (VoxelRigidBodyPhysics.VoxelCell c : shape.voxels) {
            Vector3d p1 = q.transform(new Vector3d(c.lx(), c.ly(), c.lz()));
            Vector3d p2 = qBack.transform(new Vector3d(c.lx(), c.ly(), c.lz()));
            maxErr = Math.max(maxErr, p1.distance(p2));
        }
        boolean pass = maxErr < 1e-4;
        System.out.printf(Locale.ROOT,
            "[%s] 6. Rotation3f YXZ Zero-Seam Roundtrip (36 voxels): maxVoxelErr=%.7fm%n",
            pass ? "PASS" : "FAIL", maxErr);
        return pass;
    }

    private static boolean testBowlCalm(VoxelRigidBodyPhysics.BodyShape bowl) {
        WaveField flat = new WaveField(SeaState.OFF);
        VoxelRigidBodyPhysics.BodyState st = new VoxelRigidBodyPhysics.BodyState(0.0, BASE_Y + 2.0, 0.0);
        st.rot.rotationYXZ(0.2, Math.toRadians(18.0), Math.toRadians(22.0));
        VoxelRigidBodyPhysics.StepStats last = null;
        for (int i = 0; i < 30 * 20; i++) {
            last = VoxelRigidBodyPhysics.step(bowl, st, BASE_Y, i * DT, 1.0, flat, DT);
        }
        // Hollow bowl should settle completely upright (pitch/roll ~ 0) with low draft (< 45% submerged!)
        boolean pass = last != null && Math.abs(Math.toDegrees(last.pitchRad())) < 2.0
            && Math.abs(Math.toDegrees(last.rollRad())) < 2.0
            && last.submergedFraction() > 0.25 && last.submergedFraction() < 0.48;
        System.out.printf(Locale.ROOT,
            "[%s] 7. Hollow 5x3x7 Bowl Calm Self-Righting: comY=%.3f sub=%.1f%% pitch=%.2fdeg roll=%.2fdeg%n",
            pass ? "PASS" : "FAIL", st.pos.y, last.submergedFraction() * 100.0,
            Math.toDegrees(last.pitchRad()), Math.toDegrees(last.rollRad()));
        return pass;
    }

    private static boolean testBowlStorm(VoxelRigidBodyPhysics.BodyShape bowl) {
        WaveField storm = new WaveField(SeaState.MODERATE);
        double initWave = storm.sampleHeightOnly(0.0, 0.0, 0.0, 1.0);
        VoxelRigidBodyPhysics.BodyState st = new VoxelRigidBodyPhysics.BodyState(0.0, BASE_Y + initWave + 0.5, 0.0);
        double maxTiltDeg = 0.0, minUpY = 1.0;
        for (int i = 0; i < 30 * 60; i++) {
            VoxelRigidBodyPhysics.step(bowl, st, BASE_Y, i * DT, 1.0, storm, DT);
            Vector3d up = st.rot.transform(new Vector3d(0.0, 1.0, 0.0));
            minUpY = Math.min(minUpY, up.y);
            maxTiltDeg = Math.max(maxTiltDeg, Math.toDegrees(Math.acos(Math.clamp(up.y, -1.0, 1.0))));
        }
        double drift = Math.hypot(st.pos.x, st.pos.z);
        // Must NEVER capsize (minUpY > 0.5 -> tilt < 60 deg even in 5m storm waves!)
        boolean pass = minUpY > 0.55 && drift > 8.0 && !Double.isNaN(st.pos.y);
        System.out.printf(Locale.ROOT,
            "[%s] 8. Hollow 5x3x7 Bowl Storm Uprightness (60s): drift=%.1fm maxTilt=%.1fdeg minUpY=%.3f%n",
            pass ? "PASS" : "FAIL", drift, maxTiltDeg, minUpY);
        return pass;
    }

    private static boolean testSloopConnectivity(VoxelRigidBodyPhysics.BodyShape sloop) {
        java.util.List<VoxelRigidBodyPhysics.VoxelCell> vis = sloop.voxels.stream()
            .filter(VoxelRigidBodyPhysics.VoxelCell::visual).toList();
        boolean anyFence = vis.stream().anyMatch(c -> c.blockTypeKey().contains("Fence"));
        // BFS 6-neighbor face connectivity check: every single visual block must connect face-to-face!
        boolean[] seen = new boolean[vis.size()];
        java.util.ArrayDeque<Integer> q = new java.util.ArrayDeque<>();
        seen[0] = true;
        q.add(0);
        int reached = 0;
        while (!q.isEmpty()) {
            int cur = q.poll();
            reached++;
            var a = vis.get(cur);
            for (int j = 0; j < vis.size(); j++) {
                if (seen[j]) continue;
                var b = vis.get(j);
                double d = Math.abs(a.lx() - b.lx()) + Math.abs(a.ly() - b.ly()) + Math.abs(a.lz() - b.lz());
                if (d < 1.05) {
                    seen[j] = true;
                    q.add(j);
                }
            }
        }
        boolean pass = (reached == vis.size()) && !anyFence;
        System.out.printf(Locale.ROOT,
            "[%s] 9a. Pirate Sloop v2 Structural Integrity: %d/%d face-connected, fences=%s%n",
            pass ? "PASS" : "FAIL", reached, vis.size(), anyFence ? "YES (BAD)" : "NONE");
        return pass;
    }

    private static boolean testSloopCalm(VoxelRigidBodyPhysics.BodyShape sloop) {
        WaveField flat = new WaveField(SeaState.OFF);
        VoxelRigidBodyPhysics.BodyState st = new VoxelRigidBodyPhysics.BodyState(0.0, BASE_Y + 2.5, 0.0);
        st.rot.rotationYXZ(0.3, Math.toRadians(12.0), Math.toRadians(18.0));
        VoxelRigidBodyPhysics.StepStats last = null;
        for (int i = 0; i < 30 * 25; i++) {
            last = VoxelRigidBodyPhysics.step(sloop, st, BASE_Y, i * DT, 1.0, flat, DT);
        }
        Vector3d up = st.rot.transform(new Vector3d(0.0, 1.0, 0.0));
        double tiltDeg = Math.toDegrees(Math.acos(Math.clamp(up.y, -1.0, 1.0)));
        boolean pass = last != null && tiltDeg < 6.0 && !Double.isNaN(st.pos.y);
        int visCount = (int) sloop.voxels.stream().filter(VoxelRigidBodyPhysics.VoxelCell::visual).count();
        System.out.printf(Locale.ROOT,
            "[%s] 9. Pirate Sloop Calm Self-Righting (%d blocks): comY=%.3f sub=%.1f%% tilt=%.2fdeg%n",
            pass ? "PASS" : "FAIL", visCount, st.pos.y, last.submergedFraction() * 100.0, tiltDeg);
        return pass;
    }

    private static boolean testSloopStorm(VoxelRigidBodyPhysics.BodyShape sloop) {
        WaveField storm = new WaveField(SeaState.MODERATE);
        double initWave = storm.sampleHeightOnly(0.0, 0.0, 0.0, 1.0);
        VoxelRigidBodyPhysics.BodyState st = new VoxelRigidBodyPhysics.BodyState(0.0, BASE_Y + initWave + 0.5, 0.0);
        double maxTiltDeg = 0.0, minUpY = 1.0;
        long t0 = System.nanoTime();
        for (int i = 0; i < 30 * 60; i++) {
            VoxelRigidBodyPhysics.step(sloop, st, BASE_Y, i * DT, 1.0, storm, DT);
            Vector3d up = st.rot.transform(new Vector3d(0.0, 1.0, 0.0));
            minUpY = Math.min(minUpY, up.y);
            maxTiltDeg = Math.max(maxTiltDeg, Math.toDegrees(Math.acos(Math.clamp(up.y, -1.0, 1.0))));
        }
        double usPerTick = (System.nanoTime() - t0) / (1000.0 * 1800.0);
        double drift = Math.hypot(st.pos.x, st.pos.z);
        boolean pass = minUpY > 0.55 && drift > 8.0 && !Double.isNaN(st.pos.y);
        System.out.printf(Locale.ROOT,
            "[%s] 10. Pirate Sloop Storm Uprightness (60s): drift=%.1fm maxTilt=%.1fdeg minUpY=%.3f (%.1f us/tick)%n",
            pass ? "PASS" : "FAIL", drift, maxTiltDeg, minUpY, usPerTick);
        return pass;
    }

    private static boolean testSloopDrivingControls(VoxelRigidBodyPhysics.BodyShape sloop) {
        WaveField flat = new WaveField(SeaState.OFF);
        VoxelRigidBodyPhysics.BodyState st = new VoxelRigidBodyPhysics.BodyState(0.0, BASE_Y + 0.5, 0.0);
        // Settle 3s
        VoxelRigidBodyPhysics.DriveControl idle = new VoxelRigidBodyPhysics.DriveControl(0.0, 0.0, false, true);
        for (int i = 0; i < 30 * 3; i++) {
            VoxelRigidBodyPhysics.step(sloop, st, BASE_Y, i * DT, 1.0, flat, DT, idle);
        }
        double z0 = st.pos.z;

        // 1. Sail forward (W) for 5s -> should accelerate smoothly along +Z (bow)
        VoxelRigidBodyPhysics.DriveControl fwd = new VoxelRigidBodyPhysics.DriveControl(1.0, 0.0, false, true);
        for (int i = 0; i < 30 * 5; i++) {
            VoxelRigidBodyPhysics.step(sloop, st, BASE_Y, (90 + i) * DT, 1.0, flat, DT, fwd);
        }
        double fwdSpd = st.vel.z;
        double fwdDist = st.pos.z - z0;

        // 2. Steer RIGHT (D, steer=+1.0) while sailing for 2s -> bow (+Z) must turn toward -X (starboard/right)!
        VoxelRigidBodyPhysics.DriveControl turnR = new VoxelRigidBodyPhysics.DriveControl(1.0, 1.0, false, true);
        double minUpY = 1.0;
        for (int i = 0; i < 30 * 2; i++) {
            VoxelRigidBodyPhysics.step(sloop, st, BASE_Y, (240 + i) * DT, 1.0, flat, DT, turnR);
            Vector3d up = st.rot.transform(new Vector3d(0.0, 1.0, 0.0));
            minUpY = Math.min(minUpY, up.y);
        }
        Vector3d bowAfterR = st.rot.transform(new Vector3d(0.0, 0.0, 1.0));

        // 3. Steer LEFT (A, steer=-1.0) from fresh heading for 2s -> bow (+Z) must turn toward +X (port/left)!
        VoxelRigidBodyPhysics.BodyState stL = new VoxelRigidBodyPhysics.BodyState(0.0, BASE_Y + 0.5, 0.0);
        for (int i = 0; i < 30 * 3; i++) {
            VoxelRigidBodyPhysics.step(sloop, stL, BASE_Y, i * DT, 1.0, flat, DT, idle);
        }
        VoxelRigidBodyPhysics.DriveControl turnL = new VoxelRigidBodyPhysics.DriveControl(1.0, -1.0, false, true);
        for (int i = 0; i < 30 * 2; i++) {
            VoxelRigidBodyPhysics.step(sloop, stL, BASE_Y, (90 + i) * DT, 1.0, flat, DT, turnL);
        }
        Vector3d bowAfterL = stL.rot.transform(new Vector3d(0.0, 0.0, 1.0));

        // 4. Reverse (S, throttle=-1.0) from rest for 3s -> must move along -Z!
        VoxelRigidBodyPhysics.BodyState stRev = new VoxelRigidBodyPhysics.BodyState(0.0, BASE_Y + 0.5, 0.0);
        for (int i = 0; i < 30 * 3; i++) {
            VoxelRigidBodyPhysics.step(sloop, stRev, BASE_Y, i * DT, 1.0, flat, DT, idle);
        }
        VoxelRigidBodyPhysics.DriveControl rev = new VoxelRigidBodyPhysics.DriveControl(-1.0, 0.0, false, true);
        for (int i = 0; i < 30 * 3; i++) {
            VoxelRigidBodyPhysics.step(sloop, stRev, BASE_Y, (90 + i) * DT, 1.0, flat, DT, rev);
        }

        boolean pass = fwdSpd > 5.0 && fwdSpd < 13.0 && fwdDist > 15.0
            && bowAfterR.x < -0.55 // Turned cleanly RIGHT (-X starboard)
            && bowAfterL.x >  0.55 // Turned cleanly LEFT (+X port)
            && stRev.vel.z < -2.0  // Reversed cleanly (-Z)
            && minUpY > 0.80;
        System.out.printf(Locale.ROOT,
            "[%s] 11. Pirate Sloop WASD Driving Controls: fwdSpd=%.2fm/s (dist=%.1fm) turnR.x=%.2f turnL.x=%.2f revVz=%.2fm/s minUpY=%.3f%n",
            pass ? "PASS" : "FAIL", fwdSpd, fwdDist, bowAfterR.x, bowAfterL.x, stRev.vel.z, minUpY);
        return pass;
    }
}
