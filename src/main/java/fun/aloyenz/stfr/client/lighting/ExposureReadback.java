package fun.aloyenz.stfr.client.lighting;

import java.nio.ByteBuffer;

import org.apache.logging.log4j.LogManager;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.ContextCapabilities;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL21;
import org.lwjgl.opengl.GL32;
import org.lwjgl.opengl.GLContext;
import org.lwjgl.opengl.GLSync;

/** Render-thread readback queue for one light. Never wait for a busy slot. */
final class ExposureReadback {

    static final int WIDTH = 16, HEIGHT = 9;
    private static final int BYTES = WIDTH * HEIGHT * 4;
    private final ByteBuffer pixels = BufferUtils.createByteBuffer(BYTES);
    private final int[] buffers = new int[3];
    private final GLSync[] fences = new GLSync[buffers.length];
    private int head, count;
    private boolean disabled;
    private float energy;

    float sample() {
        ContextCapabilities caps = GLContext.getCapabilities();
        boolean pbo = caps.OpenGL21 || caps.GL_ARB_pixel_buffer_object;
        int previous = pbo ? GL11.glGetInteger(GL21.GL_PIXEL_PACK_BUFFER_BINDING) : 0;
        try {
            if (!disabled && pbo && caps.OpenGL15 && (caps.OpenGL32 || caps.GL_ARB_sync)) {
                try {
                    poll();
                    if (count < buffers.length)
                        submit((head + count) % buffers.length);
                    return energy;
                } catch (RuntimeException failure) {
                    disabled = true;
                    dispose();
                    LogManager.getLogger("HBM-STFR").warn("Switching exposure to direct pixel reads", failure);
                }
            }
            if (pbo && caps.OpenGL15)
                GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, 0);
            GL11.glReadPixels(0, 0, WIDTH, HEIGHT, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixels);
            energy = measure(pixels);
            return energy;
        } finally {
            if (pbo && caps.OpenGL15)
                GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, previous);
        }
    }

    private void poll() {
        // GL commands complete in order. Only download the newest completed measurement.
        int latest = -1;
        while (count > 0) {
            int status = GL32.glClientWaitSync(fences[head], 0, 0L);
            if (status == GL32.GL_TIMEOUT_EXPIRED)
                break;
            if (status != GL32.GL_ALREADY_SIGNALED && status != GL32.GL_CONDITION_SATISFIED)
                throw new IllegalStateException("Exposure fence failed: " + status);
            GL32.glDeleteSync(fences[head]);
            fences[head] = null;
            latest = head;
            head = (head + 1) % buffers.length;
            count--;
        }
        if (latest >= 0) {
            GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, buffers[latest]);
            GL15.glGetBufferSubData(GL21.GL_PIXEL_PACK_BUFFER, 0L, pixels);
            energy = measure(pixels);
        }
    }

    private void submit(int slot) {
        boolean allocate = buffers[slot] == 0;
        if (allocate) {
            buffers[slot] = GL15.glGenBuffers();
            if (buffers[slot] == 0)
                throw new IllegalStateException("Could not allocate exposure PBO");
        }
        GL15.glBindBuffer(GL21.GL_PIXEL_PACK_BUFFER, buffers[slot]);
        if (allocate) {
            GL15.glBufferData(GL21.GL_PIXEL_PACK_BUFFER, BYTES, GL15.GL_STREAM_READ);
            if (GL15.glGetBufferParameteri(GL21.GL_PIXEL_PACK_BUFFER, GL15.GL_BUFFER_SIZE) != BYTES)
                throw new IllegalStateException("Invalid exposure PBO size");
        }
        GL11.glReadPixels(0, 0, WIDTH, HEIGHT, GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, 0L);
        fences[slot] = GL32.glFenceSync(GL32.GL_SYNC_GPU_COMMANDS_COMPLETE, 0);
        if (fences[slot] == null || !fences[slot].isValid())
            throw new IllegalStateException("Could not create exposure fence");
        count++;
    }

    static float measure(ByteBuffer pixels) {
        double sum = 0, peak = 0;
        for (int i = 0; i < BYTES; i += 4) {
            double value = (pixels.get(i) & 255) / 255D;
            sum += value;
            peak = Math.max(peak, value);
        }
        return (float) (sum / (WIDTH * HEIGHT) * .75 + peak * .25);
    }

    void dispose() {
        for (int i = 0; i < buffers.length; i++) {
            if (fences[i] != null && fences[i].isValid())
                GL32.glDeleteSync(fences[i]);
            if (buffers[i] != 0)
                GL15.glDeleteBuffers(buffers[i]);
            fences[i] = null;
            buffers[i] = 0;
        }
        head = count = 0;
    }
}
