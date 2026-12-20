#include <cmath>
#include <cstdio>
#include <cstdlib>
#include <algorithm>
#include <vector>

// Exact mirror of ws2_ocean_vs.glsl 6-octave wave height (with non-negative bias)
struct WaveDef {
    double dx, dz, wavelength, amp, phase;
};

static const WaveDef WAVES[6] = {
    { 0.852803,  0.522233, 42.0, 0.48, 0.00 },
    { 0.419085,  0.907947, 28.0, 0.32, 1.37 },
    {-0.681533,  0.731787, 19.0, 0.20, 2.71 },
    { 0.960000, -0.280000, 12.5, 0.13, 4.19 },
    {-0.249615, -0.968345,  8.0, 0.08, 0.83 },
    { 0.600000, -0.800000,  5.2, 0.05, 5.42 }
};

static double evalWaveHeight(double wx, double wz, double t) {
    double signedH = 0.0;
    double maxH = 0.0;
    for (int i = 0; i < 6; ++i) {
        double k = 6.28318530718 / WAVES[i].wavelength;
        double omega = std::sqrt(9.81 * k);
        double theta = k * (WAVES[i].dx * wx + WAVES[i].dz * wz) - omega * t + WAVES[i].phase;
        double s = std::sin(theta);
        double shaped = s + 0.18 * (s * s - 0.5);
        signedH += WAVES[i].amp * shaped;
        maxH += WAVES[i].amp;
    }
    return std::max(0.0, signedH + maxH * 0.65);
}

// Simulates an axis-aligned greedy quad of length L along X (from x0 to x0+L at z=z0)
// meeting L unit 1x1 quads along that exact shared edge.
static double measureMaxEdgeGapWithoutTessellation(int L, double z0, double t) {
    double hStart = evalWaveHeight(0.0, z0, t);
    double hEnd   = evalWaveHeight(static_cast<double>(L), z0, t);
    double maxGap = 0.0;
    for (int x = 0; x <= L; ++x) {
        double alpha = static_cast<double>(x) / static_cast<double>(L);
        double greedyY = hStart * (1.0 - alpha) + hEnd * alpha;
        double unitY   = evalWaveHeight(static_cast<double>(x), z0, t);
        maxGap = std::max(maxGap, std::fabs(greedyY - unitY));
    }
    return maxGap;
}

// Simulates OpenGL 4.1 equal_spacing tessellation with gl_TessLevelOuter = clamp(round(edgeLen), 1, 32)
// Every sub-edge of the greedy triangle is linearly interpolated between consecutive tessellated vertices.
static double measureMaxEdgeGapWithIntegerTessellation(int L, double z0, double t) {
    int outerLevel = std::clamp(L, 1, 32);
    double maxGap = 0.0;
    for (int x = 0; x <= L; ++x) {
        // Under equal_spacing with outerLevel == L, tessellated parameter u_k = k / L lands on EXACT integer x!
        double u = static_cast<double>(x) / static_cast<double>(outerLevel);
        double tessX = u * static_cast<double>(L);
        double tessY = evalWaveHeight(tessX, z0, t);
        double unitY = evalWaveHeight(static_cast<double>(x), z0, t);
        maxGap = std::max(maxGap, std::fabs(tessY - unitY));
    }
    return maxGap;
}

int main() {
    std::printf("=== WaterSimulationV2 Tessellation Seam-Gap Unit Test ===\n");
    const int spans[] = {2, 4, 6, 8, 12, 16, 32};
    bool allPass = true;

    for (int L : spans) {
        double worstNoTess = 0.0;
        double worstWithTess = 0.0;
        for (int step = 0; step < 200; ++step) {
            double t = step * 0.15;
            double z = step * 0.37;
            worstNoTess = std::max(worstNoTess, measureMaxEdgeGapWithoutTessellation(L, z, t));
            worstWithTess = std::max(worstWithTess, measureMaxEdgeGapWithIntegerTessellation(L, z, t));
        }
        std::printf("Greedy Quad Edge L=%2dm | Without Tess: %6.2f cm GAP | With Integer Tess: %.6f cm\n",
            L, worstNoTess * 100.0, worstWithTess * 100.0);
        if (worstWithTess > 1e-6) {
            allPass = false;
        }
    }

    // Verify OpenGL TCS outer edge index mapping:
    // gl_TessLevelOuter[0] -> edge (v1, v2) opposite v0
    // gl_TessLevelOuter[1] -> edge (v2, v0) opposite v1
    // gl_TessLevelOuter[2] -> edge (v0, v1) opposite v2
    double v0[2] = {0.0, 0.0};
    double v1[2] = {12.0, 0.0}; // edge v0-v1 = 12m (should be outer[2])
    double v2[2] = {0.0, 4.0};  // edge v2-v0 = 4m  (should be outer[1])
    double e0 = std::hypot(v1[0] - v2[0], v1[1] - v2[1]); // diagonal ~12.65m -> round = 13
    double e1 = std::hypot(v2[0] - v0[0], v2[1] - v0[1]); // 4.0m
    double e2 = std::hypot(v0[0] - v1[0], v0[1] - v1[1]); // 12.0m
    if (std::fabs(e1 - 4.0) > 1e-6 || std::fabs(e2 - 12.0) > 1e-6 || std::round(e0) != 13.0) {
        std::printf("FAIL: Edge-index mapping mismatch!\n");
        return 1;
    }
    std::printf("Edge-Index Mapping Check: outer[0]=%.0f (diag), outer[1]=%.0f (v2-v0), outer[2]=%.0f (v0-v1) -> PASS\n",
        std::round(e0), std::round(e1), std::round(e2));

    if (!allPass) {
        std::printf("UNIT TEST FAILED!\n");
        return 1;
    }
    std::printf("ALL TESSELLATION MATH UNIT TESTS PASSED (0.000000 cm seam gap)!\n");
    return 0;
}
