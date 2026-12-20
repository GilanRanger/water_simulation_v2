package dev.watersim.v2.wave;

import javax.annotation.Nonnull;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Locale;

/**
 * Deterministic 3-Cascade 64x64 JONSWAP + Horvath Directional Spreading Tessendorf FFT ocean solver.
 * Bit-identical Mulberry32 PRNG seeds, JONSWAP spectrum (U10=17.5 m/s, Fetch=95 km, Swell=0.42, Wind=28 deg),
 * coprime patch sizes (L0=179m, L1=43m, L2=11m), and Unix-clock epoch sync matching opengl32_proxy.cpp &
 * ws2_ocean_vs.glsl so boats, players, items, and creatures float 1:1 on the exact rendered FFT waves!
 */
public final class WaveField {

    private static final int N = 64;
    private static final int LOG_N = 6;
    private static final int N2 = N * N;
    private static final int MASK = N - 1;
    private static final float[] PATCH_L = { 179.0f, 43.0f, 19.0f };

    private static final class Cascade {
        final float L;
        final float[] h0Re = new float[N2];
        final float[] h0Im = new float[N2];
        final float[] omega = new float[N2];
        final float[] kxNorm = new float[N2];
        final float[] kzNorm = new float[N2];
        final float[] yRe = new float[N2];
        final float[] yIm = new float[N2];
        final float[] xzRe = new float[N2];
        final float[] xzIm = new float[N2];
        // Cached spatial grid (Dx, Dy, Dz, dDx_dz) & (Sx, Sz, dDx_dx, dDz_dz)
        final float[] disp = new float[N2 * 4];
        final float[] grad = new float[N2 * 4];

        Cascade(float L) {
            this.L = L;
        }
    }

    private final int[] bitRev = new int[N];
    private final float[][] twCos = new float[LOG_N][N / 2];
    private final float[][] twSin = new float[LOG_N][N / 2];
    private final float[] tmpRe = new float[N];
    private final float[] tmpIm = new float[N];
    private final Cascade[] cascades = new Cascade[]{
        new Cascade(PATCH_L[0]),
        new Cascade(PATCH_L[1]),
        new Cascade(PATCH_L[2])
    };
    private final Object fftLock = new Object();
    private double lastEvalTime = -9999.0;

    private volatile SeaState seaState = SeaState.MODERATE;
    private volatile double timeScale = SeaState.MODERATE.speedScale;
    private volatile double seaLevelSurfaceY = -9999.0;
    private volatile double playerShoreNorm = 1.0;

    private final double epochUnixSeconds;

    public WaveField() {
        this(SeaState.MODERATE);
    }

    public WaveField(SeaState initialState) {
        this.epochUnixSeconds = System.currentTimeMillis() * 0.001;
        initFftTables();
        buildJonswapSpectra(17.5f, 95.0f, 0.42f, 28.0f);
        setSeaState(initialState);
    }

    private void initFftTables() {
        for (int i = 0; i < N; i++) {
            int r = 0, x = i;
            for (int b = 0; b < LOG_N; b++) {
                r = (r << 1) | (x & 1);
                x >>= 1;
            }
            bitRev[i] = r;
        }
        for (int s = 0; s < LOG_N; s++) {
            int m = 1 << (s + 1);
            int half = m >> 1;
            double angStep = (2.0 * Math.PI) / m;
            for (int j = 0; j < half; j++) {
                twCos[s][j] = (float) Math.cos(j * angStep);
                twSin[s][j] = (float) Math.sin(j * angStep);
            }
        }
    }

    private void buildJonswapSpectra(float windSpeed, float fetchKm, float swellAlign, float windDeg) {
        final double PI = Math.PI;
        final double g = 9.81;
        final double U10 = Math.max(2.0, windSpeed);
        final double F = Math.max(5000.0, fetchKm * 1000.0);
        final double windRad = windDeg * PI / 180.0;

        final double alpha = 0.076 * Math.pow((U10 * U10) / (g * F), 0.22);
        final double omegaP = 22.0 * Math.pow((g * g) / (U10 * F), 1.0 / 3.0);
        final double gamma = 3.3;

        final double kCut01 = (2.0 * PI) / Math.max(8.0, PATCH_L[1] * 0.72);
        final double kCut12 = (2.0 * PI) / Math.max(2.0, PATCH_L[2] * 0.62);
        final double[] kMins = { 0.0001, kCut01, kCut12 };
        final double[] kMaxs = { kCut01, kCut12, (2.0 * PI) / 0.35 };
        final int half = N >> 1;

        for (int cIdx = 0; cIdx < 3; cIdx++) {
            Cascade c = cascades[cIdx];
            double dk = (2.0 * PI) / c.L;

            // Exact Mulberry32 PRNG matching opengl32_proxy.cpp & water_studio.html
            int seed = 0x9E3779B9 ^ (cIdx * 0x85EBCA6B);
            float[] gaussRe = new float[N2];
            float[] gaussIm = new float[N2];
            for (int i = 0; i < N2; i++) {
                seed += 0x6D2B79F5;
                int t1 = (seed ^ (seed >>> 15)) * (1 | seed);
                t1 = (t1 + ((t1 ^ (t1 >>> 7)) * (61 | t1))) ^ t1;
                double u1 = Math.max(1e-7, Integer.toUnsignedLong(t1 ^ (t1 >>> 14)) / 4294967296.0);

                seed += 0x6D2B79F5;
                int t2 = (seed ^ (seed >>> 15)) * (1 | seed);
                t2 = (t2 + ((t2 ^ (t2 >>> 7)) * (61 | t2))) ^ t2;
                double u2 = Integer.toUnsignedLong(t2 ^ (t2 >>> 14)) / 4294967296.0;

                double r = Math.sqrt(-2.0 * Math.log(u1));
                gaussRe[i] = (float) (r * Math.cos(2.0 * PI * u2));
                gaussIm[i] = (float) (r * Math.sin(2.0 * PI * u2));
            }

            for (int iz = 0; iz < N; iz++) {
                int nz = (iz < half) ? iz : (iz - N);
                double kz = nz * dk;
                for (int ix = 0; ix < N; ix++) {
                    int nx = (ix < half) ? ix : (ix - N);
                    double kx = nx * dk;
                    int id = iz * N + ix;
                    double k = Math.hypot(kx, kz);

                    if (k < kMins[cIdx] || k >= kMaxs[cIdx] || k < 1e-5) {
                        c.h0Re[id] = 0.0f; c.h0Im[id] = 0.0f;
                        c.omega[id] = 0.0f; c.kxNorm[id] = 0.0f; c.kzNorm[id] = 0.0f;
                        continue;
                    }

                    double w = Math.sqrt(g * k);
                    double dwdK = g / (2.0 * w);
                    c.omega[id] = (float) w;
                    c.kxNorm[id] = (float) (kx / k);
                    c.kzNorm[id] = (float) (kz / k);

                    double wRatio = omegaP / w;
                    double pm = (alpha * g * g) / Math.pow(w, 5.0) * Math.exp(-1.25 * Math.pow(wRatio, 4.0));
                    double sigma = (w <= omegaP) ? 0.07 : 0.09;
                    double diff = w - omegaP;
                    double r = Math.exp(-(diff * diff) / (2.0 * sigma * sigma * omegaP * omegaP));
                    double S = pm * Math.pow(gamma, r);

                    double dTheta = Math.atan2(kz, kx) - windRad;
                    while (dTheta > PI) dTheta -= 2.0 * PI;
                    while (dTheta < -PI) dTheta += 2.0 * PI;

                    double cosHalf = Math.cos(0.5 * dTheta);
                    double spreadExp = Math.min(28.0, 2.5 + 14.0 * Math.pow(Math.min(wRatio, 1.5), 1.3) * (0.45 + 1.65 * swellAlign));
                    double normD = Math.sqrt(spreadExp / PI) * 0.56 + 0.16;
                    double D = normD * Math.pow(Math.max(0.0, cosHalf), 2.0 * spreadExp);
                    double backAng = (dTheta > 0.0) ? (dTheta - PI) : (dTheta + PI);
                    double cosBack = Math.cos(0.5 * backAng);
                    D += 0.045 * normD * Math.pow(Math.max(0.0, cosBack), 2.0 * Math.min(spreadExp, 6.0));

                    double damp = Math.exp(-k * k * 0.0025);
                    double spec = Math.max(0.0, S * D * damp * (dwdK / k) * dk * dk);
                    double amp = Math.sqrt(2.0 * spec) * 0.70710678;

                    c.h0Re[id] = (float) (gaussRe[id] * amp);
                    c.h0Im[id] = (float) (gaussIm[id] * amp);
                }
            }
        }
    }

    private void ifft1D(float[] re, float[] im, int stride, int offset) {
        for (int i = 0; i < N; i++) {
            int src = offset + bitRev[i] * stride;
            tmpRe[i] = re[src];
            tmpIm[i] = im[src];
        }
        for (int s = 0; s < LOG_N; s++) {
            int m = 1 << (s + 1);
            int half = m >> 1;
            float[] cArr = twCos[s];
            float[] sArr = twSin[s];
            for (int k = 0; k < N; k += m) {
                for (int j = 0; j < half; j++) {
                    int i1 = k + j, i2 = i1 + half;
                    float wr = cArr[j], wi = sArr[j];
                    float tr = wr * tmpRe[i2] - wi * tmpIm[i2];
                    float ti = wr * tmpIm[i2] + wi * tmpRe[i2];
                    tmpRe[i2] = tmpRe[i1] - tr; tmpIm[i2] = tmpIm[i1] - ti;
                    tmpRe[i1] += tr;            tmpIm[i1] += ti;
                }
            }
        }
        for (int i = 0; i < N; i++) {
            int dst = offset + i * stride;
            re[dst] = tmpRe[i];
            im[dst] = tmpIm[i];
        }
    }

    private void ifft2D(float[] re, float[] im) {
        for (int z = 0; z < N; z++) ifft1D(re, im, 1, z * N);
        for (int x = 0; x < N; x++) ifft1D(re, im, N, x);
    }

    private void ensureFftEvaluated(double scaledTime) {
        if (Math.abs(scaledTime - lastEvalTime) < 0.004) return;
        synchronized (fftLock) {
            if (Math.abs(scaledTime - lastEvalTime) < 0.004) return;
            for (int cIdx = 0; cIdx < 3; cIdx++) {
                Cascade c = cascades[cIdx];
                for (int iz = 0; iz < N; iz++) {
                    int izNeg = (N - iz) & MASK;
                    int row = iz * N, rowNeg = izNeg * N;
                    for (int ix = 0; ix < N; ix++) {
                        int ixNeg = (N - ix) & MASK;
                        int id = row + ix, idNeg = rowNeg + ixNeg;
                        float w = c.omega[id];
                        if (w == 0.0f) {
                            c.yRe[id] = 0.0f; c.yIm[id] = 0.0f;
                            c.xzRe[id] = 0.0f; c.xzIm[id] = 0.0f;
                            continue;
                        }
                        double wt = w * scaledTime;
                        float cs = (float) Math.cos(wt);
                        float sn = (float) Math.sin(wt);
                        float a1 = c.h0Re[id], b1 = c.h0Im[id];
                        float a2 = c.h0Re[idNeg], b2 = c.h0Im[idNeg];

                        float hr = (a1 + a2) * cs - (b1 + b2) * sn;
                        float hi = (a1 - a2) * sn + (b1 - b2) * cs;
                        c.yRe[id] = hr; c.yIm[id] = hi;

                        float nx = c.kxNorm[id], nz = c.kzNorm[id];
                        c.xzRe[id] = -nx * hi - nz * hr;
                        c.xzIm[id] =  nx * hr - nz * hi;
                    }
                }
                ifft2D(c.yRe, c.yIm);
                ifft2D(c.xzRe, c.xzIm);

                float inv2dx = N / (2.0f * c.L);
                for (int iz = 0; iz < N; iz++) {
                    int zp = ((iz + 1) & MASK) * N;
                    int zm = ((iz - 1) & MASK) * N;
                    int row = iz * N;
                    for (int ix = 0; ix < N; ix++) {
                        int xp = (ix + 1) & MASK;
                        int xm = (ix - 1) & MASK;
                        int id = row + ix;
                        int o = id * 4;

                        c.disp[o]     = c.xzRe[id];
                        c.disp[o + 1] = c.yRe[id];
                        c.disp[o + 2] = c.xzIm[id];
                        c.disp[o + 3] = (c.xzRe[zp + ix] - c.xzRe[zm + ix]) * inv2dx;

                        c.grad[o]     = (c.yRe[row + xp]  - c.yRe[row + xm])  * inv2dx;
                        c.grad[o + 1] = (c.yRe[zp + ix]   - c.yRe[zm + ix])   * inv2dx;
                        c.grad[o + 2] = (c.xzRe[row + xp] - c.xzRe[row + xm]) * inv2dx;
                        c.grad[o + 3] = (c.xzIm[zp + ix]  - c.xzIm[zm + ix])  * inv2dx;
                    }
                }
            }
            lastEvalTime = scaledTime;
        }
    }

    private static void sampleBilinear(float[] tex, double worldX, double worldZ, float L, double[] out4) {
        // Match OpenGL GL_REPEAT bilinear texture sampling (texel center at (i + 0.5) / N)
        double u = (worldX / L) * N - 0.5;
        double v = (worldZ / L) * N - 0.5;
        int x0 = (int) Math.floor(u);
        int z0 = (int) Math.floor(v);
        double fx = u - x0;
        double fz = v - z0;
        int ix0 = x0 & MASK, ix1 = (x0 + 1) & MASK;
        int iz0 = z0 & MASK, iz1 = (z0 + 1) & MASK;

        int o00 = (iz0 * N + ix0) * 4;
        int o10 = (iz0 * N + ix1) * 4;
        int o01 = (iz1 * N + ix0) * 4;
        int o11 = (iz1 * N + ix1) * 4;

        double w00 = (1.0 - fx) * (1.0 - fz);
        double w10 = fx * (1.0 - fz);
        double w01 = (1.0 - fx) * fz;
        double w11 = fx * fz;

        for (int c = 0; c < 4; c++) {
            out4[c] = tex[o00 + c] * w00 + tex[o10 + c] * w10 + tex[o01 + c] * w01 + tex[o11 + c] * w11;
        }
    }

    public void setSeaState(@Nonnull SeaState newState) {
        this.seaState = newState;
        this.timeScale = newState.speedScale;
        writeLiveClientStateFile();
    }

    public void setSeaLevelSurfaceY(double surfaceY) {
        if (Math.abs(surfaceY - this.seaLevelSurfaceY) > 0.05) {
            this.seaLevelSurfaceY = surfaceY;
            writeLiveClientStateFile();
        }
    }

    public void setPlayerShoreNorm(double shoreNorm) {
        double clamped = Math.clamp(shoreNorm, 0.0, 1.0);
        if (Math.abs(clamped - this.playerShoreNorm) > 0.02) {
            this.playerShoreNorm = clamped;
            writeLiveClientStateFile();
        }
    }

    public double getSeaLevelSurfaceY() {
        return this.seaLevelSurfaceY;
    }

    private void writeLiveClientStateFile() {
        try {
            String appData = System.getenv("APPDATA");
            if (appData == null || appData.isBlank()) return;
            Path hytaleDir = Path.of(appData, "Hytale");
            if (!Files.exists(hytaleDir)) return;
            Path stateFile = hytaleDir.resolve("ws2_live_state.txt");
            SeaState state = this.seaState;
            String content = String.format(
                Locale.ROOT,
                "%.4f %.4f %.4f %.3f %.3f %.4f %s%n",
                state.amplitudeScale,
                state.steepnessScale,
                state.speedScale,
                this.seaLevelSurfaceY,
                this.epochUnixSeconds,
                this.playerShoreNorm,
                state.name()
            );
            Files.writeString(
                stateFile,
                content,
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.TRUNCATE_EXISTING
            );
        } catch (Throwable ignored) {
        }
    }

    @Nonnull
    public SeaState getSeaState() {
        return seaState;
    }

    public double getSimulationTimeSeconds() {
        return (System.currentTimeMillis() * 0.001) - epochUnixSeconds;
    }

    public double getMaxAmplitude() {
        if (seaState == SeaState.OFF) return 0.0;
        return 4.5 * seaState.amplitudeScale;
    }

    private static double smoothstep(double edge0, double edge1, double x) {
        double t = Math.clamp((x - edge0) / (edge1 - edge0), 0.0, 1.0);
        return t * t * (3.0 - 2.0 * t);
    }

    @Nonnull
    public WaveSample sampleAtWorld(double worldX, double worldZ, double timeSeconds) {
        return sampleAtWorld(worldX, worldZ, timeSeconds, 1.0);
    }

    /**
     * Samples the exact 3-Cascade JONSWAP Tessendorf FFT ocean at world (worldX, worldZ),
     * inverting horizontal displacement (2 fixed-point iterations) and matching ws2_ocean_vs.glsl 1:1.
     */
    @Nonnull
    public WaveSample sampleAtWorld(double worldX, double worldZ, double timeSeconds, double shoreNorm) {
        SeaState state = this.seaState;
        if (state == SeaState.OFF) {
            return WaveSample.FLAT;
        }

        double macroShoal = Math.pow(smoothstep(0.015625, 1.0, shoreNorm), 1.35);
        double midShoal   = Math.pow(smoothstep(0.011, 0.65, shoreNorm), 1.15);
        double chopShoal  = smoothstep(0.00625, 0.34375, shoreNorm);
        double pinchShoal = smoothstep(0.0234, 0.72, shoreNorm);
        double shorePin   = smoothstep(0.0075, 0.03, shoreNorm);

        if (shorePin <= 0.001) {
            return WaveSample.FLAT;
        }

        double t = timeSeconds * state.speedScale;
        ensureFftEvaluated(t);

        double ampScale = state.amplitudeScale;
        double lam = state.steepnessScale * ampScale * pinchShoal;
        double w0 = macroShoal;
        double w1 = midShoal;
        double w2 = chopShoal * 1.20;

        double[] d0 = new double[4], d1 = new double[4], d2 = new double[4];
        double[] g0 = new double[4], g1 = new double[4], g2 = new double[4];

        // 2-iteration fixed-point inversion for horizontal choppy displacement
        double u = worldX;
        double v = worldZ;
        for (int iter = 0; iter < 2; iter++) {
            sampleBilinear(cascades[0].disp, u, v, PATCH_L[0], d0);
            sampleBilinear(cascades[1].disp, u, v, PATCH_L[1], d1);
            sampleBilinear(cascades[2].disp, u, v, PATCH_L[2], d2);
            double dx = (d0[0] * w0 + d1[0] * w1 + d2[0] * w2) * lam * shorePin;
            double dz = (d0[2] * w0 + d1[2] * w1 + d2[2] * w2) * lam * shorePin;
            u = worldX - dx;
            v = worldZ - dz;
        }

        sampleBilinear(cascades[0].disp, u, v, PATCH_L[0], d0);
        sampleBilinear(cascades[1].disp, u, v, PATCH_L[1], d1);
        sampleBilinear(cascades[2].disp, u, v, PATCH_L[2], d2);
        sampleBilinear(cascades[0].grad, u, v, PATCH_L[0], g0);
        sampleBilinear(cascades[1].grad, u, v, PATCH_L[1], g1);
        sampleBilinear(cascades[2].grad, u, v, PATCH_L[2], g2);

        double dispX = (d0[0] * w0 + d1[0] * w1 + d2[0] * w2) * lam * shorePin;
        double dispZ = (d0[2] * w0 + d1[2] * w1 + d2[2] * w2) * lam * shorePin;
        double totalY = (d0[1] * w0 + d1[1] * w1 + d2[1] * w2) * ampScale;
        double baseLift = (6.20 * w0 + 1.85 * w1 + 0.60 * w2) * ampScale;
        double liftedY = totalY + baseLift;
        double sfK = 0.35 * macroShoal;
        double smoothY = (sfK > 0.001) ? (0.5 * (liftedY + Math.sqrt(liftedY * liftedY + sfK * sfK))) : Math.max(0.0, liftedY);
        double heightOffset = smoothY * shorePin;

        double Sx = (g0[0] * w0 + g1[0] * w1 + g2[0] * w2) * ampScale * shorePin;
        double Sz = (g0[1] * w0 + g1[1] * w1 + g2[1] * w2) * ampScale * shorePin;
        double jxx = 1.0 + lam * (g0[2] * w0 + g1[2] * w1 + g2[2] * w2) * shorePin;
        double jzz = 1.0 + lam * (g0[3] * w0 + g1[3] * w1 + g2[3] * w2) * shorePin;
        double jxz =       lam * (d0[3] * w0 + d1[3] * w1 + d2[3] * w2) * shorePin;

        double jDet = jxx * jzz - jxz * jxz;
        double foam = Math.clamp((0.24 + 0.48 - jDet) * 2.1, 0.0, 1.0);

        // Normal = normalize(cross(B, T))
        double tx = Math.max(0.15, jxx), ty = Sx, tz = jxz;
        double bx = jxz, by = Sz, bz = Math.max(0.15, jzz);
        double nx = by * tz - bz * ty;
        double ny = bz * tx - bx * tz;
        double nz = bx * ty - by * tx;
        double nLen = Math.sqrt(nx * nx + ny * ny + nz * nz);
        if (nLen > 1e-6) {
            nx /= nLen; ny /= nLen; nz /= nLen;
        } else {
            nx = 0.0; ny = 1.0; nz = 0.0;
        }

        return new WaveSample(
            heightOffset, dispX, dispZ,
            nx, ny, nz,
            0.0, 0.0, 0.0,
            jDet, foam
        );
    }

    public double sampleHeightOnly(double worldX, double worldZ, double timeSeconds) {
        return sampleHeightOnly(worldX, worldZ, timeSeconds, 1.0);
    }

    public double sampleHeightOnly(double worldX, double worldZ, double timeSeconds, double shoreNorm) {
        return sampleAtWorld(worldX, worldZ, timeSeconds, shoreNorm).heightOffset();
    }
}
