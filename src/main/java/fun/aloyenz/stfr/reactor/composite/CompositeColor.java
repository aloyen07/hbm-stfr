package fun.aloyenz.stfr.reactor.composite;

import java.lang.reflect.Type;
import java.util.Locale;

import com.google.gson.*;

/** Human-readable RGB colors, with integer input retained for existing files. */
public final class CompositeColor implements JsonSerializer<Integer>, JsonDeserializer<Integer> {

    @Override
    public JsonElement serialize(Integer value, Type type, JsonSerializationContext context) {
        return new JsonPrimitive(String.format(Locale.ROOT, "#%06X", value));
    }

    @Override
    public Integer deserialize(JsonElement value, Type type, JsonDeserializationContext context) {
        String text = value.getAsString();
        try {
            return text.startsWith("#") && text.matches("#[0-9a-fA-F]{6}")
                    ? Integer.parseInt(text.substring(1), 16)
                    : Integer.parseInt(text);
        } catch (NumberFormatException error) {
            throw new JsonParseException("Color must be #RRGGBB or an RGB integer: " + text, error);
        }
    }
}
