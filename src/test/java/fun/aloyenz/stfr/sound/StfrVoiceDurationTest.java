package fun.aloyenz.stfr.sound;

import static fun.aloyenz.stfr.reactor.physics.StfrTurbineOverheat.*;
import static org.junit.jupiter.api.Assertions.*;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import org.junit.jupiter.api.Test;

class StfrVoiceDurationTest {

    @Test
    void stabilizationSpeechFitsBeforeNextAnnouncement() throws IOException {
        int minuteWarning = LOCKOUT - 60 * 20;
        assertSpeechFits("analysis", EMP - ANALYSIS);
        assertSpeechFits("emp", minuteWarning - EMP);
        assertSpeechFits("lockout_60", NOMINAL - minuteWarning);
        assertTrue(STABILIZATION_SIGNS > NOMINAL && STABILIZATION_SIGNS < (NOMINAL + RELAPSE) / 2);
        assertSpeechFits("nominal", RELAPSE - STABILIZATION_SIGNS);
    }

    private void assertSpeechFits(String line, int ticks) throws IOException {
        for (String language : new String[]{"ru", "en"}) {
            String path = "/assets/hbmstfr/sounds/voice/" + language + "/scene.turbine_overheat." + line + ".ogg";
            try (InputStream input = getClass().getResourceAsStream(path)) {
                assertNotNull(input, path);
                double length = StfrVoiceDuration.seconds(input);
                assertTrue(length > 4, path);
                // Generated announcements include about four seconds of trailing silence.
                assertFalse(StfrVoiceDuration.duck(length, ticks, 4), path);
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
