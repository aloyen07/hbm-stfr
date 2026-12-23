package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.SimulatorPanel.Kind;
import static fun.aloyenz.stfr.book.simulator.SimulatorPanel.Page;
import static fun.aloyenz.stfr.book.simulator.SimulatorScreen.*;
import static fun.aloyenz.stfr.reactor.simulation.BookSimulation.Phase.STOPPING;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import net.minecraft.util.SoundEvent;

import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;
import fun.aloyenz.stfr.reactor.simulation.PhysicsExperiment;
import fun.aloyenz.stfr.reactor.simulation.Practicum.Task;
import fun.aloyenz.stfr.sound.STFRSounds;

final class SimulatorPreviews {

    private final SimulatorScreen screen;

    SimulatorPreviews(SimulatorScreen screen) {
        this.screen = screen;
    }

    boolean shot(int n) {
        if (n < 22)
            return reactorPreview(n);
        if (n < 60)
            return chapterPreview(n);
        return practicePreview(n);
    }

    private boolean reactorPreview(int n) {
        switch (n) {
            case 1 -> screen.panel.screen = 1;
            case 2 -> screen.go(0);
            case 3 -> {
                if (!screen.sim.fastStart())
                    throw new IllegalStateException("Start failed " + screen.sim.events);
                for (int i = 0; i < 420; i++)
                    screen.sim.step();
                List<SoundEvent> sounds = new ArrayList<>();
                for (int t = 0; t < 120; t++)
                    screen.sim.state.alarms(t, (sound, pitch) -> sounds.add(sound));
                if (!sounds.contains(STFRSounds.NOTE_GUITAR) || sounds.contains(STFRSounds.ALARM_BEEP))
                    throw new IllegalStateException("Unexpected low RPM alarms " + sounds);
                screen.camera.setCut(1);
                screen.camera.set(12, 8, 4.2f);
                screen.go(2);
            }
            case 4 -> screen.openDrawer(1);
            case 5 -> screen.openDrawer(2);
            case 6 -> screen.go(7);
            case 7 -> {
                screen.sim.seek(screen.sim.end - 320);
                screen.go(9);
            }
            case 8 -> screen.go(1);
            case 9 -> {
                screen.editor.addPage(new Page(screen.tr("panel_number", "01")).add(Kind.GRAPH, "CTEMP", 0, 0, 4, 3)
                        .add(Kind.LAMP, "CORE", 0, 3, 2, 1).add(Kind.BAR, "SHIELD", 2, 3, 2, 1)
                        .add(Kind.PIE, "CORE_", 0, 4, 4, 3));
                screen.page().items.get(0).max = 0;
            }
            case 10 -> {
                screen.selected = screen.page().items.get(0);
                screen.openDrawer(4);
            }
            case 11 -> {
                screen.openDrawer(1);
                screen.dragging = CompositeRegistry.current().substances.get("tritium");
            }
            case 12 -> {
                screen.dragging = null;
                screen.sim.seek(screen.sim.end);
                screen.sim.state.key = false;
                screen.sim.changed("KEY");
                screen.go(0);
            }
            case 13 -> {
                screen.sim.seek(257);
                List<Float> pitches = new ArrayList<>();
                screen.sim.state.alarms(55, (sound, pitch) -> pitches.add(pitch));
                if (!pitches.equals(Arrays.asList(.81f, .80f)))
                    throw new IllegalStateException("Startup alarms " + pitches);
                screen.camera.setCut(0);
                screen.camera.reset();
            }
            case 14 -> {
                screen.sim.seek(screen.sim.end);
                for (int i = 0; i < 5000 && !screen.sim.state.pulse(); i++)
                    screen.sim.step();
                if (screen.sim.state.phase != STOPPING)
                    throw new IllegalStateException("Shutdown blocked");
                screen.sim.changed("SSTB");
                for (int i = 0; i < 1140; i++)
                    screen.sim.step();
                screen.camera.set(18, 12, 5);
            }
            case 15, 16, 17, 18 -> {
                screen.openMath();
                screen.panel.mathPage = n - 15;
            }
            case 19 -> {
                screen.sim.seek(screen.sim.end - 1141);
                screen.math.capture();
                if (screen.math.data.tick < 0)
                    throw new IllegalStateException("No core snapshot");
                screen.panel.mathPage = 2;
                screen.math.fraction = .75;
            }
            case 20 -> {
                screen.go(0);
                screen.openDrawer(6);
            }
            case 21 -> screen.openDrawer(7);
            default -> {
                return false;
            }
        }
        return true;
    }

    private boolean chapterPreview(int n) {
        switch (n) {
            case 22, 23, 24, 25, 26, 27, 28, 29 -> {
                screen.openDrawer(0);
                screen.panel.screen = n < 26 ? 4 : 5;
                screen.physicsChapter.lesson().changePage((n - 22) % 4);
                if (n == 24)
                    screen.physicsChapter.lesson().load(PhysicsExperiment.example(true), 1);
            }
            case 30 -> {
                screen.physicsChapter.lesson().load(screen.sim.state.physicsSnapshot(), 2);
                screen.physicsChapter.lesson().changePage(2);
                screen.physicsChapter.lesson().setControl(.15);
            }
            case 31, 32, 33, 34, 35 -> {
                screen.panel.screen = 6;
                screen.panel.shieldPage = n - 31;
                screen.shield.containment = new ContainmentLesson(screen.panel.shieldPage);
            }
            case 36 -> {
                screen.panel.shieldPage = 3;
                screen.shield.containment.snapshot(screen.sim.state, 3);
            }
            case 37 -> screen.shield.turnShield(1);
            case 38 -> {
                screen.shield.containment.example(3);
                screen.shield.containment.coverage = .75;
            }
            case 39, 40, 41, 42, 43, 44, 45, 46, 47, 48 -> {
                screen.panel.screen = n < 45 ? 7 : 8;
                screen.balance.balanceLab().turn(n < 45 ? n - 39 : n - 45);
            }
            case 49, 50 -> {
                screen.panel.screen = n == 49 ? 7 : 8;
                screen.balance.balanceLab().load(screen.sim.state.balance(false), n == 49 ? 4 : 3);
            }
            case 51, 52, 53, 54, 55, 56, 57, 58, 59 -> {
                screen.panel.screen = n < 56 ? 9 : 10;
                screen.experiments.experiment().turn(n - 51);
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private boolean practicePreview(int n) {
        switch (n) {
            case 60 -> screen.panel.screen = 11;
            case 61 -> screen.practice.begin(Task.SHIELD);
            case 62 -> screen.fuelPanel.changeCapsule(2, "", 0, "");
            case 63 -> {
                screen.practice.dismiss();
                screen.sim.attempt = null;
                screen.panel.passed.addAll(Arrays.asList(Task.values()));
                screen.panel.screen = 11;
            }
            case 64 -> {
                screen.panel.passed.clear();
                screen.practice.selectedTask = Task.POWER;
                screen.practice.show(Dialog.START);
            }
            case 65 -> {
                screen.practice.begin(Task.POWER);
                screen.controls.set(8, 28);
                screen.toggle();
                for (int i = 0; i < 1200 && !screen.sim.paused; i++)
                    screen.practice.advance();
                if (screen.practice.dialog != Dialog.RESULT || !screen.practice.success || !screen.sim.paused
                        || !screen.panel.passed.contains(Task.POWER))
                    throw new IllegalStateException("Power assessment failed");
            }
            case 66 -> {
                screen.practice.begin(Task.START);
                screen.toggle();
                for (int i = 0; i < 40 && !screen.sim.paused; i++)
                    screen.practice.advance();
                if (screen.sim.paused || screen.sim.attempt == null)
                    throw new IllegalStateException("Cold start failed while idle");
                screen.toggle();
            }
            case 67 -> {
                screen.practice.begin(Task.HEAT);
                screen.go(1);
                screen.controls.set(11, 100);
                screen.controls.set(8, 27);
                for (int i = 0; i < 10; i++)
                    screen.practice.advance();
            }
            case 68 -> {
                screen.practice.begin(Task.MIX);
                screen.side = 3;
                screen.go(4);
            }
            case 69 -> {
                screen.input.activate(346, 174);
                if (screen.practice.dialog != null || screen.s.amounts[3] != 0 || screen.sim.attempt == null)
                    throw new IllegalStateException("Capsule removal blocked");
            }
            case 70 -> {
                screen.fuelPanel.changeCapsule(3, "tritium", 100000, "T");
                screen.fuelPanel.changeCapsule(2, "", 0, "");
                screen.fuelPanel.changeCapsule(2, "tritium", 100000, "T");
                screen.toggle();
                for (int i = 0; i < 2000 && !screen.sim.paused; i++)
                    screen.practice.advance();
                if (!screen.panel.passed.contains(Task.MIX))
                    throw new IllegalStateException("D-T swap failed");
            }
            case 71 -> {
                screen.practice.dismiss();
                screen.practice.selectedTask = Task.HEAT;
                screen.panel.screen = 11;
            }
            case 72 -> {
                screen.practice.begin(Task.HEAT);
                screen.practice.selectedTask = Task.LOSS;
                screen.fuelPanel.changeCapsule(2, "", 0, "");
            }
            case 73 -> screen.input.activate(184, 151);
            case 74 -> {
                screen.input.activate(210, 151);
                if (screen.practice.dialog != Dialog.START || screen.practice.selectedTask != Task.HEAT)
                    throw new IllegalStateException("Retry failed");
            }
            case 75 -> {
                screen.previewTip = true;
                screen.input.activate(98, 151);
                if (!screen.sim.paused || screen.sim.attempt.task != Task.HEAT || screen.s.amounts[2] == 0)
                    throw new IllegalStateException("Retry did not reset the simulation");
            }
            case 76 -> {
                screen.previewTip = false;
                screen.panel.screen = 11;
                screen.noticeTicks = 0;
            }
            case 77 -> screen.input.activate(365, 227);
            default -> {
                return false;
            }
        }
        return true;
    }
}
