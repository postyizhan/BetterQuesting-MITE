package com.github.postyizhan.betterquesting.client.toolbox;

import com.github.postyizhan.betterquesting.api.client.toolbox.IToolboxTool;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.IScene;
import com.github.postyizhan.betterquesting.api2.client.gui.SceneController;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestLine;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopMessage;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.GuiColorStatic;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsNBT;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.editors.designer.PanelToolController;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolComplete;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolCopy;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolDelete;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolFrame;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolGrab;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolIcon;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolLink;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolNew;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolOpen;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolRemove;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolReset;
import com.github.postyizhan.betterquesting.client.toolbox.tools.ToolboxToolScale;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.EnumChatFormatting;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;

/**
 * Main toolbox tab panel containing grid snap toggle, raw chapter NBT props button, 2-column grid
 * of all 12 tools, and zoom-to-fit button.
 */
public class PanelTabMain extends CanvasEmpty {
    private final CanvasQuestLine cvQuestLine;
    private final PanelToolController toolController;
    private final List<ToolEntry> toolEntries = new ArrayList<>();

    public PanelTabMain(IGuiRect rect, CanvasQuestLine cvQuestLine, PanelToolController toolController) {
        super(rect);
        this.cvQuestLine = cvQuestLine;
        this.toolController = toolController;
    }

    @Override
    public void initPanel() {
        super.initPanel();

        int w = getTransform().getWidth();
        int colW = w / 2;
        IGuiColor tCol = new GuiColorStatic(0xFF000000);

        this.addPanel(
            new PanelButton(new GuiRectangle(0, 0, colW, 16, 0), -1, "" + ToolboxTabMain.INSTANCE.getSnapValue()) {
                @Override
                public void onButtonClick() {
                    ToolboxTabMain.INSTANCE.toggleSnap();
                    this.setText("" + ToolboxTabMain.INSTANCE.getSnapValue());
                }
            }.setIcon(PresetIcon.ICON_GRID.getTexture())
                .setTextShadow(false)
                .setTextHighlight(tCol, tCol, tCol)
                .setTooltip(makeToolTip(
                    QuestTranslation.translate("betterquesting.toolbox.tool.snap.name"),
                    QuestTranslation.translate("betterquesting.toolbox.tool.snap.desc"))));

        this.addPanel(
            new PanelButton(new GuiRectangle(colW, 0, colW, 16, 0), -1, "") {
                @Override
                public void onButtonClick() {
                    IQuestLine line = cvQuestLine.getQuestLine();
                    if (line == null) return;
                    UUID lineId = cvQuestLine.getQuestLineId();
                    Minecraft mc = Minecraft.getMinecraft();
                    GuiScreen parent = mc == null ? null : mc.currentScreen;
                    NBTTagCompound chapterNbt = line.writeToNBT(new NBTTagCompound(), false);
                    GuiScreen editor = ThemeRegistry.INSTANCE.getGui(
                        PresetGUIs.EDIT_NBT,
                        new GArgsNBT<NBTBase>(parent, chapterNbt, edited -> {
                            if (edited instanceof NBTTagCompound compound) {
                                cvQuestLine.getViewContext().editChapterNbt(lineId, compound);
                            }
                        }, null));
                    if (editor != null) {
                        GuiScreenCanvas.openScreen(editor);
                    } else {
                        IScene scene = SceneController.getActiveScene();
                        if (scene != null) {
                            scene.openPopup(
                                new PopMessage(QuestTranslation.translate("betterquesting.msg.editor_unavailable")));
                        }
                    }
                }
            }.setIcon(PresetIcon.ICON_PROPS.getTexture())
                .setTooltip(makeToolTip(
                    QuestTranslation.translate("betterquesting.toolbox.tool.raw.name"),
                    QuestTranslation.translate("betterquesting.toolbox.tool.raw.desc"))));

        buildToolEntries();
        final List<PanelButtonStorage<IToolboxTool>> toolBtns = new ArrayList<>();
        IToolboxTool currentActive = toolController.getActiveTool();

        for (int i = 0; i < toolEntries.size(); i++) {
            ToolEntry entry = toolEntries.get(i);
            IToolboxTool tool = (currentActive != null && currentActive.getClass() == entry.tool.getClass())
                ? currentActive
                : entry.tool;
            int x = (i % 2) * colW;
            int y = (i / 2) * 16 + 24;
            PanelButtonStorage<IToolboxTool> btn = new PanelButtonStorage<>(
                new GuiRectangle(x, y, colW, 16, 0),
                -1,
                "",
                tool);
            btn.setActive(toolController.getActiveTool() != tool);
            btn.setIcon(entry.tex).setTooltip(entry.tt);
            btn.setCallback(value -> {
                toolController.setActiveTool(value);
                for (PanelButtonStorage<IToolboxTool> b : toolBtns) {
                    b.setActive(true);
                }
                btn.setActive(false);
            });
            toolBtns.add(btn);
            this.addPanel(btn);

            if (tool instanceof ToolboxToolOpen && toolController.getActiveTool() == null) {
                toolController.setActiveTool(tool);
                btn.setActive(false);
            }
        }

        this.addPanel(
            new PanelButton(
                new GuiRectangle(0, (toolEntries.size() / 2 + 1) * 16 + 24, colW, 16, 0),
                -1,
                "") {
                @Override
                public void onButtonClick() {
                    cvQuestLine.fitToWindow();
                }
            }.setIcon(PresetIcon.ICON_BOX_FIT.getTexture())
                .setTextShadow(false)
                .setTextHighlight(tCol, tCol, tCol)
                .setTooltip(makeToolTip(
                    QuestTranslation.translate("betterquesting.btn.zoom_fit"),
                    QuestTranslation.translate("betterquesting.btn.zoom_fit"))));
    }

    private void buildToolEntries() {
        toolEntries.clear();
        addTool(new ToolboxToolOpen(), PresetIcon.ICON_CURSOR.getTexture(), "open");
        addTool(new ToolboxToolNew(), PresetIcon.ICON_NEW.getTexture(), "new");
        addTool(new ToolboxToolGrab(), PresetIcon.ICON_GRAB.getTexture(), "grab");
        addTool(new ToolboxToolLink(), PresetIcon.ICON_LINK.getTexture(), "link");
        addTool(new ToolboxToolCopy(), PresetIcon.ICON_COPY.getTexture(), "copy");
        addTool(new ToolboxToolScale(), PresetIcon.ICON_SCALE.getTexture(), "scale");
        addTool(new ToolboxToolDelete(), PresetIcon.ICON_TRASH.getTexture(), "delete");
        addTool(new ToolboxToolRemove(), PresetIcon.ICON_NEGATIVE.getTexture(), "remove");
        addTool(new ToolboxToolComplete(), PresetIcon.ICON_TICK.getTexture(), "complete");
        addTool(new ToolboxToolReset(), PresetIcon.ICON_REFRESH.getTexture(), "reset");
        addTool(new ToolboxToolIcon(), PresetIcon.ICON_ITEM.getTexture(), "icon");
        addTool(new ToolboxToolFrame(), PresetIcon.ICON_NOTICE.getTexture(), "frame");
    }

    private void addTool(IToolboxTool tool, IGuiTexture tex, String key) {
        toolEntries.add(new ToolEntry(
            tool,
            tex,
            makeToolTip(
                QuestTranslation.translate("betterquesting.toolbox.tool." + key + ".name"),
                QuestTranslation.translate("betterquesting.toolbox.tool." + key + ".desc"))));
    }

    @SuppressWarnings("unchecked")
    private static List<String> makeToolTip(String title, String desc) {
        List<String> list = new ArrayList<>();
        list.add(title);
        Minecraft mc = Minecraft.getMinecraft();
        String grayDesc = EnumChatFormatting.GRAY + desc;
        if (mc != null && mc.fontRenderer != null) {
            list.addAll(mc.fontRenderer.listFormattedStringToWidth(grayDesc, 128));
        } else {
            list.add(grayDesc);
        }
        return list;
    }

    public List<IToolboxTool> getTools() {
        List<IToolboxTool> list = new ArrayList<>(toolEntries.size());
        for (ToolEntry entry : toolEntries) {
            list.add(entry.tool);
        }
        return list;
    }

    private static final class ToolEntry {
        private final IToolboxTool tool;
        private final IGuiTexture tex;
        private final List<String> tt;

        private ToolEntry(IToolboxTool tool, IGuiTexture tex, List<String> tt) {
            this.tool = tool;
            this.tex = tex;
            this.tt = tt;
        }
    }
}
