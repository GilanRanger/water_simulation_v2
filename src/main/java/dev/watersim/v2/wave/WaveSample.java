package dev.watersim.v2.wave;

/**
 * Result of evaluating the Gerstner wave field at a world (x, z, t) coordinate.
 */
public record WaveSample(
    double heightOffset,
    double dispX,
    double dispZ,
    double normalX,
    double normalY,
    double normalZ,
    double velocityX,
    double velocityY,
    double velocityZ,
    double jacobianDet,
    double foamFactor
) {
    public static final WaveSample FLAT = new WaveSample(
        0.0, 0.0, 0.0,
        0.0, 1.0, 0.0,
        0.0, 0.0, 0.0,
        1.0, 0.0
    );
}
