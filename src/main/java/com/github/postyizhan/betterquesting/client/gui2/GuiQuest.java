package com.github.postyizhan.betterquesting.client.gui2;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.IQuestDatabase;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.INeedsRefresh;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IPanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.events.IPEventListener;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PanelEvent;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAnchor;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.TextureSizeHelper;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasEmpty;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.IGuiPanel;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelGeneric;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopContextMenu;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SimpleNoUVTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.editors.GuiQuestEditor;
import com.github.postyizhan.betterquesting.client.gui2.standard.ClientQuestPanelRegistry;
import com.github.postyizhan.betterquesting.client.util.GuiTextToggles;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.minecraft.GuiScreen;

/**
 * Quest detail screen ported from upstream {@code betterquesting.client.gui2.GuiQuest} (lines 68-770).
 * GTNH VendingMachine trade panel and M4 {@code GuiQuestEditor} button are omitted until available.
 */
public class GuiQuest extends GuiScreenCanvas implements IPEventListener, INeedsRefresh {
    private static final Pattern IMG_PATTERN = Pattern.compile("\\[img height=([1-9]\\d*)] *(.*?:.*?) *\\[/img]");
    private static final Map<UUID, ScrollPosition> SCROLL_POSITIONS = new HashMap<>();

    private final UUID questId;
    private final QuestViewContext viewContext;
    private final Map<Integer, Integer> choiceSelections = new HashMap<>();
    private final ScrollPosition scrollPosition;

    private IQuest quest;
    private CanvasEmpty cvInner;
    private CanvasScrolling csDesc;
    private CanvasScrolling csReward;
    private PanelVScrollBar paRewardScroll;
    private IGuiRect rectReward;
    private CanvasScrolling csTask;
    private PanelVScrollBar paTaskScroll;
    private IGuiRect rectTask;
    private PanelButton btnClaim;
    private PanelButton btnDetect;

    public GuiQuest(GuiScreen parent, UUID questId) {
        this(parent, questId, QuestViewContext.live());
    }

    public GuiQuest(GuiScreen parent, UUID questId, QuestViewContext viewContext) {
        super(parent);
        this.questId = questId;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
        this.scrollPosition = SCROLL_POSITIONS.computeIfAbsent(questId, ignored -> new ScrollPosition());
    }

    public static void resetSessionState() {
        SCROLL_POSITIONS.clear();
    }

    public static List<DescSegment> parseDescriptionSegments(String questText) {
        if (questText == null || questText.isEmpty()) {
            return List.of();
        }
        List<DescSegment> segments = new ArrayList<>();
        Matcher matcher = IMG_PATTERN.matcher(questText);
        int last = 0;
        while (matcher.find()) {
            if (matcher.start() > last) {
                segments.add(new DescSegment.Text(questText.substring(last, matcher.start())));
            }
            int imgHeight;
            try {
                imgHeight = Math.max(1, Integer.parseInt(matcher.group(1)));
            } catch (NumberFormatException ignored) {
                imgHeight = 16;
            }
            segments.add(new DescSegment.Image(ResourceKey.parse(matcher.group(2)), imgHeight));
            last = matcher.end();
        }
        if (last < questText.length()) {
            String trailing = questText.substring(last);
            if (!trailing.isBlank()) {
                segments.add(new DescSegment.Text(trailing));
            }
        }
        return segments;
    }

    @Override
    public void initPanel() {
        super.initPanel();

        this.quest = viewContext.questDatabase().get(questId);
        if (quest == null) {
            displayParent();
            return;
        }
        // Seed choiceSelections from any already-selected reward indices
        UUID viewer = viewContext.viewerId();
        for (DBEntry<IReward> entry : quest.getRewards().getEntries()) {
            if (entry.getValue() instanceof RewardChoice choice) {
                int sel = choice.getSelection(viewer);
                if (sel >= 0 && sel < choice.choices.size()) {
                    choiceSelections.putIfAbsent(entry.getID(), sel);
                }
            }
        }

        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);

        CanvasTextured cvBackground = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        cvBackground.addPanel(new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            GuiTextToggles.applyMonochromeIfEnabled(QuestTranslation.translateQuestName(questId, quest))
        ).setAlignment(1).setColor(PresetColor.TEXT_HEADER.getColor()));

        if (viewContext.canUserEdit()) {
            cvBackground.addPanel(new PanelButton(
                new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 100, 16, 0),
                0,
                QuestTranslation.translate("gui.back")));
            cvBackground.addPanel(new PanelButton(
                new GuiTransform(GuiAlign.BOTTOM_CENTER, 0, -16, 100, 16, 0),
                1,
                QuestTranslation.translate("betterquesting.btn.edit")));
        } else {
            cvBackground.addPanel(new PanelButton(
                new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
                0,
                QuestTranslation.translate("gui.back")));
        }

        PanelButton copyButton = new PanelButton(new GuiTransform(GuiAlign.TOP_LEFT, 16, 10, 16, 16, 0), 8, "");
        copyButton.setIcon(PresetIcon.ICON_COPY.getTexture());
        copyButton.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.btn.copy_description")));
        cvBackground.addPanel(copyButton);

        int btnOffset = 34;
        if (!getFilteredDependencies().isEmpty()) {
            PanelButton btnDeps = new PanelButton(new GuiTransform(GuiAlign.TOP_LEFT, btnOffset, 10, 16, 16, 0), 9, "");
            btnDeps.setIcon(PresetIcon.ICON_LEFT.getTexture());
            btnDeps.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.btn.view_dependencies")));
            cvBackground.addPanel(btnDeps);
            btnOffset += 18;
        }
        if (!getFilteredDependants().isEmpty()) {
            PanelButton btnDependants = new PanelButton(new GuiTransform(GuiAlign.TOP_LEFT, btnOffset, 10, 16, 16, 0), 10, "");
            btnDependants.setIcon(PresetIcon.ICON_RIGHT.getTexture());
            btnDependants.setTooltip(Collections.singletonList(QuestTranslation.translate("betterquesting.btn.view_dependants")));
            cvBackground.addPanel(btnDependants);
        }

        cvInner = new CanvasEmpty(new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(16, 32, 16, 24), 0));
        cvBackground.addPanel(cvInner);

        boolean hasRewards = quest.getRewards().size() > 0;
        refreshDescPanel(hasRewards);
        if (hasRewards) {
            btnClaim = new PanelButton(
                new GuiTransform(new GuiAnchor(0F, 1F, 0.5F, 1F), new GuiPadding(0, -16, 8, 0), 0),
                6,
                QuestTranslation.translate("betterquesting.btn.claim"));
            btnClaim.setActive(false);
            cvInner.addPanel(btnClaim);

            rectReward = new GuiTransform(new GuiAnchor(0F, 0.5F, 0.5F, 1F), new GuiPadding(0, 0, 8, 16), 0);
            rectReward.setParent(cvInner.getTransform());
            refreshRewardPanel();
        }

        btnDetect = new PanelButton(
            new GuiTransform(new GuiAnchor(0.5F, 1F, 1F, 1F), new GuiPadding(8, -16, 0, 0), 0),
            7,
            QuestTranslation.translate("betterquesting.btn.detect_submit"));
        btnDetect.setActive(false);
        cvInner.addPanel(btnDetect);

        rectTask = new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(8, 16, 0, 16), 0);
        rectTask.setParent(cvInner.getTransform());
        refreshTaskPanel();

        IGuiRect ls0 = new GuiTransform(GuiAlign.TOP_CENTER, 0, 0, 0, 0, 0);
        ls0.setParent(cvInner.getTransform());
        IGuiRect le0 = new GuiTransform(GuiAlign.BOTTOM_CENTER, 0, 0, 0, 0, 0);
        le0.setParent(cvInner.getTransform());
        cvInner.addPanel(new PanelLine(ls0, le0, PresetLine.GUI_DIVIDER.getLine(), 1, PresetColor.GUI_DIVIDER.getColor(), 1));

        updateButtons();
    }

    @Override
    public void refreshGui() {
        this.quest = viewContext.questDatabase().get(questId);
        if (quest == null || cvInner == null) {
            return;
        }
        saveScrollPositions();
        refreshTaskPanel();
        if (rectReward != null) {
            refreshRewardPanel();
        }
        updateButtons();
    }

    private void refreshDescPanel(boolean hasReward) {
        if (csDesc != null) {
            scrollPosition.descScrollY = csDesc.getScrollY();
            cvInner.removePanel(csDesc);
        }
        if (hasReward) {
            csDesc = new CanvasScrolling(
                new GuiTransform(new GuiAnchor(0F, 0F, 0.5F, 0.5F), new GuiPadding(0, 0, 16, 16), 0));
        } else {
            csDesc = new CanvasScrolling(new GuiTransform(GuiAlign.HALF_LEFT, new GuiPadding(0, 0, 16, 0), 0));
        }
        cvInner.addPanel(csDesc);

        String questText = QuestTranslation.translateQuestDescription(questId, quest);
        int y = 0;
        for (DescSegment segment : parseDescriptionSegments(questText)) {
            if (segment instanceof DescSegment.Text text) {
                PanelTextBox box = new PanelTextBox(
                    new GuiRectangle(0, y, Math.max(0, csDesc.getTransform().getWidth()), 0),
                    GuiTextToggles.applyMonochromeIfEnabled(text.value()),
                    true,
                    true);
                box.setColor(PresetColor.TEXT_MAIN.getColor());
                box.setQuestNavigator(this::navigateToQuest);
                csDesc.addCulledPanel(box, false);
                y += box.getTransform().getHeight();
            } else if (segment instanceof DescSegment.Image img) {
                IGuiRect dim = TextureSizeHelper.getDimension(img.texture());
                int containerW = Math.max(1, csDesc.getTransform().getWidth());
                int drawH = img.height();
                if (dim != null && dim.getWidth() > 0 && dim.getHeight() > 0) {
                    float sx = (float) containerW / dim.getWidth();
                    float sy = (float) drawH / dim.getHeight();
                    if (sx < sy) {
                        drawH = -Math.floorDiv(-(dim.getHeight() * containerW), dim.getWidth());
                    }
                }
                PanelGeneric imgPanel = new PanelGeneric(
                    new GuiRectangle(0, y + 2, containerW, drawH),
                    new SimpleNoUVTexture(img.texture(), dim).maintainAspect(true));
                csDesc.addCulledPanel(imgPanel, false);
                y += imgPanel.getTransform().getHeight() + 4;
            }
        }

        PanelVScrollBar paDescScroll = hasReward
            ? new PanelVScrollBar(new GuiTransform(GuiAlign.quickAnchor(GuiAlign.TOP_CENTER, GuiAlign.MID_CENTER), new GuiPadding(-16, 0, 8, 16), 0))
            : new PanelVScrollBar(new GuiTransform(GuiAlign.quickAnchor(GuiAlign.TOP_CENTER, GuiAlign.BOTTOM_CENTER), new GuiPadding(-16, 0, 8, 0), 0));
        cvInner.addPanel(paDescScroll);
        csDesc.setScrollDriverY(paDescScroll);
        paDescScroll.setEnabled(csDesc.getScrollBounds().getHeight() > 0);
        csDesc.setScrollY(scrollPosition.descScrollY);
        csDesc.updatePanelScroll();
    }

    private void refreshRewardPanel() {
        if (csReward != null) {
            scrollPosition.rewardScrollY = csReward.getScrollY();
            cvInner.removePanel(csReward);
        }
        if (paRewardScroll != null) {
            cvInner.removePanel(paRewardScroll);
        }
        csReward = new CanvasScrolling(new GuiTransform(
            new GuiAnchor(0F, 0.5F, 0.5F, 1F), new GuiPadding(0, 0, 16, 20), 0));
        cvInner.addPanel(csReward);

        int listW = Math.max(32, csReward.getTransform().getWidth());
        int yOffset = 0;
        Map.Entry<UUID, IQuest> entryRef = new AbstractMap.SimpleImmutableEntry<>(questId, quest);

        for (DBEntry<IReward> entry : quest.getRewards().getEntries()) {
            IReward reward = entry.getValue();
            if (reward == null) continue;
            PanelTextBox header = new PanelTextBox(
                new GuiRectangle(0, yOffset, listW, 14, 0),
                QuestTranslation.translate(reward.getUnlocalisedName())
            ).setAlignment(1).setColor(PresetColor.TEXT_HEADER.getColor());
            csReward.addPanel(header);
            yOffset += 14;

            IGuiPanel panel = ClientQuestPanelRegistry.createRewardPanel(
                new GuiRectangle(0, 0, listW, 32, 0),
                entryRef,
                entry.getID(),
                reward,
                viewContext,
                (rewardId, choiceIdx) -> {
                    choiceSelections.put(rewardId, choiceIdx);
                    updateButtons();
                });
            if (panel != null) {
                panel.initPanel();
                int contentH = Math.max(16, panel.getTransform().getHeight() - panel.getTransform().getY());
                CanvasEmpty wrapper = new CanvasEmpty(new GuiRectangle(0, yOffset, listW, contentH, 1));
                // Add wrapper to csReward FIRST so wrapper.initPanel() clears before panel is attached.
                csReward.addPanel(wrapper);
                wrapper.addPanel(panel);
                yOffset += contentH + 6;
            }
        }

        paRewardScroll = new PanelVScrollBar(new GuiTransform(
            GuiAlign.quickAnchor(GuiAlign.MID_CENTER, GuiAlign.BOTTOM_CENTER),
            new GuiPadding(-16, 0, 8, 20),
            0));
        cvInner.addPanel(paRewardScroll);
        csReward.setScrollDriverY(paRewardScroll);
        paRewardScroll.setEnabled(csReward.getScrollBounds().getHeight() > 0);
        csReward.setScrollY(scrollPosition.rewardScrollY);
        csReward.updatePanelScroll();
    }

    private void refreshTaskPanel() {
        if (csTask != null) {
            scrollPosition.taskScrollY = csTask.getScrollY();
            cvInner.removePanel(csTask);
        }
        if (paTaskScroll != null) {
            cvInner.removePanel(paTaskScroll);
        }
        csTask = new CanvasScrolling(new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(8, 0, 8, 20), 0));
        cvInner.addPanel(csTask);

        int listW = Math.max(32, csTask.getTransform().getWidth());
        int yOffset = 0;
        Map.Entry<UUID, IQuest> entryRef = new AbstractMap.SimpleImmutableEntry<>(questId, quest);
        List<DBEntry<ITask>> tasks = quest.getTasks().getEntries();
        boolean orLogic = quest.getProperty(NativeProps.LOGIC_TASK) == EnumLogic.OR;

        for (int i = 0; i < tasks.size(); i++) {
            DBEntry<ITask> entry = tasks.get(i);
            ITask task = entry.getValue();
            if (task == null) continue;

            PanelTextBox header = new PanelTextBox(
                new GuiRectangle(0, yOffset, listW, 12, 0),
                (i + 1) + ". " + QuestTranslation.translate(task.getUnlocalisedName())
            ).setAlignment(1).setColor(PresetColor.TEXT_HEADER.getColor());
            csTask.addPanel(header);
            yOffset += 12;

            IGuiPanel taskGui = ClientQuestPanelRegistry.createTaskPanel(
                new GuiRectangle(10, 10, Math.max(16, listW - 20), Math.max(32, csTask.getTransform().getHeight()), 0),
                entryRef,
                entry.getID(),
                task,
                viewContext);
            if (taskGui != null) {
                taskGui.initPanel();
                int contentH = Math.max(16, taskGui.getTransform().getHeight() - taskGui.getTransform().getY());
                int cardH = contentH + 20;
                CanvasTextured card = new CanvasTextured(
                    new GuiRectangle(0, yOffset, listW, cardH, 1),
                    PresetTexture.PANEL_MAIN.getTexture());
                // Add card to csTask FIRST so card.initPanel() clears before taskGui is attached.
                csTask.addPanel(card);
                card.addPanel(taskGui);
                yOffset += cardH + 6;
            }

            if (orLogic && i + 1 < tasks.size()) {
                csTask.addPanel(new PanelTextBox(
                    new GuiRectangle(0, yOffset, listW, 12, 0),
                    QuestTranslation.translate("betterquesting.gui.logic.or")
                ).setAlignment(1).setColor(PresetColor.TEXT_HIGHLIGHT.getColor()));
                yOffset += 14;
            }
        }

        paTaskScroll = new PanelVScrollBar(new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-8, 0, 0, 20), 0));
        cvInner.addPanel(paTaskScroll);
        csTask.setScrollDriverY(paTaskScroll);
        paTaskScroll.setEnabled(csTask.getScrollBounds().getHeight() > 0);
        csTask.setScrollY(scrollPosition.taskScrollY);
        csTask.updatePanelScroll();
    }

    private void updateButtons() {
        UUID viewer = viewContext.viewerId();
        if (btnClaim != null) {
            btnClaim.setActive(quest != null && quest.getRewards().size() > 0
                && viewContext.isRewardClaimable(questId, quest, viewer));
        }
        if (btnDetect != null) {
            boolean submittable = false;
            if (quest != null) {
                boolean incomplete = !viewContext.isQuestComplete(questId, quest, viewer);
                boolean repeatable = quest.getProperty(NativeProps.REPEAT_TIME) >= 0;
                boolean canRepeatSubmit = repeatable
                    && (!(quest instanceof QuestInstance instance) || instance.canSubmit(viewer));
                if (viewContext.isEditMode()) {
                    submittable = incomplete || canRepeatSubmit;
                } else {
                    boolean unlockedOrLockedProgress = viewContext.isUnlocked(quest, viewer)
                        || Boolean.TRUE.equals(quest.getProperty(NativeProps.LOCKED_PROGRESS));
                    submittable = unlockedOrLockedProgress && (incomplete
                        || (repeatable && quest instanceof QuestInstance instance && instance.canSubmit(viewer)));
                }
            }
            btnDetect.setActive(submittable);
        }
    }

    @Override
    public void onPanelEvent(PanelEvent event) {
        if (!(event instanceof PEventButton buttonEvent)) return;
        IPanelButton btn = buttonEvent.getButton();
        switch (btn.getButtonID()) {
            case 0 -> displayParent();
            case 1 -> {
                if (viewContext.canUserEdit()) {
                    openScreen(new GuiQuestEditor(this, questId, viewContext));
                }
            }
            case 6 -> viewContext.requestClaim(questId, choiceSelections);
            case 7 -> viewContext.requestDetect(List.of(questId));
            case 8 -> {
                String plain = PanelTextBox.getPlainText(QuestTranslation.translateQuestDescription(questId, quest));
                GuiScreen.setClipboardString(plain == null ? "" : plain);
            }
            case 9 -> showDependencyPopup(btn, getFilteredDependencies());
            case 10 -> showDependencyPopup(btn, getFilteredDependants());
            default -> {
            }
        }
    }

    private void showDependencyPopup(IPanelButton anchor, List<Map.Entry<UUID, IQuest>> list) {
        if (list.isEmpty()) return;
        int x = anchor.getTransform().getX();
        int y = anchor.getTransform().getY() + anchor.getTransform().getHeight();
        PopContextMenu popup = new PopContextMenu(new GuiRectangle(x, y, 140, Math.min(160, list.size() * 16)), true);
        for (Map.Entry<UUID, IQuest> entry : list) {
            String name = QuestTranslation.translateQuestName(entry.getKey(), entry.getValue());
            popup.addButton(name, null, () -> {
                closePopup();
                navigateToQuest(entry.getKey());
            });
        }
        openPopup(popup);
    }

    private void navigateToQuest(UUID targetId) {
        GuiScreen cursor = parent;
        while (cursor != null) {
            if (cursor instanceof GuiQuestLines lines) {
                openScreen(lines);
                lines.navigateToQuest(targetId);
                return;
            }
            if (cursor instanceof GuiScreenCanvas canvas) {
                cursor = canvas.parent;
            } else {
                break;
            }
        }
        openScreen(new GuiQuest(parent, targetId, viewContext));
    }

    private List<Map.Entry<UUID, IQuest>> getFilteredDependencies() {
        List<Map.Entry<UUID, IQuest>> out = new ArrayList<>();
        if (quest == null) return out;
        IQuestDatabase db = viewContext.questDatabase();
        UUID viewer = viewContext.viewerId();
        for (UUID reqId : quest.getRequirements()) {
            IQuest req = db.get(reqId);
            if (req != null && viewContext.isQuestShown(reqId, req, viewer)) {
                out.add(new AbstractMap.SimpleImmutableEntry<>(reqId, req));
            }
        }
        return out;
    }

    private List<Map.Entry<UUID, IQuest>> getFilteredDependants() {
        List<Map.Entry<UUID, IQuest>> out = new ArrayList<>();
        UUID viewer = viewContext.viewerId();
        for (Map.Entry<UUID, IQuest> entry : viewContext.questDatabase().entrySet()) {
            if (entry.getValue() != null && entry.getValue().getRequirements().contains(questId)
                && viewContext.isQuestShown(entry.getKey(), entry.getValue(), viewer)) {
                out.add(entry);
            }
        }
        return out;
    }

    private void saveScrollPositions() {
        if (csDesc != null) scrollPosition.descScrollY = csDesc.getScrollY();
        if (csTask != null) scrollPosition.taskScrollY = csTask.getScrollY();
        if (csReward != null) scrollPosition.rewardScrollY = csReward.getScrollY();
    }

    @Override
    public void onGuiClosed() {
        saveScrollPositions();
        super.onGuiClosed();
    }

    public sealed interface DescSegment permits DescSegment.Text, DescSegment.Image {
        record Text(String value) implements DescSegment {
        }

        record Image(ResourceKey texture, int height) implements DescSegment {
        }
    }

    private static final class ScrollPosition {
        private int descScrollY;
        private int taskScrollY;
        private int rewardScrollY;
    }
}
