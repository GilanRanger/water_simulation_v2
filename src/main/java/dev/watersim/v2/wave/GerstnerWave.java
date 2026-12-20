package dev.watersim.v2.wave;

/**
 * Immutable definition of a single directional Gerstner (trochoidal) ocean wave.
 * Designed to match the Phase 3 GLSL MapChunkVS.glsl implementation bit-for-bit in formula.
 */
public final class GerstnerWave {

    public static final double GRAVITY = 9.81;

    public final double dirX;
    public final double dirZ;
    public final double wavelength;
    public final double amplitude;
    public final double steepness;
    public final double phaseOffset;

    // Precomputed constants
    public final double waveNumber;      // k = 2*pi / wavelength
    public final double angularFreq;     // omega = sqrt(g * k)
    public final double kAmp;            // k * A
    public final double qAmp;            // Q * A
    public final double qKAmp;           // Q * k * A

    public GerstnerWave(double rawDirX, double rawDirZ, double wavelength, double amplitude, double steepness, double phaseOffset) {
        double len = Math.hypot(rawDirX, rawDirZ);
        if (len < 1e-6) {
            this.dirX = 1.0;
            this.dirZ = 0.0;
        } else {
            this.dirX = rawDirX / len;
            this.dirZ = rawDirZ / len;
        }
        this.wavelength = Math.max(1.0, wavelength);
        this.amplitude = Math.max(0.0, amplitude);
        // Normalized Gerstner steepness contribution (qKAmp): sum across all waves should stay <= 0.85 to prevent looping
        this.steepness = Math.clamp(steepness, 0.0, 0.45);
        this.phaseOffset = phaseOffset;

        this.waveNumber = (2.0 * Math.PI) / this.wavelength;
        this.angularFreq = Math.sqrt(GRAVITY * this.waveNumber);
        this.kAmp = this.waveNumber * this.amplitude;
        this.qKAmp = (this.amplitude > 1e-6) ? this.steepness : 0.0;
        this.qAmp = (this.waveNumber > 1e-6) ? (this.qKAmp / this.waveNumber) : 0.0;
    }

    /**
     * Returns a scaled copy of this wave for smooth sea-state intensity transitions.
     */
    public GerstnerWave scaled(double amplitudeScale, double steepnessScale) {
        return new GerstnerWave(
            dirX,
            dirZ,
            wavelength,
            amplitude * amplitudeScale,
            Math.clamp(steepness * steepnessScale, 0.0, 0.45),
            phaseOffset
        );
    }
}
