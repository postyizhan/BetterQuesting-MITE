package com.github.postyizhan.betterquesting.api2.client.gui.editors;

import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Registry of rich-text editor macros and actions keyed by {@link ResourceKey} (never
 * {@code ResourceLocation}).
 */
public class TextEditorActionRegistry {
    private static final Map<ResourceKey, TextEditorAction> ACTIONS = new LinkedHashMap<>();

    static {
        register(ResourceKey.parse("betterquesting:hyperlink"),
            new TextEditorMacro("betterquesting.editor.macro.hyperlink", "[url]", "[/url]"));
        register(ResourceKey.parse("betterquesting:warning"),
            new TextEditorMacro("betterquesting.editor.macro.warning", "[warn]", "[/warn]"));
        register(ResourceKey.parse("betterquesting:note"),
            new TextEditorMacro("betterquesting.editor.macro.note", "[note]", "[/note]"));
        register(ResourceKey.parse("betterquesting:quest_title"),
            new TextEditorMacro("betterquesting.editor.macro.quest_title", "[quest]", "[/quest]"));
        register(ResourceKey.parse("betterquesting:quest_link"),
            new TextEditorMacro("betterquesting.editor.macro.quest_link", "[questlink]", "[/questlink]"));
        register(ResourceKey.parse("betterquesting:item_name"),
            new TextEditorMacro("betterquesting.editor.macro.item_name", "[item]", "[/item]"));
        register(ResourceKey.parse("betterquesting:fluid_name"),
            new TextEditorMacro("betterquesting.editor.macro.fluid_name", "[fluid]", "[/fluid]"));
        register(ResourceKey.parse("betterquesting:hex_color"),
            new TextEditorAction("betterquesting.editor.action.hex_color",
                context -> context.openColorPicker("betterquesting.editor.color_picker.hex", false)));
        register(ResourceKey.parse("betterquesting:rainbow"),
            new TextEditorAction("betterquesting.editor.action.rainbow", context -> context.applyFormatting("&q")));
        register(ResourceKey.parse("betterquesting:wave"),
            new TextEditorAction("betterquesting.editor.action.wave", context -> context.applyFormatting("&z")));
        register(ResourceKey.parse("betterquesting:flip"),
            new TextEditorAction("betterquesting.editor.action.flip", context -> context.applyFormatting("&v")));
        register(ResourceKey.parse("betterquesting:gradient"),
            new TextEditorAction("betterquesting.editor.action.gradient",
                context -> context.openColorPicker("betterquesting.editor.color_picker.gradient", true)));
        register(ResourceKey.parse("betterquesting:clear_format"),
            new TextEditorAction("betterquesting.editor.action.clear_format",
                TextEditorActionContext::clearFormatting));
    }

    private TextEditorActionRegistry() {
    }

    public static synchronized void register(ResourceKey id, TextEditorAction action) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(action, "action");
        if (ACTIONS.containsKey(id)) {
            throw new IllegalArgumentException("Text editor action is already registered: " + id);
        }
        ACTIONS.put(id, action);
    }

    public static synchronized List<TextEditorAction> getAll() {
        return Collections.unmodifiableList(new ArrayList<>(ACTIONS.values()));
    }
}
