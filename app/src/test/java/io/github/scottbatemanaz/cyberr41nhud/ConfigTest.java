package io.github.scottbatemanaz.cyberr41nhud;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

import org.junit.Test;

/** The configuration file: the owner's city, teams in order, and cameras. */
public class ConfigTest {
    private static String read(String path) throws Exception {
        return new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
    }

    private static String asset() throws Exception {
        return read("src/main/assets/default_config.json");
    }

    private static String sample() throws Exception {
        return read("src/test/resources/sample_config.json");
    }

    @Test
    public void parsesSampleOrder() throws Exception {
        Config c = Config.parse(sample());
        assertEquals(9, c.teams.size());
        assertEquals("BEARS", c.teams.get(0).name);
        assertTrue(c.teams.get(0).pinned);
        assertFalse(c.teams.get(1).pinned);
        assertEquals("112", c.teams.get(3).key);
        assertEquals("NWSL", c.teams.get(8).league);
        assertEquals(41.8781, c.lat, 1e-9);
        assertEquals(-87.6298, c.lon, 1e-9);
    }

    @Test
    public void shippedDefaultIsGeneric() throws Exception {
        // the shared default must not be anyone's own city, teams or cameras (repo rule: no personal details)
        Config c = Config.parse(asset());
        assertEquals("NEW YORK", c.cityLabel);
        assertEquals("America/New_York", c.zone);
        assertTrue(c.teams.isEmpty());
        assertTrue(c.cameras.isEmpty());
    }

    @Test
    public void reolinkExpandsToCamerasInOrder() throws Exception {
        Config c = Config.parse("{\"reolink\":{\"host\":\"192.168.1.20\",\"user\":\"u\",\"password\":\"p\","
                + "\"channels\":[[0,\"DRIVEWAY\"],[1,\"BACKYARD\"],[4,\"GARAGE\"]]}}");
        assertEquals(3, c.cameras.size());
        assertEquals("GARAGE", c.cameras.get(2).name);
        assertTrue(c.cameras.get(2).url.contains("channel=4"));
        assertTrue(c.cameras.get(2).url.contains("cmd=Snap"));
        assertTrue(c.cameras.get(2).url.startsWith("http://192.168.1.20/cgi-bin/api.cgi?"));
        assertTrue(c.cameras.get(2).url.contains("rs=__RS__"));
    }

    @Test
    public void explicitCamerasComeBeforeReolinkOnes() throws Exception {
        Config c = Config.parse("{\"cameras\":[{\"name\":\"PORCH\",\"url\":\"http://10.0.0.5/snap.jpg\"}],"
                + "\"reolink\":{\"host\":\"h\",\"user\":\"u\",\"password\":\"p\",\"channels\":[[0,\"A\"]]}}");
        assertEquals(2, c.cameras.size());
        assertEquals("PORCH", c.cameras.get(0).name);
        assertEquals("A", c.cameras.get(1).name);
    }

    @Test
    public void roundTripsThroughJson() throws Exception {
        Config c = Config.parse(sample());
        Config d = Config.parse(c.toJson());
        assertEquals(c.cityLabel, d.cityLabel);
        assertEquals(c.lat, d.lat, 0);
        assertEquals(c.lon, d.lon, 0);
        assertEquals(c.zone, d.zone);
        assertEquals(c.cameraSeconds, d.cameraSeconds);
        assertEquals(c.teams.size(), d.teams.size());
        for (int i = 0; i < c.teams.size(); i++) {
            assertEquals(c.teams.get(i).league, d.teams.get(i).league);
            assertEquals(c.teams.get(i).name, d.teams.get(i).name);
            assertEquals(c.teams.get(i).key, d.teams.get(i).key);
            assertEquals(c.teams.get(i).pinned, d.teams.get(i).pinned);
        }
    }

    @Test
    public void camerasRoundTripWithoutDuplicatingReolink() throws Exception {
        Config c = Config.parse("{\"reolink\":{\"host\":\"h\",\"user\":\"u\",\"password\":\"p\",\"channels\":[[0,\"A\"],[4,\"B\"]]}}");
        Config d = Config.parse(c.toJson());
        assertEquals(2, d.cameras.size());
        assertEquals(c.cameras.get(1).url, d.cameras.get(1).url);
    }

    @Test(expected = org.json.JSONException.class)
    public void unknownTimeZoneIsRejected() throws Exception {
        // review #4: a typo here used to load, then crash the screensaver on every start
        Config.parse("{\"city\":{\"label\":\"X\",\"lat\":1,\"lon\":2,\"zone\":\"America/Chicgo\"}}");
    }

    @Test(expected = org.json.JSONException.class)
    public void unknownLeagueIsRejected() throws Exception {
        Config.parse("{\"teams\":[{\"league\":\"NBA\",\"name\":\"BULLS\",\"key\":\"chi\"}]}");
    }

    @Test(expected = org.json.JSONException.class)
    public void cityWithoutCoordinatesIsRejected() throws Exception {
        Config.parse("{\"city\":{\"label\":\"X\"}}");
    }

    @Test
    public void errorMessagesNeverEchoTheFile() {
        // Android's JSONTokener puts the whole input after " of "; that input can hold the NVR password
        String android = "Unterminated object at character 40 of {\"reolink\":{\"password\":\"hunter2\"";
        String shown = Config.publicMessage(new org.json.JSONException(android));
        assertFalse(shown.contains("hunter2"));
        assertTrue(shown.startsWith("Unterminated object at character 40"));
        String longOne = new String(new char[300]).replace('\0', 'x');
        assertTrue(Config.publicMessage(new org.json.JSONException(longOne)).length() <= 120);
    }

    @Test
    public void missingOptionalSectionsDefault() throws Exception {
        Config c = Config.parse("{}");
        assertTrue(c.cameras.isEmpty());
        assertTrue(c.teams.isEmpty());
        assertEquals(30, c.cameraSeconds);
        assertEquals("America/Chicago", c.zone);
    }
}
