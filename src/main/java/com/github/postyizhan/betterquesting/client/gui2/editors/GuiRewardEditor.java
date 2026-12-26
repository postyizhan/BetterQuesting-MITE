package com.github.postyizhan.betterquesting.client.gui2.editors;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.INeedsRefresh;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IPanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButtonStorage;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterString;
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
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.bars.PanelVScrollBar;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelLine;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasScrolling;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.lists.CanvasSearch;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopMessage;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsNBT;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetLine;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.gui2.standard.ClientQuestEditorRegistry;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.EnumChatFormatting;
import net.minecraft.GuiScreen;
import net.minecraft.NBTTagCompound;

/**
 * Reward list & factory browser editor ported from upstream
 * {@code betterquesting.client.gui2.editors.GuiRewardEditor} (lines 1-263).
 */
public class GuiRewardEditor extends GuiScreenCanvas
    implements IPEventListener, IVolatileScreen, INeedsRefresh {
    private final QuestViewContext viewContext;
    private final UUID qID;
    private IQuest quest;

    private CanvasScrolling qrList;

    public GuiRewardEditor(GuiScreen parent, IQuest quest) {
        this(parent, resolveQuestId(QuestViewContext.live(), quest), quest, QuestViewContext.live());
    }

    public GuiRewardEditor(GuiScreen parent, UUID qID, IQuest quest) {
        this(parent, qID, quest, QuestViewContext.live());
    }

    public GuiRewardEditor(GuiScreen parent, UUID qID, IQuest quest, QuestViewContext viewContext) {
        super(parent);
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
        this.quest = quest;
        this.qID = qID != null ? qID : resolveQuestId(this.viewContext, quest);
    }

    @Nullable
    private static UUID resolveQuestId(QuestViewContext context, @Nullable IQuest target) {
        if (target == null) return null;
        if (context != null) {
            UUID key = context.questDatabase().lookupKey(target);
            if (key != null) return key;
        }
        return QuestDatabase.INSTANCE.lookupKey(target);
    }

    @Override
    public void refreshGui() {
        quest = qID == null ? null : viewContext.questDatabase().get(qID);

        if (quest == null) {
            openScreen(this.parent);
            return;
        }

        if (qrList != null) {
            refreshRewards();
        }
    }

    @Override
    public void initPanel() {
        super.initPanel();

        if (qID != null) {
            IQuest refreshed = viewContext.questDatabase().get(qID);
            if (refreshed != null) {
                quest = refreshed;
            }
        }
        if (qID == null || quest == null) {
            openScreen(this.parent);
            return;
        }

        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);

        CanvasTextured cvBackground = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        PanelTextBox panTxt = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            QuestTranslation.translate("betterquesting.title.edit_rewards")
        ).setAlignment(1);
        panTxt.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(panTxt);

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.back")));

        CanvasSearch<IFactoryData<IReward, NBTTagCompound>, IFactoryData<IReward, NBTTagCompound>> cvRegSearch =
            new CanvasSearch<>(new GuiTransform(GuiAlign.HALF_RIGHT, new GuiPadding(8, 48, 24, 32), 0)) {
                @Override
                protected Iterator<IFactoryData<IReward, NBTTagCompound>> getIterator() {
                    List<IFactoryData<IReward, NBTTagCompound>> list = RewardRegistry.INSTANCE.getAll();
                    list.sort(Comparator.comparing(o -> o.getRegistryName().toString().toLowerCase(Locale.ROOT)));
                    return list.iterator();
                }

                @Override
                protected void queryMatches(
                    IFactoryData<IReward, NBTTagCompound> value,
                    String query,
                    ArrayDeque<IFactoryData<IReward, NBTTagCompound>> results
                ) {
                    if (value.getRegistryName().toString().toLowerCase(Locale.ROOT)
                        .contains(query.toLowerCase(Locale.ROOT))) {
                        results.add(value);
                    }
                }

                @Override
                protected boolean addResult(IFactoryData<IReward, NBTTagCompound> entry, int index, int cachedWidth) {
                    this.addBatchPanel(new PanelButtonStorage<>(
                        new GuiRectangle(0, index * 16, cachedWidth, 16, 0),
                        1,
                        entry.getRegistryName().toString(),
                        entry));
                    return true;
                }
            };
        cvBackground.addPanel(cvRegSearch);

        PanelVScrollBar scReg = new PanelVScrollBar(
            new GuiTransform(GuiAlign.RIGHT_EDGE, new GuiPadding(-24, 48, 16, 32), 0));
        cvBackground.addPanel(scReg);
        cvRegSearch.setScrollDriverY(scReg);

        PanelTextField<String> tfSearch = new PanelTextField<>(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 1F, 0F), new GuiPadding(8, 32, 16, -48), 0),
            "",
            FieldFilterString.INSTANCE);
        tfSearch.setCallback(cvRegSearch::setSearchFilter);
        tfSearch.setWatermark("Search...");
        cvBackground.addPanel(tfSearch);

        qrList = new CanvasScrolling(new GuiTransform(GuiAlign.HALF_LEFT, new GuiPadding(16, 32, 16, 32), 0));
        cvBackground.addPanel(qrList);

        PanelVScrollBar scRew = new PanelVScrollBar(
            new GuiTransform(new GuiAnchor(0.5F, 0F, 0.5F, 1F), new GuiPadding(-16, 32, 8, 32), 0));
        cvBackground.addPanel(scRew);
        qrList.setScrollDriverY(scRew);

        // === DIVIDERS ===
        IGuiRect ls0 = new GuiTransform(GuiAlign.TOP_CENTER, 0, 32, 0, 0, 0);
        ls0.setParent(cvBackground.getTransform());
        IGuiRect le0 = new GuiTransform(GuiAlign.BOTTOM_CENTER, 0, -32, 0, 0, 0);
        le0.setParent(cvBackground.getTransform());
        cvBackground.addPanel(new PanelLine(
            ls0, le0, PresetLine.GUI_DIVIDER.getLine(), 1, PresetColor.GUI_DIVIDER.getColor(), 1));

        refreshRewards();
    }

    @Override
    public void onPanelEvent(PanelEvent event) {
        if (event instanceof PEventButton buttonEvent) {
            onButtonPress(buttonEvent);
        }
    }

    @SuppressWarnings("unchecked")
    private void onButtonPress(PEventButton event) {
        IPanelButton btn = event.getButton();

        switch (btn.getButtonID()) {
            case 0 -> openScreen(this.parent);
            case 1 -> {
                if (btn instanceof PanelButtonStorage<?> storage) {
                    IFactoryData<IReward, NBTTagCompound> fact =
                        (IFactoryData<IReward, NBTTagCompound>) storage.getStoredValue();
                    quest.getRewards().add(quest.getRewards().nextID(), fact.createNew());
                    sendChanges();
                }
            }
            case 2 -> {
                if (btn instanceof PanelButtonStorage<?> storage) {
                    IReward reward = (IReward) storage.getStoredValue();
                    if (quest.getRewards().removeValue(reward)) {
                        sendChanges();
                    }
                }
            }
            case 3 -> {
                if (btn instanceof PanelButtonStorage<?> storage) {
                    IReward reward = (IReward) storage.getStoredValue();
                    GuiScreen editor = ClientQuestEditorRegistry.createRewardEditor(this, qID, quest, reward);
                    if (editor != null) {
                        openScreen(editor);
                        return;
                    }
                    GuiScreen nbtEditor = ThemeRegistry.INSTANCE.getGui(
                        PresetGUIs.EDIT_NBT,
                        new GArgsNBT<>(this, reward.writeToNBT(new NBTTagCompound()), value -> {
                            if (value instanceof NBTTagCompound compound) {
                                reward.readFromNBT(compound);
                                sendChanges();
                            }
                        }, null));
                    if (nbtEditor != null) {
                        openScreen(nbtEditor);
                    } else {
                        openPopup(new PopMessage(QuestTranslation.translate("betterquesting.msg.editor_unavailable")));
                    }
                }
            }
            default -> {
            }
        }
    }

    private void refreshRewards() {
        List<DBEntry<IReward>> dbRew = quest.getRewards().getEntries();

        qrList.resetCanvas();
        int w = qrList.getTransform().getWidth();

        for (int i = 0; i < dbRew.size(); i++) {
            IReward reward = dbRew.get(i).getValue();
            qrList.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(0, i * 16, Math.max(0, w - 16), 16, 0),
                3,
                QuestTranslation.translate(reward.getUnlocalisedName()),
                reward));
            qrList.addPanel(new PanelButtonStorage<>(
                new GuiRectangle(w - 16, i * 16, 16, 16, 0),
                2,
                "" + EnumChatFormatting.RED + EnumChatFormatting.BOLD + "x",
                reward));
        }
        qrList.refreshScrollBounds();
    }

    private void sendChanges() {
        if (qID != null && quest != null) {
            viewContext.editQuests(Collections.singletonMap(qID, quest));
        }
    }
}
