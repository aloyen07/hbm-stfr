package fun.aloyenz.stfr.book.simulator;

import static fun.aloyenz.stfr.book.simulator.SimulatorScreen.*;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Comparator;

import fun.aloyenz.stfr.reactor.simulation.BookTimeline;

final class SimulatorFiles {

    private final SimulatorScreen screen;

    private File[] saves;

    SimulatorFiles(SimulatorScreen screen) {
        this.screen = screen;
    }

    void saveExperiment(Runnable done) {
        screen.input(screen.tr("experiment_name"), "", name -> {
            if (!name.matches("[\\p{L}0-9 _-]{1,36}"))
                throw new IllegalArgumentException();
            Path file = screen.root.resolve(name + ".sim");
            if (Files.exists(file)) {
                screen.message(screen.tr("already_exists"));
                return;
            }
            try {
                BookTimeline.write(file, screen.sim);
                saves = null;
                screen.message(screen.tr("saved"));
                done.run();
            } catch (IOException e) {
                screen.failure(e);
            }
        });
    }

    void draw() {
        screen.button(screen.tr("save"), 250, 42, 82, false, () -> saveExperiment(() -> {
        }));
        screen.button(screen.tr("new"), 335, 42, 81, false, () -> screen.input(screen.tr("reset_type_ok"), "", t -> {
            if (t.equalsIgnoreCase("OK"))
                screen.practice.guarded(screen.tr("resetting_the_experiment_ends_this_attempt"), () -> {
                    screen.sim = BookTimeline.fresh();
                    screen.go(0);
                });
        }));
        if (saves == null) {
            saves = screen.root.toFile().listFiles(f -> f.getName().endsWith(".sim"));
            if (saves == null)
                saves = new File[0];
            Arrays.sort(saves, Comparator.comparingLong(File::lastModified).reversed());
        }
        for (int i = screen.offset; i < Math.min(saves.length, screen.offset + 9); i++) {
            File file = saves[i];
            screen.button(file.getName().substring(0, file.getName().length() - 4), 251, 62 + 17 * (i - screen.offset),
                    186, false, () -> {
                        try {
                            var loaded = BookTimeline.loadExperiment(file.toPath());
                            screen.practice.guarded(screen.tr("loading_a_save_ends_this_attempt"), () -> {
                                screen.sim = loaded;
                                screen.openDrawer(0);
                            });
                        } catch (Exception e) {
                            screen.failure(e);
                        }
                    });
        }
        screen.navigation.pager(saves.length, 9, 225);
    }
}
