package fun.aloyenz.stfr.network;

import java.util.function.ToIntFunction;

/** Dense protocol IDs are independent of enum declaration order. */
public final class WireIds {

    private WireIds() {
    }

    public static <T> T[] index(T[] values, ToIntFunction<T> id, int limit) {
        if (values.length > limit)
            throw new IllegalArgumentException("Too many protocol values");
        T[] result = values.clone();
        for (T value : values) {
            int key = id.applyAsInt(value);
            if (key < 0 || key >= result.length)
                throw new IllegalArgumentException("Invalid ID for " + value);
            result[key] = value;
        }
        for (T value : values)
            if (result[id.applyAsInt(value)] != value)
                throw new IllegalArgumentException("Duplicate ID for " + value);
        return result;
    }
}
