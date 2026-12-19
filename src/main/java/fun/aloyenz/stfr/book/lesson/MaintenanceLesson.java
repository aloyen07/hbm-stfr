package fun.aloyenz.stfr.book.lesson;

import com.hbm.blocks.ModBlocks;
import com.hbm.items.ModItems;
import fun.aloyenz.funbook.BookScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.client.audio.PositionedSoundRecord;
import net.minecraft.init.SoundEvents;
import net.minecraft.item.ItemStack;

import fun.aloyenz.stfr.block.STFRBlocks;
import fun.aloyenz.stfr.item.STFRItems;
import fun.aloyenz.stfr.reactor.maintenance.StfrMaintenance;

final class MaintenanceLesson extends OperationLesson {

    private final FuelScene supply = new FuelScene();
    private final ItemStack wrench = new ItemStack(ModItems.wrench);

    MaintenanceLesson(BookScreen book, ReactorIllustration reactor) {
        super(book, 6, reactor);
        stage(0, monitor, modifier);
        stage(1, new ItemStack(ModBlocks.machine_fluidtank), new ItemStack(ModBlocks.fluid_duct_neo), port);
        stage(2, frame, monitor);
        stage(3, wrench);
        stage(4, wrench);
        stage(5, new ItemStack(STFRBlocks.STRUCTURE_ANALYZER), new ItemStack(STFRItems.REACTOR_ANALYSIS_WAND));
    }

    static int repairs(int time) {
        return Math.min(StfrMaintenance.REPAIR_CLICKS, Math.max(0, (time - 20) / 16));
    }

    public void tick(int step, int elapsed) {
        if (step == 2 && elapsed == 92)
            beep();
        if (step == 4 && repairs(elapsed) > repairs(elapsed - 1))
            Minecraft.getMinecraft().getSoundHandler()
                    .playSound(PositionedSoundRecord.getRecord(repairs(elapsed) == StfrMaintenance.REPAIR_CLICKS
                            ? SoundEvents.BLOCK_ANVIL_LAND
                            : SoundEvents.BLOCK_ANVIL_USE, 2, .26f));
    }

    private void sparks(float time) {
        for (int i = 0; i < 15; i++) {
            double f = (time + 7 * i) % 19 / 19, angle = i * 2.4;
            int x = 119 + (int) (Math.cos(angle) * 24 * f);
            int y = 111 + (int) ((Math.sin(angle) - .4) * 22 * f + 14 * f * f);
            box(x, y, 2, 2, i % 2 == 0 ? GOLD : 0xff852d);
        }
    }

    public void draw(int step, float time) {
        switch (step) {
            case 0 -> {
                reactor.shutdown(0, time, null);
                status(false, "serviceOnline");
            }
            case 1 -> {
                supply.lubrication(time);
                status(false, "serviceLube");
            }
            case 2 -> {
                int amount = Math.max(0, 6000 - (int) (time * 75));
                bar("serviceLube", 67, amount / 60, amount > 600 ? GOLD : RED, amount + " mB");
                for (int i = 0; i < 6; i++) {
                    boolean fault = i == 1 && time >= 92;
                    int x = 37 + i * 28;
                    box(x, 106, 24, 34, 0x102835);
                    label("NESWUD".substring(i, i + 1), x + 12, 111, WHITE);
                    box(x + 4, 127, 16, 5, fault ? RED : GREEN);
                }
                status(time >= 80, time >= 92 ? "serviceFault" : amount == 0 ? "serviceEmpty" : "serviceOnline");
            }
            case 3, 4 -> {
                int n = step == 4 ? repairs((int) time) : 0;
                boolean fixed = n == StfrMaintenance.REPAIR_CLICKS;
                float zoom = step == 3 ? ease((time - 22) / 55) : 1;
                reactor.service(time, zoom, zoom == 1 && !fixed, false);
                if (zoom == 1 && !fixed)
                    sparks(time);
                status(!fixed, fixed ? "serviceDone" : "serviceFault");
                if (step == 4) {
                    box(91, 46, 56, 15, 0x102835);
                    label(n + " / " + StfrMaintenance.REPAIR_CLICKS, 119, 49, fixed ? GREEN : GOLD);
                }
            }
            case 5 -> {
                reactor.service(time, 1, true, true);
                status(true, "serviceMissing");
            }
        }
    }

    public void overlay(int step, float time) {
        if (step != 4 || time >= 126) {
            super.overlay(step, time);
            return;
        }
        float reach = ease(time / 22) * ease((126 - time) / 24);
        float swing = time < 20 || time >= 100 ? 0 : (float) Math.sin(Math.PI * (time - 20) / 16);
        book.sprite(wrench, 344 - 211 * reach, 174 - 53 * reach - 11 * swing, 40, -70 * reach + 32 * swing, true);
    }
}
