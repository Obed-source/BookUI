package dev.bookui.spigot;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import dev.bookui.Dialogs;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.Player;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.Arrays;
import java.util.Optional;
import java.util.function.BiConsumer;

/**
 * Dialogs in Spigot (1.21.6+): the game reads them from JSON with its own reader, which is what the API does too, but
 * without going through its chat classes. The names inside the game change with every version: things are found by type.
 */
final class SpigotDialogs implements Dialogs {

    private final SpigotPlatform platform;
    private final Object reader, ops;
    private final Method read, result, direct, show;

    SpigotDialogs(SpigotPlatform platform, String craft) throws ReflectiveOperationException {
        this.platform = platform;
        Class<?> dialog = Class.forName("net.minecraft.server.dialog.Dialog"), holder = Class.forName("net.minecraft.core.Holder"),
                codec = Class.forName("com.mojang.serialization.Codec"), dynamic = Class.forName("com.mojang.serialization.DynamicOps");
        java.lang.reflect.Field f = Arrays.stream(dialog.getDeclaredFields()).filter(x -> x.getType() == codec && x.getGenericType() instanceof ParameterizedType t
                && t.getActualTypeArguments()[0] == dialog).findFirst().orElseThrow(() -> new NoSuchFieldException("the reader of dialogs"));
        reader = f.get(null);
        read = Class.forName("com.mojang.serialization.Decoder").getMethod("parse", dynamic, Object.class);
        result = Class.forName("com.mojang.serialization.DataResult").getMethod("getOrThrow");
        Object registries = Class.forName(craft + ".CraftRegistry").getMethod("getMinecraftRegistry").invoke(null);
        Object plain = Class.forName("com.mojang.serialization.JsonOps").getField("INSTANCE").get(null);
        Method with = Arrays.stream(Class.forName("net.minecraft.core.IRegistryCustom").getMethods())
                .filter(m -> !Modifier.isStatic(m.getModifiers()) && m.getParameterCount() == 1 && m.getParameterTypes()[0] == dynamic && dynamic.isAssignableFrom(m.getReturnType()))
                .findFirst().orElseThrow(() -> new NoSuchMethodException("the registries of dialogs"));
        ops = with.invoke(registries, plain);
        direct = Arrays.stream(holder.getDeclaredMethods()).filter(m -> Modifier.isStatic(m.getModifiers()) && Modifier.isPublic(m.getModifiers())
                && m.getReturnType() == holder && m.getParameterCount() == 1 && m.getParameterTypes()[0] == Object.class)
                .findFirst().orElseThrow(() -> new NoSuchMethodException("the holder of dialogs"));
        show = Class.forName(craft + ".entity.CraftPlayer").getDeclaredMethod("showDialog", holder);
        show.setAccessible(true);
    }

    @Override
    public Object action(BiConsumer<Player, String> run) {
        JsonObject o = new JsonObject();
        o.addProperty("type", "minecraft:dynamic/custom");
        o.addProperty("id", CustomClicks.SPACE + ":" + CustomClicks.PATH + platform.remember(run));
        return o;
    }

    private JsonObject button(Button b) {
        JsonObject o = new JsonObject();
        o.add("label", platform.tree(b.label()));
        o.add("tooltip", platform.tree(b.tooltip()));
        o.addProperty("width", b.width());
        o.add("action", (JsonElement) b.action());
        return o;
    }

    @Override
    public Object dialog(Component body, int width, boolean escape, Field field, Button first, Button second) {
        JsonObject text = new JsonObject(), o = new JsonObject();
        text.addProperty("type", "minecraft:plain_message");
        text.add("contents", platform.tree(body));
        text.addProperty("width", width);
        o.addProperty("type", second == null ? "minecraft:notice" : "minecraft:confirmation");
        o.addProperty("title", "");
        o.addProperty("can_close_with_escape", escape);
        o.addProperty("pause", false);
        o.addProperty("after_action", "none");             // the server replaces or closes the dialog itself
        o.add("body", text);
        if (field != null) {
            JsonObject in = new JsonObject();
            in.addProperty("type", "minecraft:text");
            in.addProperty("key", FIELD);
            in.add("label", platform.tree(field.label()));
            in.addProperty("label_visible", false);
            in.addProperty("width", field.width());
            in.addProperty("max_length", field.max());
            in.addProperty("initial", field.initial());
            JsonArray all = new JsonArray();
            all.add(in);
            o.add("inputs", all);
        }
        if (second == null) o.add("action", button(first));
        else {
            o.add("yes", button(first));
            o.add("no", button(second));
        }
        return call(direct, null, call(result, call(read, reader, ops, o)));
    }

    @Override
    public void show(Player player, Object dialog) {
        call(show, player, dialog);
    }

    @Override
    public void close(Player player) {
        player.clearDialog();
    }

    private static Object call(Method m, Object on, Object... args) {
        try {
            return m.invoke(on, args);
        } catch (InvocationTargetException e) {
            throw new IllegalStateException(Optional.ofNullable(e.getCause()).orElse(e));
        } catch (IllegalAccessException e) {
            throw new IllegalStateException(e);
        }
    }
}
