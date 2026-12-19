package fun.aloyenz.stfr.book.lesson;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import fun.aloyenz.stfr.reactor.composite.CompositeRegistry;

class OperationBookTest {

    @Test
    void ddPeakAndDirectOutput() {
        assertEquals(1, OperationModel.peakFraction(31.5), .001);
        assertTrue(OperationModel.peakFraction(18) < OperationModel.peakFraction(31.5));
        assertTrue(OperationModel.peakFraction(44) < OperationModel.peakFraction(31.5));
        var catalog = CompositeRegistry.current();
        long output = OperationModel.direct(catalog);
        assertTrue(output > 0);
        assertEquals(output, OperationModel.direct(catalog));
    }

    @Test
    void exercisesHaveReachableSolutions() {
        assertTrue(OperationModel.pressure(90, 35) >= 5000);
        assertEquals(3000, OperationModel.pressure(50, 50));
        assertTrue(OperationModel.pressure(90, 60) < 5000);
        assertEquals(60, OperationModel.heat(80, 25));
        assertEquals(0, OperationModel.heat(80, 100));
        assertTrue(OperationModel.heat(80, 60) < 35);
    }
}
