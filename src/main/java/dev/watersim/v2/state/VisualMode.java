package dev.watersim.v2.state;

import javax.annotation.Nonnull;
import javax.annotation.Nullable;
import java.util.Locale;

/**
 * Per-player visual mode for Dual-Mode C+D operation.
 * Physics and buoyancy are identical across both modes.
 */
public enum VisualMode {
    /** Strategy C: 100% vanilla client with server-spawned crest/foam overlays & spray particles. */
    VANILLA_C("vanilla", "Vanilla Client (Mode C: base water + crest/foam overlays & spray)"),
    /** Strategy D: Patched GLSL client with GPU Gerstner waves + SSS + Jacobian foam (hides flat-water crest overlays). */
    SHADER_D("shader", "Shader Client (Mode D: GPU Gerstner + SSS + foam, shared 3D spray)");

    public final String id;
    public final String description;

    VisualMode(String id, String description) {
        this.id = id;
        this.description = description;
    }

    @Nullable
    public static VisualMode parse(@Nonnull String raw) {
        return switch (raw.trim().toLowerCase(Locale.ROOT)) {
            case "vanilla", "c", "mode_c", "vanilla_c" -> VANILLA_C;
            case "shader", "d", "mode_d", "shader_d", "glsl" -> SHADER_D;
            default -> null;
        };
    }
}
