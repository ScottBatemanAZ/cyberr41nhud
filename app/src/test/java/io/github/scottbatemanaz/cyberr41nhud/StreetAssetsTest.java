package io.github.scottbatemanaz.cyberr41nhud;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

import org.junit.Test;

/** Backdrop falls back to a plain sky when a picture is wrong, so a bad one must fail here, not on the TV. */
public class StreetAssetsTest {
    private static final Path DIR = Paths.get("src/main/assets/street");

    /** Size from a lossy WebP header (RIFF, WEBP, VP8 key frame). */
    private static String size(byte[] b) {
        assertEquals("RIFF", new String(b, 0, 4, StandardCharsets.US_ASCII));
        assertEquals("WEBPVP8 ", new String(b, 8, 8, StandardCharsets.US_ASCII));
        return (b[26] & 0xFF | (b[27] & 0x3F) << 8) + "x" + (b[28] & 0xFF | (b[29] & 0x3F) << 8);
    }

    @Test
    public void bothLooksAreFullSizeAndSmall() throws Exception {
        long total = 0;
        for (String look : new String[]{"night", "day"}) {
            byte[] b = Files.readAllBytes(DIR.resolve(look + ".webp"));
            assertEquals(look, "1920x1080", size(b));
            total += b.length;
        }
        assertTrue("street pictures total " + total, total < 1_000_000);
    }
}
