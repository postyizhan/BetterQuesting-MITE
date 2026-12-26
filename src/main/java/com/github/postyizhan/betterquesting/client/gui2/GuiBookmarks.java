package com.github.postyizhan.betterquesting.client.gui2;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestLine;
import com.github.postyizhan.betterquesting.api.util.UuidConverter;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.RenderUtils;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasQuestBookmarks;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopContextMenu;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.misc.QuestSearchEntry;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.EnumChatFormatting;
import net.minecraft.FontRenderer;
import net.minecraft.GuiScreen;
import net.minecraft.Minecraft;

/**
 * Bookmarks screen ported from upstream
 * {@code betterquesting.client.gui2.GuiBookmarks} (lines 33-169).
 */
public class GuiBookmarks extends GuiScreenCanvas {
    private final QuestViewContext viewContext;
    private Consumer<QuestSearchEntry> callback;
    private CanvasQuestBookmarks cvBookmarks;

    public GuiBookmarks(GuiScreen parent) {
        this(parent, QuestViewContext.live());
    }

    public GuiBookmarks(GuiScreen parent, QuestViewContext viewContext) {
        super(parent);
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    @Override
    public void initPanel() {
        super.initPanel();

        CanvasTextured cvBackground = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        CanvasEmpty cvInner = new CanvasEmpty(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(8, 8, 8, 8), 0));
        cvBackground.addPanel(cvInner);

        PanelButton btnExit = new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.back"));
        btnExit.setClickAction(b -> displayParent());
        cvInner.addPanel(btnExit);

        cvInner.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 0, 0, -16), 0),
            QuestTranslation.translate("betterquesting.gui.bookmarks")
        ).setAlignment(1).setColor(PresetColor.TEXT_MAIN.getColor()));

        cvBookmarks = new CanvasQuestBookmarks(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 32, 8, 24), 0),
            viewContext);
        cvBookmarks.setQuestOpenCallback(entry -> {
            acceptCallback(entry);
            GuiHome.bookmark = new GuiQuest(parent, entry.getQuest().getKey(), viewContext);
            openScreen(GuiHome.bookmark);
        });
        cvBookmarks.setQuestHighlightCallback(entry -> {
            displayParent();
            acceptCallback(entry);
        });
        cvInner.addPanel(cvBookmarks);
        cvInner.addPanel(createPopupMenu());

        PanelVScrollBar scDb = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-8, 32, 0, 24), 0));
        cvInner.addPanel(scDb);
        cvBookmarks.setScrollDriverY(scDb);
    }

    private CanvasEmpty createPopupMenu() {
        return new CanvasEmpty(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0)) {
            @Override
            public boolean onMouseClick(int mx, int my, int click) {
                if (click != 1 || cvBookmarks == null || !cvBookmarks.getTransform().contains(mx, my)) {
                    return false;
                }
                PanelButtonQuest btn = cvBookmarks.getButtonAt(mx, my);
                if (btn == null || btn.getStoredValue() == null) {
                    return false;
                }
                UUID questId = btn.getStoredValue().getKey();
                IQuest quest = btn.getStoredValue().getValue();
                Minecraft mc = Minecraft.getMinecraft();
                FontRenderer fr = mc == null ? null : mc.fontRenderer;
                boolean isBookmarked = viewContext.isBookmarked(questId);
                String pinText = QuestTranslation.translate(
                    isBookmarked ? "betterquesting.btn.unbookmark_quest" : "betterquesting.btn.bookmark_quest");
                String shareText = QuestTranslation.translate("betterquesting.btn.share_quest");
                String copyText = QuestTranslation.translate("betterquesting.btn.copy_quest");
                int maxWidth = fr == null ? 96 : Math.max(
                    RenderUtils.getStringWidth(pinText, fr),
                    Math.max(RenderUtils.getStringWidth(shareText, fr), RenderUtils.getStringWidth(copyText, fr)));

                PopContextMenu popup = new PopContextMenu(new GuiRectangle(mx, my, maxWidth + 24, 48), true);
                popup.addButton(pinText, null, () -> {
                    Map.Entry<UUID, IQuestLine> lineEntry = findLineFor(questId);
                    UUID lineId = lineEntry == null ? null : lineEntry.getKey();
                    String lineName = lineEntry == null ? "" : QuestTranslation.translateQuestLineName(lineEntry);
                    String title = QuestTranslation.translateQuestName(questId, quest);
                    boolean nowBookmarked = viewContext.toggleBookmark(questId, lineId, lineName, title);
                    btn.setBookmarked(nowBookmarked);
                    closePopup();
                    initGui();
                });

                popup.addButton(QuestTranslation.translate("betterquesting.btn.share_quest"), null, () -> {
                    if (mc != null && mc.thePlayer != null) {
                        mc.thePlayer.sendChatMessage("betterquesting.msg.sharequest:" + UuidConverter.encodeUuid(questId));
                    }
                    closePopup();
                });

                popup.addButton(QuestTranslation.translate("betterquesting.btn.copy_quest"), null, () -> {
                    String encoded = UuidConverter.encodeUuid(questId);
                    GuiScreen.setClipboardString(encoded);
                    if (mc != null && mc.thePlayer != null) {
                        mc.thePlayer.addChatMessage(QuestTranslation.translate("betterquesting.msg.copy_quest_copied"));
                        mc.thePlayer.addChatMessage("  " + EnumChatFormatting.AQUA + encoded);
                    }
                    closePopup();
                });

                openPopup(popup);
                return true;
            }
        };
    }

    private Map.Entry<UUID, IQuestLine> findLineFor(UUID questId) {
        for (Map.Entry<UUID, IQuestLine> lineEntry : viewContext.questLines()) {
            if (lineEntry.getValue().containsKey(questId)) {
                return lineEntry;
            }
        }
        return null;
    }

    public void setCallback(Consumer<QuestSearchEntry> callback) {
        this.callback = callback;
    }

    private void acceptCallback(QuestSearchEntry entry) {
        if (callback != null) {
            callback.accept(entry);
        }
    }
}
