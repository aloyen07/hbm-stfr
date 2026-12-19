package fun.aloyenz.stfr.book.lesson;

import fun.aloyenz.funbook.BookData;
import fun.aloyenz.funbook.BookScreen;
import fun.aloyenz.funbook.Construction;
import fun.aloyenz.funbook.ReadingState;
import fun.aloyenz.funbook.StructureView;

public final class OperatorLessons {

    private OperatorLessons() {
    }

    public static BookScreen create(BookData data, ReadingState state, StructureView view, Construction guide,
            String shot) {
        for (var chapter : CoolingLesson.Chapter.values()) {
            for (var section : chapter.sections) {
                if (state.page.equals(section.name()) && !state.page.equals(chapter.name())) {
                    int step = state.lessonSteps.getOrDefault(state.page, 0);
                    state.page = chapter.name();
                    state.lessonSteps.put(state.page, chapter.offset(section) + step);
                }
            }
        }
        BookScreen screen = new BookScreen(data, view, state, guide);
        screen.setLessons(new AnalyzerLesson(), new NetworkLesson());
        screen.registerLesson("capacity", new CapacityLesson(screen));
        screen.registerLesson("signals", new SignalLesson(screen));
        DisplayLesson displays = new DisplayLesson(screen);
        screen.registerLesson("displays", displays);
        ReactorIllustration scene = new ReactorIllustration();
        for (ReactorLesson.Chapter chapter : ReactorLesson.Chapter.values())
            screen.registerLesson(chapter.name(), new ReactorLesson(screen, chapter, scene));
        CoolingScene plant = new CoolingScene();
        screen.registerLesson("stability", new StabilityLesson(screen, scene, displays));
        screen.registerLesson("output", new PowerLesson(screen, scene, plant));
        screen.registerLesson("service", new MaintenanceLesson(screen, scene));
        screen.registerLesson("refuel", new RefuelLesson(screen, scene));
        screen.registerLesson("incidents", new IncidentLesson(screen, scene));
        Troubleshooting faults = new Troubleshooting(screen);
        screen.registerSpread("faults", faults::draw);
        Appendices table = new Appendices(screen);
        if (shot != null && state.page.equals("appendices")) {
            int tab = state.lessonSteps.getOrDefault("appendices", 0);
            if (tab >= 0 && tab < Appendices.Tab.values().length)
                table.select(Appendices.Tab.values()[tab]);
            if (shot.endsWith("_last"))
                table.previewLastPage();
            if (shot.endsWith("_search")) {
                for (char c : "$ctemp".toCharArray())
                    table.key(c, 0);
                if (table.resultCount() != 1)
                    throw new IllegalStateException("Monitor search failed");
            }
        }
        screen.registerLesson("fuel", new FuelLesson(screen, scene, table));
        screen.registerLesson("shutdown", new ShutdownLesson(screen, scene));
        screen.registerLesson("launch", new StartupLesson(screen, scene));
        for (CoolingLesson.Chapter chapter : CoolingLesson.Chapter.values())
            screen.registerLesson(chapter.name(), new CoolingLesson(screen, chapter, plant, scene, table));
        return screen;
    }
}
