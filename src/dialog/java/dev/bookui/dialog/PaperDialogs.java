package dev.bookui.dialog;

import dev.bookui.BookUIPlugin;
import dev.bookui.Dialogs;
import io.papermc.paper.dialog.Dialog;
import io.papermc.paper.registry.data.dialog.ActionButton;
import io.papermc.paper.registry.data.dialog.DialogBase;
import io.papermc.paper.registry.data.dialog.action.DialogAction;
import io.papermc.paper.registry.data.dialog.body.DialogBody;
import io.papermc.paper.registry.data.dialog.input.DialogInput;
import io.papermc.paper.registry.data.dialog.type.DialogType;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickCallback;
import org.bukkit.entity.Player;

import java.time.Duration;
import java.util.List;
import java.util.function.BiConsumer;

/** Dialogs with Paper's API (1.21.7+). */
public final class PaperDialogs implements Dialogs {

    private static final ClickCallback.Options FOREVER =
            ClickCallback.Options.builder().uses(ClickCallback.UNLIMITED_USES).lifetime(Duration.ofDays(365)).build();
    private final BookUIPlugin plugin;

    public PaperDialogs(BookUIPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public Object action(BiConsumer<Player, String> run) {
        return DialogAction.customClick((view, audience) -> {
            String typed = view.getText(FIELD);
            if (audience instanceof Player p) plugin.tasks().later(p, () -> run.accept(p, typed));
        }, FOREVER);
    }

    private static ActionButton button(Button b) {
        return ActionButton.builder(b.label()).width(b.width()).tooltip(b.tooltip()).action((DialogAction) b.action()).build();
    }

    @Override
    public Object dialog(Component body, int width, boolean escape, Field field, Button first, Button second) {
        DialogBase base = DialogBase.builder(Component.empty()).canCloseWithEscape(escape).pause(false)
                .afterAction(DialogBase.DialogAfterAction.NONE)   // the server replaces or closes the dialog itself
                .body(List.of(DialogBody.plainMessage(body, width)))
                .inputs(field == null ? List.of() : List.of(DialogInput.text(FIELD, field.label()).labelVisible(false)
                        .width(field.width()).maxLength(field.max()).initial(field.initial()).build()))
                .build();
        DialogType type = second == null ? DialogType.notice(button(first)) : DialogType.confirmation(button(first), button(second));
        return Dialog.create(f -> f.empty().base(base).type(type));
    }

    @Override
    public void show(Player player, Object dialog) {
        player.showDialog((Dialog) dialog);
    }

    @Override
    public void close(Player player) {
        player.closeDialog();
    }
}
