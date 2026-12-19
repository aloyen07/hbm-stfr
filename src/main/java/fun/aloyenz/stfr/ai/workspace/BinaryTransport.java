package fun.aloyenz.stfr.ai.workspace;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

import com.google.gson.Gson;

import fun.aloyenz.stfr.reactor.StfrReactor;
import fun.aloyenz.stfr.reactor.composite.CompositeCatalog;
import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.control.ControlLayout;
import fun.aloyenz.stfr.reactor.simulation.StfrCoreSimulation;

/** STFR v1, big endian. Only binary data may be written to stdout in training mode. */
final class BinaryTransport {

    private BinaryTransport() {
    }

    private static void names(DataOutputStream out, Collection<String> names) throws IOException {
        out.writeInt(names.size());
        for (String name : names) {
            byte[] bytes = name.getBytes(StandardCharsets.UTF_8);
            out.writeInt(bytes.length);
            out.write(bytes);
        }
    }

    static void run(SimulationPool pool, InputStream input, OutputStream output) throws Exception {
        var in = new DataInputStream(new BufferedInputStream(input));
        var out = new DataOutputStream(new BufferedOutputStream(output));
        out.writeInt(0x53544652);
        out.writeInt(1);
        out.writeInt(pool.rows.length);
        names(out, ControlLayout.ACTIONS);
        names(out, pool.rows[0].observation().keySet());
        names(out, CompositeRegistry.current().substances.keySet());
        names(out, Arrays.stream(StfrReactor.RunState.inIdOrder()).map(Enum::name).toList());
        int[] settings = new int[ControlLayout.COUNT];
        while (true) {
            for (var env : pool.rows) {
                out.writeBoolean(env.done());
                for (double value : env.observation().values())
                    out.writeFloat((float) value);
            }
            out.flush();
            int op = in.read();
            while (op == 4 || op == 5 || op == 7 || op == 9) {
                if (op == 7) {
                    var catalog = CompositeRegistry.current();
                    var data = new LinkedHashMap<String, Object>();
                    data.put("substances", catalog.substances);
                    data.put("reactions", catalog.reactions);
                    data.put("reference", catalog.settings.referenceAmount);
                    data.put("nominal", StfrCoreSimulation.CORE_TEMP_NOMINAL);
                    byte[] json = new Gson().toJson(data).getBytes(StandardCharsets.UTF_8);
                    out.writeInt(json.length);
                    out.write(json);
                    out.flush();
                    op = in.read();
                    continue;
                }
                if (op == 5) {
                    for (var env : pool.rows)
                        out.writeUTF(env.protectionStatus());
                    out.flush();
                    op = in.read();
                    continue;
                }
                int[][][] targets = new int[pool.rows.length][][];
                for (int i = 0; i < targets.length; i++) {
                    int count = in.readUnsignedByte();
                    if (count > 8)
                        throw new IOException("Too many forecasts");
                    targets[i] = new int[count][settings.length];
                    for (int[] target : targets[i])
                        for (int k = 0; k < target.length; k++)
                            target[k] = in.readShort();
                }
                for (var row : pool.forecast(targets, op == 9))
                    for (var path : row)
                        for (var point : path)
                            for (double value : point)
                                out.writeFloat((float) value);
                out.flush();
                op = in.read();
            }
            if (op < 0 || op == 0)
                return;
            if (op == 1) {
                int ticks = in.readInt();
                if (ticks < 1 || ticks > 1200)
                    throw new IOException("Step must be 1..1200 ticks");
                for (var env : pool.rows) {
                    for (int i = 0; i < settings.length; i++)
                        settings[i] = in.readShort();
                    env.action(settings);
                }
                pool.advance(ticks, false);
            } else if (op == 2) {
                for (int i = 0; i < pool.rows.length; i++)
                    if (in.readBoolean())
                        pool.reset(i);
            } else if (op == 6 || op == 8) {
                // A catalog is shared by the entire pool. Replace it only at a full reset.
                if (op == 8) {
                    int size = in.readInt();
                    if (size <= 0 || size > 16 * 1024 * 1024)
                        throw new IOException("Invalid catalog size");
                    byte[] bytes = new byte[size];
                    in.readFully(bytes);
                    var reactions = new Gson().fromJson(new String(bytes, StandardCharsets.UTF_8),
                            CompositeCatalog.Reaction[].class);
                    var base = CompositeRegistry.current();
                    var next = new CompositeCatalog(base.settings, new ArrayList<>(base.substances.values()),
                            Arrays.asList(reactions), base.outputs);
                    if (next.reactions.size() != base.reactions.size())
                        throw new IOException("Changed reaction count");
                    for (int j = 0; j < reactions.length; j++)
                        if (!next.reactions.get(j).id.equals(base.reactions.get(j).id))
                            throw new IOException("Changed reaction columns");
                    CompositeRegistry.install(next);
                }
                for (int i = 0; i < pool.rows.length; i++) {
                    String json = in.readUTF();
                    if (op == 8 && json.isEmpty())
                        throw new IOException("Expected full reset");
                    if (!json.isEmpty())
                        pool.rows[i] = pool.rows[i].resetScenario(json);
                }
            } else if (op == 3) {
                // External events happen at a decision boundary, without advancing physics.
                for (var env : pool.rows) {
                    String command = in.readUTF();
                    if (!command.isEmpty() && !env.done())
                        env.command(command);
                }
            } else
                throw new IOException("Unknown opcode " + op);
        }
    }
}
