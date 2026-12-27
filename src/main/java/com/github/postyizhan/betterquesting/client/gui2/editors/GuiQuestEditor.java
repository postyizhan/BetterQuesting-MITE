package com.github.postyizhan.betterquesting.client.gui2.editors;

import com.github.postyizhan.betterquesting.api.client.gui.misc.IVolatileScreen;
import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api2.client.gui.GuiScreenCanvas;
import com.github.postyizhan.betterquesting.api2.client.gui.INeedsRefresh;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.IPanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelButton;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.PanelTextField;
import com.github.postyizhan.betterquesting.api2.client.gui.controls.filters.FieldFilterString;
import com.github.postyizhan.betterquesting.api2.client.gui.events.IPEventListener;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PEventBroadcaster;
import com.github.postyizhan.betterquesting.api2.client.gui.events.PanelEvent;
import com.github.postyizhan.betterquesting.api2.client.gui.events.types.PEventButton;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiAlign;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiPadding;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiTransform;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.CanvasTextured;
import com.github.postyizhan.betterquesting.api2.client.gui.panels.content.PanelTextBox;
import com.github.postyizhan.betterquesting.api2.client.gui.popups.PopMessage;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsCallback;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.gui_args.GArgsNBT;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetGUIs;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.themes.ThemeRegistry;
import java.util.Collections;
import java.util.UUID;
import net.minecraft.GuiScreen;
import net.minecraft.NBTTagCompound;
import org.lwjgl.input.Keyboard;

/**
 * Core quest editor ported from upstream
 * {@code betterquesting.client.gui2.editors.GuiQuestEditor} (lines 1-304).
 */
public class GuiQuestEditor extends GuiScreenCanvas
    implements IPEventListener, IVolatileScreen, INeedsRefresh {
    private final UUID questID;
    private final QuestViewContext viewContext;
    private IQuest quest;

    private PanelTextBox pnTitle;
    private PanelTextField<String> flName;
    private PanelTextField<String> flDesc;

    private PanelButton btnLogic;
    private PanelButton btnVis;
    private boolean discarding = false;

    public GuiQuestEditor(GuiScreen parent, UUID questID) {
        this(parent, questID, QuestViewContext.live());
    }

    public GuiQuestEditor(GuiScreen parent, UUID questID, QuestViewContext viewContext) {
        super(parent);
        this.questID = questID;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();
    }

    @Override
    public void refreshGui() {
        quest = viewContext.questDatabase().get(questID);

        if (quest == null) {
            openScreen(this.parent);
            return;
        }
        if (pnTitle != null) {
            pnTitle.setText(QuestTranslation.translate(
                "betterquesting.title.edit_quest",
                QuestTranslation.translateQuestName(questID, quest)));
        }
        if (flName != null && !flName.isFocused()) {
            flName.setText(quest.getProperty(NativeProps.NAME));
        }
        if (flDesc != null && !flDesc.isFocused()) {
            flDesc.setText(quest.getProperty(NativeProps.DESC));
        }
        if (btnLogic != null) {
            btnLogic.setText(logicLabel(quest));
        }
        if (btnVis != null) {
            btnVis.setText(visibilityLabel(quest));
        }
    }

    private static String visibilityLabel(IQuest q) {
        EnumQuestVisibility vis = q.getProperty(NativeProps.VISIBILITY);
        if (vis == null) vis = EnumQuestVisibility.NORMAL;
        return QuestTranslation.translate("betterquesting.btn.show") + ": " + vis;
    }

    private static String logicLabel(IQuest q) {
        EnumLogic logic = q.getProperty(NativeProps.LOGIC_QUEST);
        if (logic == null) logic = EnumLogic.AND;
        return QuestTranslation.translate("betterquesting.btn.logic") + ": " + logic;
    }

    @Override
    public void initPanel() {
        super.initPanel();
        discarding = false;

        quest = viewContext.questDatabase().get(questID);

        if (quest == null) {
            openScreen(this.parent);
            return;
        }

        PEventBroadcaster.INSTANCE.register(this, PEventButton.class);
        if (Keyboard.isCreated()) {
            Keyboard.enableRepeatEvents(true);
        }

        CanvasTextured cvBackground = new CanvasTextured(
            new GuiTransform(GuiAlign.FULL_BOX, new GuiPadding(0, 0, 0, 0), 0),
            PresetTexture.PANEL_MAIN.getTexture());
        this.addPanel(cvBackground);

        pnTitle = new PanelTextBox(
            new GuiTransform(GuiAlign.TOP_EDGE, new GuiPadding(0, 16, 0, -32), 0),
            QuestTranslation.translate(
                "betterquesting.title.edit_quest",
                QuestTranslation.translateQuestName(questID, quest))
        ).setAlignment(1);
        pnTitle.setColor(PresetColor.TEXT_HEADER.getColor());
        cvBackground.addPanel(pnTitle);

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.BOTTOM_CENTER, -100, -16, 200, 16, 0),
            0,
            QuestTranslation.translate("gui.back")));

        PanelTextBox pnName = new PanelTextBox(
            new GuiTransform(GuiAlign.MID_CENTER, -100, -60, 200, 12, 0),
            QuestTranslation.translate("betterquesting.gui.name"));
        pnName.setColor(PresetColor.TEXT_MAIN.getColor());
        cvBackground.addPanel(pnName);

        flName = new PanelTextField<>(
            new GuiTransform(GuiAlign.MID_CENTER, -100, -48, 200, 16, 0),
            quest.getProperty(NativeProps.NAME),
            FieldFilterString.INSTANCE);
        flName.setMaxLength(Integer.MAX_VALUE);
        cvBackground.addPanel(flName);

        PanelTextBox pnDesc = new PanelTextBox(
            new GuiTransform(GuiAlign.MID_CENTER, -100, -28, 200, 12, 0),
            QuestTranslation.translate("betterquesting.gui.description"));
        pnDesc.setColor(PresetColor.TEXT_MAIN.getColor());
        cvBackground.addPanel(pnDesc);

        flDesc = new PanelTextField<>(
            new GuiTransform(GuiAlign.MID_CENTER, -100, -16, 184, 16, 0),
            quest.getProperty(NativeProps.DESC),
            FieldFilterString.INSTANCE);
        flDesc.setMaxLength(Integer.MAX_VALUE);
        cvBackground.addPanel(flDesc);

        cvBackground.addPanel(new PanelButton(new GuiTransform(GuiAlign.MID_CENTER, 84, -16, 16, 16, 0), 7, "Aa"));

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, -100, 16, 100, 16, 0),
            1,
            QuestTranslation.translate("betterquesting.btn.tasks")));

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, 0, 16, 100, 16, 0),
            2,
            QuestTranslation.translate("betterquesting.btn.rewards")));

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, -100, 32, 100, 16, 0),
            3,
            QuestTranslation.translate("betterquesting.btn.requirements")));

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, 0, 32, 100, 16, 0),
            8,
            QuestTranslation.translate("betterquesting.btn.icon")));

        btnVis = new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, -100, 48, 100, 16, 0),
            5,
            visibilityLabel(quest));
        cvBackground.addPanel(btnVis);

        btnLogic = new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, 0, 48, 100, 16, 0),
            6,
            logicLabel(quest));
        cvBackground.addPanel(btnLogic);

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, -100, 64, 200, 16, 0),
            9,
            QuestTranslation.translate("betterquesting.btn.notification")));

        cvBackground.addPanel(new PanelButton(
            new GuiTransform(GuiAlign.MID_CENTER, -100, 80, 200, 16, 0),
            4,
            QuestTranslation.translate("betterquesting.btn.advanced")));
    }

    private void savePendingTextChanges() {
        if (quest == null || flName == null || flDesc == null) return;
        boolean changed = false;

        String nameVal = flName.getValue();
        if (nameVal != null && !nameVal.equals(quest.getProperty(NativeProps.NAME))) {
            quest.setProperty(NativeProps.NAME, nameVal);
            changed = true;
        }

        String descVal = flDesc.getValue();
        if (descVal != null && !descVal.equals(quest.getProperty(NativeProps.DESC))) {
            quest.setProperty(NativeProps.DESC, descVal);
            changed = true;
        }

        if (changed) {
            sendChanges();
        }
    }

    @Override
    protected void onConfirmedDiscard() {
        discarding = true;
    }

    @Override
    public boolean onMouseClick(int mx, int my, int button) {
        boolean result = super.onMouseClick(mx, my, button);
        if (!discarding && !hasActivePopup()) {
            savePendingTextChanges();
        }
        return result;
    }

    @Override
    public void onGuiClosed() {
        if (!discarding) {
            savePendingTextChanges();
        }
        super.onGuiClosed();
    }

    @Override
    public void onPanelEvent(PanelEvent event) {
        if (event instanceof PEventButton buttonEvent) {
            onButtonPress(buttonEvent);
        }
    }

    private void onButtonPress(PEventButton event) {
        if (quest == null) return;
        IPanelButton btn = event.getButton();

        switch (btn.getButtonID()) {
            case 0 -> {
                savePendingTextChanges();
                openScreen(this.parent);
            }
            case 1 -> {
                savePendingTextChanges();
                openScreen(new GuiTaskEditor(this, questID, quest, viewContext));
            }
            case 2 -> {
                savePendingTextChanges();
                openScreen(new GuiRewardEditor(this, questID, quest, viewContext));
            }
            case 3 -> {
                savePendingTextChanges();
                openScreen(new GuiPrerequisiteEditor(this, questID, quest, viewContext));
            }
            case 4 -> {
                savePendingTextChanges();
                GuiScreen editor = ThemeRegistry.INSTANCE.getGui(
                    PresetGUIs.EDIT_NBT,
                    new GArgsNBT<>(this, quest.writeToNBT(new NBTTagCompound()), value -> {
                        if (value instanceof NBTTagCompound compound) {
                            quest.readFromNBT(compound);
                            sendChanges();
                        }
                    }, null));
                if (editor != null) {
                    openScreen(editor);
                } else {
                    openPopup(new PopMessage(QuestTranslation.translate("betterquesting.msg.editor_unavailable")));
                }
            }
            case 5 -> {
                EnumQuestVisibility[] visList = EnumQuestVisibility.values();
                EnumQuestVisibility vis = quest.getProperty(NativeProps.VISIBILITY);
                if (vis == null) vis = EnumQuestVisibility.NORMAL;
                vis = visList[(vis.ordinal() + 1) % visList.length];
                quest.setProperty(NativeProps.VISIBILITY, vis);
                if (btn instanceof PanelButton panelBtn) {
                    panelBtn.setText(visibilityLabel(quest));
                }
                sendChanges();
            }
            case 6 -> {
                EnumLogic[] logicList = EnumLogic.values();
                EnumLogic logic = quest.getProperty(NativeProps.LOGIC_QUEST);
                if (logic == null) logic = EnumLogic.AND;
                logic = logicList[(logic.ordinal() + 1) % logicList.length];
                quest.setProperty(NativeProps.LOGIC_QUEST, logic);
                if (btn instanceof PanelButton panelBtn) {
                    panelBtn.setText(logicLabel(quest));
                }
                sendChanges();
            }
            case 7 -> {
                savePendingTextChanges();
                openScreen(new GuiTextEditor(this, quest.getProperty(NativeProps.DESC), true, value -> {
                    quest.setProperty(NativeProps.DESC, value);
                    sendChanges();
                }));
            }
            case 8 -> {
                savePendingTextChanges();
                GuiScreen editor = ThemeRegistry.INSTANCE.getGui(
                    PresetGUIs.EDIT_ITEM,
                    new GArgsCallback<>(this, quest.getProperty(NativeProps.ICON), value -> {
                        if (value == null) {
                            quest.removeProperty(NativeProps.ICON);
                        } else {
                            quest.setProperty(NativeProps.ICON, value);
                        }
                        sendChanges();
                    }));
                if (editor != null) {
                    openScreen(editor);
                } else {
                    openPopup(new PopMessage(QuestTranslation.translate("betterquesting.msg.editor_unavailable")));
                }
            }
            case 9 -> {
                savePendingTextChanges();
                openScreen(new GuiQuestNotificationSettings(this, questID, quest, viewContext));
            }
            default -> {
            }
        }
    }

    private void sendChanges() {
        if (questID != null && quest != null) {
            viewContext.editQuests(Collections.singletonMap(questID, quest));
        }
    }
}
