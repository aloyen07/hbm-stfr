package fun.aloyenz.stfr.book.lesson;

import fun.aloyenz.stfr.tile.fluid.TileEntityFuelSlot;

/** Local only. A moving capsule cannot accept another click. */
final class CapsuleExchange {

    enum Phase {

        LOCKED,
        RELEASED,
        OUT,
        EMPTY,
        IN,
        SEATED,
        DONE
    }
    Phase phase = Phase.LOCKED;
    int age;

    boolean moving() {
        return phase == Phase.OUT || phase == Phase.IN;
    }

    boolean online() {
        return phase == Phase.LOCKED || phase == Phase.DONE;
    }

    void reset() {
        phase = Phase.LOCKED;
        age = 0;
    }

    void advance() {
        if (moving() || phase == Phase.DONE)
            return;
        phase = switch (phase) {
            case LOCKED -> Phase.RELEASED;
            case RELEASED -> Phase.OUT;
            case EMPTY -> Phase.IN;
            case SEATED -> Phase.DONE;
            default -> throw new IllegalStateException();
        };
        age = 0;
    }

    void tick() {
        if (++age >= TileEntityFuelSlot.ANIMATION_TICKS && moving()) {
            phase = phase == Phase.OUT ? Phase.EMPTY : Phase.SEATED;
            age = 0;
        }
    }

    float slide() {
        float t = (float) age / TileEntityFuelSlot.ANIMATION_TICKS;
        return phase == Phase.OUT ? t : phase == Phase.IN ? 1 - t : 0;
    }
}
