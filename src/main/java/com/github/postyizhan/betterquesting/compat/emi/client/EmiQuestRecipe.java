package com.github.postyizhan.betterquesting.compat.emi.client;

import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsNone;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.utils.TextFormattingUtils;
import com.github.postyizhan.betterquesting.client.gui2.GuiHome;
import com.github.postyizhan.betterquesting.client.gui2.GuiQuest;
import com.github.postyizhan.betterquesting.client.gui2.GuiQuestLines;
import com.github.postyizhan.betterquesting.client.gui2.standard.ItemSpecResolver;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.github.postyizhan.betterquesting.compat.emi.QuestEmiRecipeData;
import com.github.postyizhan.betterquesting.compat.emi.QuestEmiRecipeData.InputEntry;
import com.github.postyizhan.betterquesting.compat.emi.QuestEmiRecipeData.OutputEntry;
import com.github.postyizhan.betterquesting.compat.emi.QuestEmiRecipeData.QuestRecipeEntry;
import com.github.postyizhan.betterquesting.core.BetterQuestingConstants;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiRecipeCategory;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.widget.Bounds;
import dev.emi.emi.api.widget.SlotWidget;
import dev.emi.emi.api.widget.Widget;
import dev.emi.emi.api.widget.WidgetHolder;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.EnumChatFormatting;
import net.minecraft.FontRenderer;
import net.minecraft.GuiScreen;
import net.minecraft.ItemStack;
import net.minecraft.Minecraft;
import net.minecraft.ResourceLocation;
import org.lwjgl.opengl.GL11;
import shims.java.net.minecraft.client.gui.DrawContext;
import shims.java.net.minecraft.text.Text;

/**
 * EMI recipe renderer for a single quest, matching upstream
 * {@code bq_standard.integration.nei.QuestRecipeHandler} layout (166x105 with two 4x4 grids
 * and a centered underlined clickable quest title).
 */
public final class EmiQuestRecipe implements EmiRecipe {
    public static final int WIDTH = 166;
    public static final int HEIGHT = 105;
    private static final int SLOT_SIZE = 18;
    private static final int INPUT_X = 3;
    private static final int OUTPUT_X = 93;
    private static final int GRID_Y = 29;
    private static final int TITLE_COLOR = 0x000000;
    private static final int TITLE_HOVER_COLOR = 0xA87A5E;
    private static final ResourceLocation BACKGROUND =
        new ResourceLocation("bq_standard", "textures/gui/nei.png", false);

    private final EmiRecipeCategory category;
    private final QuestRecipeEntry entry;
    private final ResourceLocation id;
    private final List<ResolvedInput> resolvedInputs;
    private final List<ResolvedOutput> resolvedOutputs;
    private final List<EmiIngredient> inputs;
    private final List<EmiStack> outputs;

    private record ResolvedInput(EmiStack stack, boolean optional) {
    }

    private record ResolvedOutput(EmiStack stack, boolean choice) {
    }

    public EmiQuestRecipe(EmiRecipeCategory category, QuestRecipeEntry entry) {
        this.category = category;
        this.entry = entry;
        this.id = new ResourceLocation(
            BetterQuestingConstants.MOD_ID,
            "quest/" + entry.questId().toString().replace("-", ""),
            false);

        List<ResolvedInput> rInputs = new ArrayList<>();
        List<EmiIngredient> inIngredients = new ArrayList<>();
        for (InputEntry input : entry.inputs()) {
            EmiStack stack = resolveStack(input);
            if (stack != null && !stack.isEmpty()) {
                rInputs.add(new ResolvedInput(stack, input.optional()));
                inIngredients.add(stack);
            }
        }
        this.resolvedInputs = Collections.unmodifiableList(rInputs);
        this.inputs = Collections.unmodifiableList(inIngredients);

        List<ResolvedOutput> rOutputs = new ArrayList<>();
        List<EmiStack> outStacks = new ArrayList<>();
        for (OutputEntry output : entry.outputs()) {
            EmiStack stack = resolveStack(output);
            if (stack != null && !stack.isEmpty()) {
                rOutputs.add(new ResolvedOutput(stack, output.choice()));
                outStacks.add(stack);
            }
        }
        this.resolvedOutputs = Collections.unmodifiableList(rOutputs);
        this.outputs = Collections.unmodifiableList(outStacks);
    }

    private static EmiStack resolveStack(InputEntry input) {
        BigItemStack resolved = ItemSpecResolver.resolveItem(input.spec());
        return toEmiStack(resolved);
    }

    private static EmiStack resolveStack(OutputEntry output) {
        BigItemStack resolved = ItemSpecResolver.resolveItem(output.spec());
        return toEmiStack(resolved);
    }

    private static EmiStack toEmiStack(BigItemStack resolved) {
        if (resolved == null) {
            return null;
        }
        ItemStack base = resolved.getBaseStack();
        if (base == null || base.getItem() == null) {
            return null;
        }
        return EmiStack.of(base, Math.max(1, resolved.stackSize));
    }

    public boolean hasDisplayableStacks() {
        return !inputs.isEmpty() || !outputs.isEmpty();
    }

    @Override
    public EmiRecipeCategory getCategory() {
        return category;
    }

    @Override
    public ResourceLocation getId() {
        return id;
    }

    @Override
    public List<EmiIngredient> getInputs() {
        return inputs;
    }

    @Override
    public List<EmiStack> getOutputs() {
        return outputs;
    }

    @Override
    public int getDisplayWidth() {
        return WIDTH;
    }

    @Override
    public int getDisplayHeight() {
        return HEIGHT;
    }

    @Override
    public void addWidgets(WidgetHolder widgets) {
        widgets.addTexture(BACKGROUND, 0, 0, WIDTH, HEIGHT, 0, 0);
        widgets.add(new QuestTitleWidget(entry));

        for (int i = 0; i < resolvedInputs.size() && i < QuestEmiRecipeData.MAX_SLOTS; i++) {
            ResolvedInput input = resolvedInputs.get(i);
            int x = INPUT_X + (i % QuestEmiRecipeData.GRID_X_COUNT) * SLOT_SIZE;
            int y = GRID_Y + (i / QuestEmiRecipeData.GRID_X_COUNT) * SLOT_SIZE;
            SlotWidget slot = widgets.addSlot(input.stack(), x, y).drawBack(false);
            if (input.optional()) {
                slot.appendTooltip(Text.translatable("bq_standard.task.optional_retrieval"));
            }
        }

        for (int i = 0; i < resolvedOutputs.size() && i < QuestEmiRecipeData.MAX_SLOTS; i++) {
            ResolvedOutput output = resolvedOutputs.get(i);
            int x = OUTPUT_X + (i % QuestEmiRecipeData.GRID_X_COUNT) * SLOT_SIZE;
            int y = GRID_Y + (i / QuestEmiRecipeData.GRID_X_COUNT) * SLOT_SIZE;
            SlotWidget slot = widgets.addSlot(output.stack(), x, y).drawBack(false).recipeContext(this);
            if (output.choice()) {
                slot.appendTooltip(Text.translatable("bq_standard.reward.choice"));
            }
        }
    }

    static List<String> clampTitleLines(List<String> lines, FontRenderer font, int maxWidth) {
        return TitleClamp.clampTitleLines(lines, font::getStringWidth, maxWidth);
    }

    /**
     * Pure-Java title clamping helper kept free of EMI references so headless unit tests can
     * exercise it without EMI on {@code testRuntimeClasspath}.
     */
    static final class TitleClamp {
        private static final int MAX_LINES = 2;
        private static final String ELLIPSIS = "...";

        private TitleClamp() {
        }

        static List<String> clampTitleLines(List<String> lines, ToIntFunction<String> widthFn, int maxWidth) {
            if (lines == null || lines.isEmpty()) {
                return List.of();
            }
            if (lines.size() <= MAX_LINES) {
                return lines;
            }
            String first = lines.get(0);
            String second = truncateWithEllipsis(lines.get(1), widthFn, maxWidth);
            return List.of(first, second);
        }

        static String truncateWithEllipsis(String line, ToIntFunction<String> widthFn, int maxWidth) {
            if (widthFn.applyAsInt(ELLIPSIS) > maxWidth) {
                return "";
            }
            String base = stripTrailingFormatPrefix(line == null ? "" : line.stripTrailing());
            String candidate = base + ELLIPSIS;
            while (!base.isEmpty() && widthFn.applyAsInt(candidate) > maxWidth) {
                base = stripTrailingFormatPrefix(base.substring(0, base.length() - 1).stripTrailing());
                candidate = base + ELLIPSIS;
            }
            return candidate;
        }

        private static String stripTrailingFormatPrefix(String value) {
            while (value.endsWith("\u00a7")) {
                value = value.substring(0, value.length() - 1).stripTrailing();
            }
            return value;
        }
    }

    private static final class QuestTitleWidget extends Widget {
        private final QuestRecipeEntry entry;
        private final String displayTitle;
        private Bounds bounds = new Bounds(0, 16, WIDTH, 10);

        private QuestTitleWidget(QuestRecipeEntry entry) {
            this.entry = entry;
            this.displayTitle = EnumChatFormatting.UNDERLINE + TextFormattingUtils.stripFormatting(entry.title());
        }

        @Override
        public Bounds getBounds() {
            return bounds;
        }

        @Override
        @SuppressWarnings("unchecked")
        public void render(DrawContext draw, int mouseX, int mouseY, float delta) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null || mc.fontRenderer == null) {
                return;
            }
            FontRenderer font = mc.fontRenderer;
            int lineSpace = font.FONT_HEIGHT + 1;
            List<String> lines = clampTitleLines(font.listFormattedStringToWidth(displayTitle, WIDTH), font, WIDTH);
            if (lines.isEmpty()) {
                return;
            }
            int maxWidth = 0;
            for (String line : lines) {
                int w = font.getStringWidth(line);
                if (w > maxWidth) {
                    maxWidth = w;
                }
            }
            int startY = Math.max(2, 16 - (lines.size() - 1) * lineSpace);
            int height = font.FONT_HEIGHT + (lines.size() - 1) * lineSpace;
            bounds = new Bounds(WIDTH / 2 - maxWidth / 2 - 1, startY, maxWidth + 2, height + 1);
            int color = bounds.contains(mouseX, mouseY) ? TITLE_HOVER_COLOR : TITLE_COLOR;

            int y = startY;
            for (String line : lines) {
                int x = (WIDTH - font.getStringWidth(line)) / 2;
                font.drawString(line, x, y, color, false);
                y += lineSpace;
            }
            GL11.glColor4f(1F, 1F, 1F, 1F);
        }

        @Override
        public boolean mouseClicked(int mouseX, int mouseY, int button) {
            if (button != 0 || !bounds.contains(mouseX, mouseY)) {
                return false;
            }
            openQuestScreen(entry);
            return true;
        }

        private static void openQuestScreen(QuestRecipeEntry entry) {
            Minecraft mc = Minecraft.getMinecraft();
            if (mc == null) {
                return;
            }
            GuiScreen parentScreen;
            if (GuiHome.bookmark instanceof GuiQuest && BQ_Settings.useBookmark) {
                parentScreen = ((GuiScreenCanvas) GuiHome.bookmark).parent;
            } else if (GuiHome.bookmark instanceof GuiScreenCanvas && BQ_Settings.useBookmark) {
                parentScreen = GuiHome.bookmark;
            } else {
                parentScreen = ThemeRegistry.INSTANCE.getGui(PresetGUIs.HOME, GArgsNone.NONE);
                if (parentScreen == null) {
                    parentScreen = new GuiHome(null);
                }
                if (BQ_Settings.useBookmark && BQ_Settings.skipHome) {
                    parentScreen = new GuiQuestLines(parentScreen);
                }
            }

            GuiQuest toDisplay = new GuiQuest(parentScreen, entry.questId());
            // Set only on toDisplay so Esc returns to EMI without mutating GuiHome.bookmark's chain.
            toDisplay.setDirectPreviousScreen(mc.currentScreen);
            GuiScreenCanvas.openScreen(toDisplay);
            if (BQ_Settings.useBookmark) {
                GuiHome.bookmark = toDisplay;
            }
        }
    }
}
