package fun.aloyenz.stfr.client.render.monitor;

import static org.junit.jupiter.api.Assertions.*;

import java.util.Arrays;
import java.util.List;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.control.StfrCoreComposition.Component;
import fun.aloyenz.stfr.reactor.control.StfrCoreComposition.Entry;

final class StfrCompositionSegmentsTest {

    @Test
    void groupsTinyAmountsWithoutLosingTheirQuantity() {
        List<StfrCompositionSegments.Segment> segments = StfrCompositionSegments
                .build(Arrays.asList(new Entry(Component.HYDROGEN, 1), new Entry(Component.DEUTERIUM, 99)));
        assertEquals(2, segments.size());
        assertEquals(Component.DEUTERIUM, segments.get(0).entry.component);
        assertNull(segments.get(1).entry);
        assertEquals(1, segments.get(1).amount);
    }

    @Test
    void overflowingLegendKeepsThreeNamedComponentsAndARemainder() {
        List<StfrCompositionSegments.Segment> segments = StfrCompositionSegments.build(Arrays.asList(
                new Entry(Component.DEUTERIUM, 40), new Entry(Component.TRITIUM, 30), new Entry(Component.HELIUM3, 20),
                new Entry(Component.BORON11, 10), new Entry(Component.LITHIUM6, .001)));
        assertEquals(4, segments.size());
        assertNull(segments.get(3).entry);
        assertEquals(10.001, segments.get(3).amount, 1E-12);
        assertEquals(100.001, segments.stream().mapToDouble(s -> s.amount).sum(), 1E-12);
    }

    @Test
    void fourReadableComponentsNeedNoOtherCategory() {
        List<StfrCompositionSegments.Segment> segments = StfrCompositionSegments
                .build(Arrays.asList(new Entry(Component.HYDROGEN, 1), new Entry(Component.DEUTERIUM, 1),
                        new Entry(Component.HELIUM3, 1), new Entry(Component.TRITIUM, 1)));
        assertEquals(4, segments.size());
        assertTrue(segments.stream().allMatch(s -> s.entry != null));
        assertTrue(StfrCompositionSegments.build(Arrays.asList(new Entry(Component.HYDROGEN, 0))).isEmpty());
    }
}
