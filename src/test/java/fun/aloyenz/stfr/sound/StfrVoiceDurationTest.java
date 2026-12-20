package fun.aloyenz.stfr.sound;

import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import org.junit.jupiter.api.Test;

class StfrVoiceDurationTest {

    @Test
    void readsBothAnnouncementTracks() throws IOException {
        for (String language : new String[]{"ru", "en"}) {
            try (InputStream input = getClass().getResourceAsStream(
                    "/assets/hbmstfr/sounds/voice/" + language + "/scene.turbine_overheat.nominal.ogg")) {
                assertNotNull(input);
                double length = StfrVoiceDuration.seconds(input);
                assertTrue(length > 9 && length < 13);
            }
        }
    }

    @Test
    void restoresMusicWithoutStoppingTheVoice() throws IOException {
        assertTrue(StfrVoiceDuration.duck(10, 119, 4));
        assertFalse(StfrVoiceDuration.duck(10, 120, 4));
        assertTrue(StfrVoiceDuration.duck(10, 200, 0));
        assertFalse(StfrVoiceDuration.duck(3, 0, 4));
        double missing = StfrVoiceDuration.seconds(new ByteArrayInputStream(new byte[30]));
        assertTrue(StfrVoiceDuration.duck(missing, 120, 4));
    }
}
