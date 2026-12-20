package fun.aloyenz.stfr.sound;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import com.google.common.io.ByteStreams;

/** Duration of a single Vorbis stream, without decoding its audio samples. */
public final class StfrVoiceDuration {

    private StfrVoiceDuration() {
    }

    public static boolean duck(double duration, int elapsedTicks, float lead) {
        return lead <= 0 || duration <= 0 || elapsedTicks < (duration - lead) * 20;
    }

    private static boolean matches(ByteBuffer data, int offset, String signature) {
        for (int i = 0; i < signature.length(); i++)
            if (data.get(offset + i) != signature.charAt(i))
                return false;
        return true;
    }

    public static double seconds(InputStream stream) throws IOException {
        ByteBuffer data = ByteBuffer.wrap(ByteStreams.toByteArray(stream)).order(ByteOrder.LITTLE_ENDIAN);
        int rate = 0;
        while (data.remaining() >= 27) {
            int page = data.position();
            if (!matches(data, page, "OggS"))
                return 0;
            int segments = data.get(page + 26) & 255;
            int payload = page + 27 + segments;
            if (payload > data.limit())
                return 0;
            int size = 0;
            for (int i = page + 27; i < payload; i++)
                size += data.get(i) & 255;
            if (size > data.limit() - payload)
                return 0;
            if (page == 0) {
                if (size < 16 || data.get(payload) != 1 || !matches(data, payload + 1, "vorbis"))
                    return 0;
                rate = data.getInt(payload + 12);
                if (rate <= 0)
                    return 0;
            }
            // The end-of-stream page stores the final sample count as its granule position.
            if ((data.get(page + 5) & 4) != 0)
                return Math.max(0, data.getLong(page + 6) / (double) rate);
            data.position(payload + size);
        }
        return 0;
    }
}
