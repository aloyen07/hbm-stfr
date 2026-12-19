package fun.aloyenz.stfr.client.render.monitor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import fun.aloyenz.stfr.reactor.control.StfrCoreComposition.Entry;

/** Four readable legend columns; retain every omitted quantity in the last segment. */
final class StfrCompositionSegments {

    private static final int MAX_LABELS = 4;
    private static final double MIN_SHARE = .06;
    private StfrCompositionSegments() {
    }

    static final class Segment {

        final Entry entry;
        final double amount;
        Segment(Entry entry, double amount) {
            this.entry = entry;
            this.amount = amount;
        }
    }

    static List<Segment> build(List<Entry> input) {
        List<Entry> entries = new ArrayList<>();
        for (Entry entry : input)
            if (Double.isFinite(entry.amount) && entry.amount > 0)
                entries.add(entry);
        entries.sort(
                Comparator.comparingDouble((Entry entry) -> entry.amount).reversed().thenComparing(entry -> entry.id));
        double total = 0;
        for (Entry entry : entries)
            total += entry.amount;
        int visible = 0;
        while (visible < entries.size() && visible < MAX_LABELS && entries.get(visible).amount / total >= MIN_SHARE)
            visible++;
        boolean grouped = visible < entries.size();
        if (grouped)
            visible = Math.min(visible, MAX_LABELS - 1);
        List<Segment> segments = new ArrayList<>();
        for (int i = 0; i < visible; i++)
            segments.add(new Segment(entries.get(i), entries.get(i).amount));
        if (grouped) {
            double remainder = 0;
            for (int i = visible; i < entries.size(); i++)
                remainder += entries.get(i).amount;
            segments.add(new Segment(null, remainder));
        }
        return segments;
    }
}
