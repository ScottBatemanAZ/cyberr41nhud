package io.github.scottbatemanaz.cyberr41nhud;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.Random;

import org.junit.Test;

/** Camera helpers: telling a JPEG from the NVR's error JSON, sizing, cache-busting, cycling. */
public class SnapshotTest {
    @Test
    public void jpegMagic() {
        assertTrue(Snapshot.looksLikeJpeg(new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10}));
        // Reolink answers a bad password or offline channel with HTTP 200 and this JSON
        byte[] err = "[{\"cmd\":\"Snap\",\"code\":1,\"error\":{\"detail\":\"login failed\",\"rspCode\":-6}}]"
                .getBytes(StandardCharsets.US_ASCII);
        assertFalse(Snapshot.looksLikeJpeg(err));
        assertFalse(Snapshot.looksLikeJpeg(new byte[0]));
        assertFalse(Snapshot.looksLikeJpeg(null));
        assertFalse(Snapshot.looksLikeJpeg(new byte[]{(byte) 0xFF, (byte) 0xD8}));
    }

    @Test
    public void sampleSizeKeepsAtLeastTheTile() {
        assertEquals(4, Snapshot.sampleSize(2560, 1440, 490, 290));
        assertEquals(1, Snapshot.sampleSize(640, 360, 490, 290));
        assertEquals(2, Snapshot.sampleSize(1280, 720, 490, 290));
        assertEquals(1, Snapshot.sampleSize(100, 100, 490, 290));
    }

    @Test
    public void nonceReplaced() {
        String u = "http://h/cgi-bin/api.cgi?cmd=Snap&channel=0&rs=__RS__&user=u&password=p";
        String a = Snapshot.withNonce(u, new Random(1)), b = Snapshot.withNonce(u, new Random(2));
        assertFalse(a.contains("__RS__"));
        assertNotEquals(a, b);
        assertTrue(a.startsWith("http://h/cgi-bin/api.cgi?cmd=Snap&channel=0&rs="));
        assertEquals("http://h/snap.jpg", Snapshot.withNonce("http://h/snap.jpg", new Random(1)));
    }

    @Test
    public void nextIndexWraps() {
        assertEquals(1, Snapshot.nextIndex(0, 3));
        assertEquals(0, Snapshot.nextIndex(2, 3));
        assertEquals(0, Snapshot.nextIndex(0, 0));
        assertEquals(0, Snapshot.nextIndex(5, 1));
    }
}
