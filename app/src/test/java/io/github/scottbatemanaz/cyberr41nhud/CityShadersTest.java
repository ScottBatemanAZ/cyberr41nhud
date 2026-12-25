package io.github.scottbatemanaz.cyberr41nhud;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Test;

/**
 * A uniform shared by a vertex and a fragment shader must have the same precision in both. Emulators
 * let a mismatch pass; the Mali GPU in a real TV refuses to link it and the city stays black.
 */
public class CityShadersTest {
    @Test
    public void everyShaderUsesTheSameFloatPrecision() throws Exception {
        File[] shaders = new File("src/main/assets/city").listFiles((d, n) -> n.endsWith(".frag") || n.endsWith(".vert"));
        assertEquals(6, shaders.length);
        for (File f : shaders) {
            String s = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            // city.vert declares no uniforms, so the vertex default (highp) stands
            assertTrue(f.getName(), s.contains("precision highp float;") || (f.getName().endsWith(".vert") && !s.contains("uniform")));
            assertTrue(f.getName(), !s.contains("mediump") && !s.contains("lowp"));
        }
    }
}
