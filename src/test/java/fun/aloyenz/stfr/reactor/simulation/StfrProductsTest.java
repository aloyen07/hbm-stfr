package fun.aloyenz.stfr.reactor.simulation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;

import net.minecraft.nbt.NBTTagCompound;
import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.cooling.StfrThermalResources;

class StfrProductsTest {

    @Test
    void ventExportsCaseMatterInMillibuckets() {
        StfrCoreSimulation core = new StfrCoreSimulation();
        core.beginStartup();
        core.effectiveVent = 100;
        for (var s : CompositeRegistry.current().substances.values())
            core.composite().set(s.id, true, 100 * s.muPerMb);
        Map<String, Double> collected = new HashMap<>();
        StfrCompositeCore.transfer(core, new StfrThermalResources() {

            public int waterAmount() {
                return 0;
            }

            public int steamRoom() {
                return 0;
            }

            public int productRoom() {
                return 0;
            }

            public void consumeWater(int amount) {
            }

            public int produceSteam(int amount) {
                return 0;
            }

            public int produceHelium(int amount) {
                return 0;
            }

            public void ventProduct(String name, double mb) {
                collected.merge(name, mb, Double::sum);
            }
        });
        assertEquals(Set.of("HYDROGEN", "TRITIUM", "STFR_SCHRAB_RESIDUE", "STFR_BALEFIRE_RESIDUE"), collected.keySet());
        for (double amount : collected.values())
            assertEquals(.5, amount, 1e-10);
    }

    @Test
    void mixedStoragePreservesOverflowAndRatesAcrossReload() {
        class Tank implements StfrProducts.Volume {

            int amount;
            public int getFill() {
                return amount;
            }

            public void setFill(int fill) {
                amount = fill;
            }

            public int color() {
                return 0;
            }
        }
        Tank helium = new Tank();
        Map<String, Tank> tanks = new HashMap<>();
        StfrProducts store = new StfrProducts(helium,
                key -> key.equals("OPTIONAL_FLUID") ? null : tanks.computeIfAbsent(key, k -> new Tank()));
        assertEquals(599999, store.insertHelium(599999));
        store.vent("TRITIUM", 3.75);
        assertEquals(0, store.room());
        assertEquals(0, store.insertHelium(10));
        NBTTagCompound save = new NBTTagCompound();
        store.write(save);
        NBTTagCompound missing = new NBTTagCompound();
        missing.setInteger("amount", 100);
        save.getCompoundTag("ventProducts").setTag("OPTIONAL_FLUID", missing);
        tanks.clear();
        store.read(save);
        NBTTagCompound restored = new NBTTagCompound();
        store.write(restored);
        assertEquals(missing, restored.getCompoundTag("ventProducts").getCompoundTag("OPTIONAL_FLUID"));
        assertEquals(600000, store.amount());
        helium.setFill(599996);
        store.vent("TRITIUM", .25);
        assertEquals(600000, store.amount());
        tanks.get("TRITIUM").setFill(1);
        for (int i = 0; i < 20; i++)
            store.tick();
        store.snapshot(save);
        int in = 0, out = 0;
        var rows = save.getTagList("products", 10);
        for (int i = 0; i < rows.tagCount(); i++) {
            in += rows.getCompoundTagAt(i).getInteger("in");
            out += rows.getCompoundTagAt(i).getInteger("out");
        }
        assertEquals(3, in);
        assertEquals(6, out);
    }
}
