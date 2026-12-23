package fun.aloyenz.stfr.reactor;

import java.io.*;
import java.nio.file.*;
import java.util.Comparator;
import java.util.concurrent.*;

import net.minecraft.command.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.EnumFacing;
import net.minecraft.util.text.TextComponentTranslation;
import org.apache.logging.log4j.LogManager;

import fun.aloyenz.stfr.reactor.simulation.MachineProfile;
import fun.aloyenz.stfr.reactor.simulation.PhysicsTrace;

/** Opt-in operator recording. The writer thread only receives detached byte arrays. */
public final class StfrTraceCommand extends CommandBase {

    private static final ThreadPoolExecutor WRITER = new ThreadPoolExecutor(0, 1, 10, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(256), task -> {
                Thread thread = new Thread(task, "STFR trace writer");
                thread.setDaemon(true);
                return thread;
            });

    @Override
    public String getName() {
        return "stfrtrace";
    }

    @Override
    public int getRequiredPermissionLevel() {
        return 2;
    }

    @Override
    public String getUsage(ICommandSender sender) {
        return "commands.hbmstfr.trace.usage";
    }

    static boolean canRecord(StfrReactor r) {
        return r.runState == StfrReactor.RunState.ONLINE && r.core.exists() && r.core.compositePhysics()
                && !r.digammaActive && r.destabilizerStage == 0;
    }

    @Override
    public void execute(MinecraftServer server, ICommandSender sender, String[] args) throws CommandException {
        if (args.length > 1 && args.length != 4)
            throw new WrongUsageException(getUsage(sender));
        String action = args.length == 0 ? "1200" : args[args.length - 1];
        boolean stop = "stop".equalsIgnoreCase(action);
        int ticks = stop ? 0 : parseInt(action, 1, 72000);
        var manager = StfrManager.get(sender.getEntityWorld());
        StfrReactor r;
        if (args.length == 4) {
            r = manager.get(parseBlockPos(sender, args, 0, false));
            if (r == null)
                throw new CommandException("commands.hbmstfr.trace.missing", action);
        } else {
            var pos = sender.getPositionVector();
            r = manager.reactors().stream()
                    .filter(candidate -> stop ? candidate.recording != null : canRecord(candidate))
                    .min(Comparator
                            .comparingDouble(
                                    (StfrReactor candidate) -> candidate.center.distanceSqToCenter(pos.x, pos.y, pos.z))
                            .thenComparingLong(candidate -> candidate.center.toLong()))
                    .orElse(null);
        }
        if (stop && (r == null || r.recording == null))
            throw new CommandException("commands.hbmstfr.trace.inactive");
        if (!stop && (r == null || !canRecord(r)))
            throw new CommandException("commands.hbmstfr.trace.requires");
        String target = "STFR [" + r.center.getX() + " " + r.center.getY() + " " + r.center.getZ() + "]: ";
        if (stop) {
            r.recording = null;
            sender.sendMessage(new TextComponentTranslation("commands.hbmstfr.trace.stopped", target));
            return;
        }
        if (r.recording != null)
            throw new CommandException("commands.hbmstfr.trace.active", target);
        try {
            Path root = server.getFile("stfr-traces").toPath();
            Files.createDirectories(root);
            Path folder = Files.createTempDirectory(root, "run-");
            MachineProfile.export(folder);
            Path file = folder.resolve("physics.bin");
            r.recording = new Recording(file, ticks);
            sender.sendMessage(new TextComponentTranslation("commands.hbmstfr.trace.start", target, ticks,
                    "stfr-traces/" + folder.getFileName() + "/physics.bin"));
        } catch (IOException e) {
            throw new CommandException("commands.hbmstfr.trace.error", e.getMessage());
        }
    }

    static final class Recording {

        private final Path file;
        private final int limit;
        private int frames;
        private volatile boolean failed;
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private final DataOutputStream out = new DataOutputStream(bytes);

        Recording(Path file, int limit) throws IOException {
            this.file = file;
            this.limit = limit;
            try (var stream = new DataOutputStream(Files.newOutputStream(file, StandardOpenOption.CREATE_NEW))) {
                PhysicsTrace.header(stream, 0);
            }
        }

        void begin(StfrReactor r, long tick, int stabilizers, double coverage, boolean breach) {
            if (failed) {
                r.recording = null;
                return;
            }
            try {
                bytes.reset();
                var loop = r.resources.cooling();
                int[] controls = {0, 0, 0, 0, 0, 0, r.suppression, r.offset, r.permeability, r.lasers, r.vent,
                        loop.target(), loop.heating() ? 1 : 0};
                for (EnumFacing side : EnumFacing.VALUES)
                    controls[side.getIndex()] = r.fuelInputLevel(side);
                PhysicsTrace.before(out, tick, r.core, r.resources, loop, r.resources.products(), stabilizers, coverage,
                        breach, controls, r.resources.energyCapacity() - r.resources.energy());
            } catch (IOException | RuntimeException e) {
                r.recording = null;
                fail(e);
            }
        }

        void finish(StfrReactor r, double integratedTemperature) {
            try {
                var result = PhysicsTrace.result(r.core, r.resources, r.resources.cooling(), r.resources.products(),
                        r.generatedPower);
                result.put("caseTemperature", integratedTemperature);
                PhysicsTrace.after(out, result);
                byte[] frame = bytes.toByteArray();
                int number = ++frames;
                WRITER.execute(() -> append(frame, number));
                if (number == limit)
                    r.recording = null;
            } catch (IOException | RuntimeException e) {
                r.recording = null;
                fail(e);
            }
        }

        private void append(byte[] frame, int number) {
            if (failed)
                return;
            try (RandomAccessFile target = new RandomAccessFile(file.toFile(), "rw")) {
                target.seek(target.length());
                target.write(frame);
                target.seek(4);
                target.writeInt(number);
            } catch (IOException e) {
                fail(e);
            }
        }

        private void fail(Exception e) {
            failed = true;
            LogManager.getLogger("STFR").error("STFR recording stopped: " + file, e);
        }
    }
}
