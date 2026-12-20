package dev.watersim.v2.tools;

import dev.watersim.v2.wave.SeaState;
import dev.watersim.v2.wave.WaveField;
import dev.watersim.v2.wave.WaveSample;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Locale;

/**
 * Standalone verification, visual preview renderer, and CPU micro-benchmark for Phase 1.
 * Runs directly on the JVM without requiring a live game client so we can visually inspect
 * the Gerstner wave heightfield, SSS glow, Jacobian whitecap foam, and 4-point boat physics.
 */
public final class WavePreviewTool {

    public static void main(String[] args) throws Exception {
        String outPath = args.length > 0 ? args[0] : "target/phase1_wave_preview.png";

        // 1. Render a 2x2 visual preview of CALM, MODERATE, CHOPPY, STORM (height + SSS + Jacobian foam)
        SeaState[] states = {SeaState.CALM, SeaState.MODERATE, SeaState.CHOPPY, SeaState.STORM};
        int panelW = 320;
        int panelH = 220;
        int pad = 16;
        int headerH = 26;
        int imgW = pad * 3 + panelW * 2;
        int imgH = pad * 3 + (panelH + headerH) * 2;

        BufferedImage img = new BufferedImage(imgW, imgH, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        g.setColor(new Color(14, 22, 34));
        g.fillRect(0, 0, imgW, imgH);
        g.setFont(new Font("Consolas", Font.BOLD, 13));

        double previewTime = 12.5;
        // Normalized sun direction (low golden-hour sun for dramatic SSS!)
        double sunX = 0.72, sunY = 0.34, sunZ = 0.60;

        for (int idx = 0; idx < states.length; idx++) {
            SeaState st = states[idx];
            WaveField field = new WaveField(st);

            int col = idx % 2;
            int row = idx / 2;
            int ox = pad + col * (panelW + pad);
            int oy = pad + row * (panelH + headerH + pad);

            double minH = Double.POSITIVE_INFINITY;
            double maxH = Double.NEGATIVE_INFINITY;
            int foamPixels = 0;

            for (int py = 0; py < panelH; py++) {
                double wz = py * 0.35; // 112m x 77m ocean patch
                for (int px = 0; px < panelW; px++) {
                    double wx = px * 0.35;
                    WaveSample s = field.sampleAtWorld(wx, wz, previewTime);
                    minH = Math.min(minH, s.heightOffset());
                    maxH = Math.max(maxH, s.heightOffset());
                    if (s.foamFactor() > 0.2) foamPixels++;

                    // Stylized Sea of Thieves-like shading preview
                    double hNorm = Math.clamp((s.heightOffset() + 2.2) / 4.4, 0.0, 1.0);
                    double ndotl = Math.max(0.0, s.normalX() * sunX + s.normalY() * sunY + s.normalZ() * sunZ);

                    // Deep navy trough -> rich teal -> bright emerald crest
                    double r = 7 + hNorm * 14 + ndotl * 12;
                    double gr = 28 + hNorm * 95 + ndotl * 35;
                    double b = 58 + hNorm * 90 + ndotl * 32;

                    // Fake backlit Subsurface Scattering on thin elevated crests
                    double sss = Math.pow(Math.max(0.0, hNorm), 2.4) * Math.max(0.0, 0.4 + 0.6 * ndotl);
                    r += sss * 18;
                    gr += sss * 135;
                    b += sss * 105;

                    // Jacobian crest foam blend
                    double foam = s.foamFactor();
                    r = r * (1.0 - foam) + 242 * foam;
                    gr = gr * (1.0 - foam) + 250 * foam;
                    b = b * (1.0 - foam) + 255 * foam;

                    int rgb = (clampByte(r) << 16) | (clampByte(gr) << 8) | clampByte(b);
                    img.setRGB(ox + px, oy + headerH + py, rgb);
                }
            }

            g.setColor(new Color(225, 240, 255));
            String title = String.format(
                Locale.ROOT,
                "%s | H:[%+.2f, %+.2f]m | Foam: %.1f%%",
                st.name(), minH, maxH, (foamPixels * 100.0) / (panelW * panelH)
            );
            g.drawString(title, ox + 4, oy + 18);
        }

        g.dispose();
        File outFile = new File(outPath);
        if (outFile.getParentFile() != null) {
            outFile.getParentFile().mkdirs();
        }
        ImageIO.write(img, "png", outFile);
        System.out.println("Rendered preview PNG -> " + outFile.getAbsolutePath());

        // 2. Simulate 4-point boat hull over 10 seconds at 30 TPS in STORM mode
        WaveField storm = new WaveField(SeaState.STORM);
        double halfL = 2.0, halfB = 1.0;
        double maxPitchDeg = 0.0, maxRollDeg = 0.0, minHeave = 99, maxHeave = -99;
        for (int tick = 0; tick < 300; tick++) {
            double t = tick / 30.0;
            double hBow = storm.sampleHeightOnly(0.0, halfL, t);
            double hStern = storm.sampleHeightOnly(0.0, -halfL, t);
            double hStbd = storm.sampleHeightOnly(halfB, 0.0, t);
            double hPort = storm.sampleHeightOnly(-halfB, 0.0, t);
            double heave = 0.25 * (hBow + hStern + hStbd + hPort);
            double pitchDeg = Math.toDegrees(Math.atan2(hBow - hStern, 2.0 * halfL));
            double rollDeg = Math.toDegrees(Math.atan2(hPort - hStbd, 2.0 * halfB));
            minHeave = Math.min(minHeave, heave);
            maxHeave = Math.max(maxHeave, heave);
            maxPitchDeg = Math.max(maxPitchDeg, Math.abs(pitchDeg));
            maxRollDeg = Math.max(maxRollDeg, Math.abs(rollDeg));
        }
        System.out.printf(
            Locale.ROOT,
            "STORM 4-Point Boat Telemetry (10s @ 30 TPS): Heave=[%+.2fm, %+.2fm] | PeakPitch=%.1f deg | PeakRoll=%.1f deg%n",
            minHeave, maxHeave, maxPitchDeg, maxRollDeg
        );

        // 3. CPU micro-benchmark: 100,000 full sampleAtWorld + 100,000 fast sampleHeightOnly
        double sink = 0.0;
        for (int i = 0; i < 20_000; i++) {
            sink += storm.sampleHeightOnly(i * 0.13, i * 0.27, 5.0);
        }
        long t0 = System.nanoTime();
        int n = 100_000;
        for (int i = 0; i < n; i++) {
            sink += storm.sampleHeightOnly(i * 0.13, i * 0.27, 5.0);
        }
        long t1 = System.nanoTime();
        for (int i = 0; i < n; i++) {
            sink += storm.sampleAtWorld(i * 0.13, i * 0.27, 5.0).heightOffset();
        }
        long t2 = System.nanoTime();

        double nsHeight = (t1 - t0) / (double) n;
        double nsFull = (t2 - t1) / (double) n;
        System.out.printf(
            Locale.ROOT,
            "CPU Benchmark: sampleHeightOnly=%.0f ns (500 probes = %.3f ms/tick) | sampleAtWorld=%.0f ns (500 probes = %.3f ms/tick) [sink=%.2f]%n",
            nsHeight, (nsHeight * 500.0) / 1e6, nsFull, (nsFull * 500.0) / 1e6, sink
        );
    }

    private static int clampByte(double v) {
        return (int) Math.clamp(Math.round(v), 0, 255);
    }
}
