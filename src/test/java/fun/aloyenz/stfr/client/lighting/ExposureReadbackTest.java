package fun.aloyenz.stfr.client.lighting;

import static org.junit.jupiter.api.Assertions.*;

import java.nio.ByteBuffer;

import org.junit.jupiter.api.Test;

final class ExposureReadbackTest {

    @Test
    void energyCombinesRedChannelMeanAndPeakWithoutMovingBuffer() {
        int count = ExposureReadback.WIDTH * ExposureReadback.HEIGHT;
        ByteBuffer pixels = ByteBuffer.allocateDirect(count * 4);
        assertEquals(0F, ExposureReadback.measure(pixels));
        for (int i = 0; i < count; i++) {
            pixels.put(4 * i + 1, (byte) 255);
            pixels.put(4 * i + 3, (byte) 255);
        }
        assertEquals(0F, ExposureReadback.measure(pixels));
        pixels.put(4 * (count - 1), (byte) 255);
        assertEquals((float) (.25 + .75 / count), ExposureReadback.measure(pixels));
        for (int i = 0; i < count; i++)
            pixels.put(i * 4, (byte) 128);
        assertEquals(128F / 255F, ExposureReadback.measure(pixels));
        assertEquals(0, pixels.position());
    }
}
