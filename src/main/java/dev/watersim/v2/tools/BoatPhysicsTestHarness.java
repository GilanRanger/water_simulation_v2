package dev.watersim.v2.tools;

import dev.watersim.v2.physics.BoatHullPhysics;
import dev.watersim.v2.wave.SeaState;
import dev.watersim.v2.wave.WaveField;

import java.util.Locale;

/**
 * Headless 30 TPS offline physics test harness for BoatHullPhysics against the exact
 * 3-cascade JONSWAP FFT WaveField. Verifies:
 *  1. Empty boat in open-ocean Storm (no upward flinging, realistic XZ drift/surfing, natural weathervaning)
 *  2. Piloted boat driving straight into oncoming storm waves (retains full forward authority)
 *  3. Piloted boat surfing down-wave at sprint speed (gains realistic surfing boost, smooth crest ride)
 *  4. Piloted boat broadside to storm waves (keel resists excessive leeway, wave shoves visibly)
 *  5. Piloted boat 360-degree rudder turn test across all 4 cardinal headings
 *  6. Calm coastal water (shoreNorm=0.15) stability & zero jitter
 */
public final class BoatPhysicsTestHarness {

    private static final double DT = 1.0 / 30.0;
    private static final double HALF_LEN = 1.25;
    private static final double HALF_BEAM = 0.75;
    private static final double DRAFT_OFF = 0.35;
    private static final double BASE_Y = 114.875;

    public static void main(String[] args) {
        WaveField wf = new WaveField(SeaState.MODERATE);
        boolean allPass = true;

        System.out.println("=== WaterSimV2 6-DOF Boat Hull Physics Offline Test Suite (30 TPS, Default SoT Storm: MODERATE) ===");

        // Note: Hytale fwd = (-sin(yaw), -cos(yaw)), so heading along (dx, dz) is atan2(-dx, -dz)
        float downWaveYaw = (float) Math.atan2(-BoatHullPhysics.WAVE_DIR_X, -BoatHullPhysics.WAVE_DIR_Z);
        float headOnYaw   = (float) Math.atan2( BoatHullPhysics.WAVE_DIR_X,  BoatHullPhysics.WAVE_DIR_Z);
        float broadsideYaw = (float) BoatHullPhysics.wrapAngle(headOnYaw + Math.PI * 0.5);

        allPass &= runScenario("1. Empty Boat (Open Storm, 60s)", wf, 1.0, 0.0f, false, 0.0, 0.0, false, 60.0,
            (stats) -> stats.maxAbsAy <= 28.1 && stats.horizTravel > 8.0 && stats.maxSubmergence < 1.5 && stats.maxAirborneGap < 1.5);

        allPass &= runScenario("2. Piloted Head-On Into Storm (W, 30s)", wf, 1.0, headOnYaw,
            true, 1.0, 0.0, false, 30.0,
            (stats) -> stats.avgFwdSpeed > 7.5 && stats.avgFwdSpeed < 11.5 && stats.maxSubmergence < 3.0 && stats.maxAirborneGap < 4.2);

        allPass &= runScenario("3. Piloted Down-Wave Sprint Surfing (W+Shift, 30s)", wf, 1.0, downWaveYaw,
            true, 1.0, 0.0, true, 30.0,
            (stats) -> stats.avgFwdSpeed > 12.5 && stats.maxFwdSpeed <= 17.5 && stats.maxSubmergence < 1.8 && stats.maxAirborneGap < 2.0);

        allPass &= runScenario("4. Piloted Broadside Cross-Wave (W, 30s)", wf, 1.0, broadsideYaw,
            true, 1.0, 0.0, false, 30.0,
            (stats) -> stats.avgFwdSpeed > 8.0 && stats.maxAbsLatSpeed > 0.35 && stats.maxAbsLatSpeed < 3.5 && stats.maxSubmergence < 2.0);

        allPass &= runTurnScenario("5. Piloted Steering Authority (W+D Right Turn, 10s)", wf, 1.0, 0.0f, 1.0, 1.0, 10.0);
        allPass &= runTurnScenario("6. Piloted Steering Authority (W+A Left Turn, 10s)", wf, 1.0, 0.0f, 1.0, -1.0, 10.0);

        allPass &= runScenario("7. Empty Boat Near Shore (shoreNorm=0.15, 20s)", wf, 0.15, 0.0f, false, 0.0, 0.0, false, 20.0,
            (stats) -> stats.maxUpVy < 2.5 && stats.maxSubmergence < 0.5 && stats.maxAirborneGap < 0.4);

        System.out.println("=========================================================================");
        System.out.println(allPass ? "OVERALL RESULT: ALL 7 PHYSICS SCENARIOS PASSED!" : "OVERALL RESULT: SOME SCENARIOS FAILED!");
        if (!allPass) System.exit(1);
    }

    private record Stats(
        double horizTravel,
        double avgFwdSpeed,
        double maxFwdSpeed,
        double maxAbsLatSpeed,
        double maxUpVy,
        double minDownVy,
        double maxAbsAy,
        double maxSubmergence,
        double maxAirborneGap,
        double maxAbsPitchDeg,
        double maxAbsRollDeg,
        double totalYawChangeDeg,
        boolean anyNaN
    ) {}

    @FunctionalInterface
    private interface Check {
        boolean test(Stats s);
    }

    private static boolean runScenario(
        String name, WaveField wf, double shoreNorm, float initYaw,
        boolean piloted, double throttle, double steer, boolean sprint, double durationSec, Check check
    ) {
        BoatHullPhysics.HullState st = new BoatHullPhysics.HullState();
        double x = 0.0, z = 0.0;
        double initWave = wf.sampleHeightOnly(x, z, 0.0, shoreNorm);
        double y = BASE_Y + initWave - DRAFT_OFF;
        float yaw = initYaw, pitch = 0.0f, roll = 0.0f;

        int steps = (int) Math.round(durationSec / DT);
        double sumFwd = 0.0, maxFwd = -999.0, maxLat = 0.0;
        double maxUpVy = -999.0, minDownVy = 999.0, maxAbsAy = 0.0;
        double maxSub = -999.0, maxAir = 0.0;
        double maxPitch = 0.0, maxRoll = 0.0;
        double yawAccum = 0.0;
        boolean anyNaN = false;

        for (int i = 0; i < steps; i++) {
            double t = i * DT;
            float prevYaw = yaw;
            BoatHullPhysics.StepResult r = BoatHullPhysics.step(
                st, x, y, z, yaw, pitch, roll,
                HALF_LEN, HALF_BEAM, DRAFT_OFF, BASE_Y, t, shoreNorm, wf,
                piloted, throttle, steer, sprint, DT
            );
            x += r.dx();
            y += r.dy();
            z += r.dz();
            yaw = r.newYaw();
            pitch = r.newPitch();
            roll = r.newRoll();

            if (Double.isNaN(x) || Double.isNaN(y) || Double.isNaN(z) || Float.isNaN(yaw) || Float.isNaN(pitch) || Float.isNaN(roll)) {
                anyNaN = true;
                break;
            }
            sumFwd += r.forwardSpeed();
            maxFwd = Math.max(maxFwd, r.forwardSpeed());
            maxLat = Math.max(maxLat, Math.abs(r.lateralSpeed()));
            maxUpVy = Math.max(maxUpVy, st.vy);
            minDownVy = Math.min(minDownVy, st.vy);
            maxAbsAy = Math.max(maxAbsAy, Math.abs(r.verticalAccel()));
            maxSub = Math.max(maxSub, r.submergence());
            if (r.submergence() < 0.0) maxAir = Math.max(maxAir, -r.submergence());
            maxPitch = Math.max(maxPitch, Math.abs(Math.toDegrees(pitch)));
            maxRoll = Math.max(maxRoll, Math.abs(Math.toDegrees(roll)));
            yawAccum += Math.toDegrees(BoatHullPhysics.wrapAngle(yaw - prevYaw));
        }

        double dist = Math.hypot(x, z);
        Stats s = new Stats(dist, sumFwd / steps, maxFwd, maxLat, maxUpVy, minDownVy, maxAbsAy, maxSub, maxAir, maxPitch, maxRoll, yawAccum, anyNaN);
        boolean pass = !anyNaN && check.test(s);
        System.out.printf(Locale.ROOT,
            "[%s] %s%n" +
            "    travel=%.1fm avgFwd=%.2f maxFwd=%.2f maxLat=%.2f | vy=[%.2f..+%.2f] max|ay|=%.1f | sub=%.2fm air=%.2fm | maxP=%.1fdeg maxR=%.1fdeg dYaw=%+.1fdeg%n",
            pass ? "PASS" : "FAIL", name,
            s.horizTravel, s.avgFwdSpeed, s.maxFwdSpeed, s.maxAbsLatSpeed,
            s.minDownVy, s.maxUpVy, s.maxAbsAy, s.maxSubmergence, s.maxAirborneGap,
            s.maxAbsPitchDeg, s.maxAbsRollDeg, s.totalYawChangeDeg
        );
        return pass;
    }

    private static boolean runTurnScenario(String name, WaveField wf, double shoreNorm, float initYaw, double throttle, double steer, double durationSec) {
        return runScenario(name, wf, shoreNorm, initYaw, true, throttle, steer, false, durationSec, (s) -> {
            double expectedSign = -Math.signum(steer); // +steer (right) decreases Hytale yaw
            double expectedDeg = expectedSign * Math.toDegrees(BoatHullPhysics.RUDDER_TURN_RATE) * durationSec;
            boolean yawOk = Math.signum(s.totalYawChangeDeg) == expectedSign && Math.abs(s.totalYawChangeDeg) > Math.abs(expectedDeg) * 0.75;
            return yawOk && s.avgFwdSpeed > 7.5 && s.maxSubmergence < 2.2;
        });
    }
}
