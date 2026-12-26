package com.github.postyizhan.betterquesting.api2.client.gui.controls;

import com.github.postyizhan.betterquesting.api.enums.EnumQuestState;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.api.util.BigItemStack;
import com.github.postyizhan.betterquesting.api2.client.gui.QuestViewContext;
import com.github.postyizhan.betterquesting.api2.client.gui.context.QuestHoverRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.context.QuestTooltipRegistry;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.GuiRectangle;
import com.github.postyizhan.betterquesting.api2.client.gui.misc.IGuiRect;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.colors.IGuiColor;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.GuiTextureColored;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.IGuiTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.ItemTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.resources.textures.SlideShowTexture;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetColor;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetIcon;
import com.github.postyizhan.betterquesting.api2.client.gui.themes.presets.PresetTexture;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.client.util.GuiTextToggles;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import java.text.DecimalFormat;
import java.util.AbstractMap;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.annotation.Nullable;
import net.minecraft.CreativeTabs;
import net.minecraft.EnumChatFormatting;
import net.minecraft.ItemStack;
import net.minecraft.Minecraft;
import net.minecraft.NBTTagCompound;

/**
 * Quest node button ported from upstream {@code PanelButtonQuest} for MITE 1.6.4, bridged via
 * {@link QuestViewContext} so it works identically on integrated hosts, remote multiplayer clients,
 * and headless unit tests.
 */
public class PanelButtonQuest extends PanelButtonStorage<Map.Entry<UUID, IQuest>> {
    private static final IGuiTexture PIN_TEX = PresetIcon.ICON_BOOKMARK.getTexture();

    public final GuiRectangle rect;
    public final IGuiTexture txFrame;
    private final QuestViewContext viewContext;
    private boolean isBookmarked = false;

    public PanelButtonQuest(GuiRectangle rect, int id, String txt, @Nullable Map.Entry<UUID, IQuest> value) {
        this(rect, id, txt, value, QuestViewContext.live());
    }

    public PanelButtonQuest(GuiRectangle rect, int id, String txt, @Nullable Map.Entry<UUID, IQuest> value,
        QuestViewContext viewContext) {
        super(rect, id, txt, normalizeEntry(value));
        this.rect = rect;
        this.viewContext = viewContext != null ? viewContext : QuestViewContext.live();

        Map.Entry<UUID, IQuest> entry = getStoredValue();
        IQuest quest = entry.getValue();
        UUID playerId = this.viewContext.viewerId();

        EnumQuestState qState = this.viewContext.resolveState(entry.getKey(), quest, playerId);
        IGuiColor txIconCol = null;
        boolean main = Boolean.TRUE.equals(quest.getProperty(NativeProps.MAIN));
        boolean lock = false;

        switch (qState) {
            case LOCKED -> {
                txFrame = main ? PresetTexture.QUEST_MAIN_0.getTexture() : PresetTexture.QUEST_NORM_0.getTexture();
                txIconCol = PresetColor.QUEST_ICON_LOCKED.getColor();
                lock = true;
            }
            case UNLOCKED -> {
                txFrame = main ? PresetTexture.QUEST_MAIN_1.getTexture() : PresetTexture.QUEST_NORM_1.getTexture();
                txIconCol = PresetColor.QUEST_ICON_UNLOCKED.getColor();
            }
            case UNCLAIMED -> {
                txFrame = main ? PresetTexture.QUEST_MAIN_2.getTexture() : PresetTexture.QUEST_NORM_2.getTexture();
                txIconCol = PresetColor.QUEST_ICON_PENDING.getColor();
            }
            case COMPLETED -> {
                txFrame = main ? PresetTexture.QUEST_MAIN_3.getTexture() : PresetTexture.QUEST_NORM_3.getTexture();
                txIconCol = PresetColor.QUEST_ICON_COMPLETE.getColor();
            }
            case REPEATABLE -> {
                txFrame = main ? PresetTexture.QUEST_MAIN_4.getTexture() : PresetTexture.QUEST_NORM_4.getTexture();
                txIconCol = PresetColor.QUEST_ICON_REPEATABLE.getColor();
            }
            default -> txFrame = null;
        }

        IGuiTexture btnTx = new GuiTextureColored(QuestFrameCache.wrap(txFrame), txIconCol);
        setTextures(btnTx, btnTx, btnTx);
        setIcon(buildIconTexture(this.viewContext.resolveQuestIcon(quest)), 4);
        setActive(this.viewContext.canUserEdit() || !lock || BQ_Settings.viewMode);
        setBookmarked(this.viewContext.isBookmarked(entry.getKey()));
    }

    private static Map.Entry<UUID, IQuest> normalizeEntry(@Nullable Map.Entry<UUID, IQuest> value) {
        if (value == null) {
            return new AbstractMap.SimpleImmutableEntry<>(UUID.randomUUID(), new QuestInstance());
        }
        if (value.getValue() == null) {
            return new AbstractMap.SimpleImmutableEntry<>(value.getKey(), new QuestInstance());
        }
        return value;
    }

    @SuppressWarnings("unchecked")
    public static IGuiTexture buildIconTexture(@Nullable BigItemStack icon) {
        if (icon == null) {
            return PresetIcon.ICON_QUEST.getTexture();
        }
        ItemStack base = icon.getBaseStack();
        if (icon.isWildcardMetadata() && base != null && base.getItem() != null) {
            List<ItemStack> subItems = new ArrayList<>();
            base.getItem().getSubItems(base.itemID, CreativeTabs.tabAllSearch, subItems);
            if (subItems.size() > 1) {
                IGuiTexture[] frames = new IGuiTexture[subItems.size()];
                for (int i = 0; i < subItems.size(); i++) {
                    BigItemStack variant = new BigItemStack(subItems.get(i));
                    variant.stackSize = icon.stackSize;
                    frames[i] = new ItemTexture(variant, false, true);
                }
                return new SlideShowTexture(1F, frames);
            }
        }
        return new ItemTexture(icon, false, true);
    }

    @Override
    public void drawPanel(int mx, int my, float partialTick) {
        super.drawPanel(mx, my, partialTick);
        if (isBookmarked) {
            IGuiRect bounds = this.getTransform();
            PIN_TEX.drawTexture(
                bounds.getX(),
                bounds.getY(),
                bounds.getWidth() / 4,
                bounds.getHeight() / 4,
                1,
                partialTick);
        }
    }

    public void setBookmarked(boolean state) {
        isBookmarked = state;
    }

    public boolean isBookmarked() {
        return isBookmarked;
    }

    @Override
    public List<String> getTooltip(int mx, int my) {
        if (!this.getTransform().contains(mx, my)) return null;

        Map.Entry<UUID, IQuest> value = this.getStoredValue();
        if (value == null || value.getValue() == null) return Collections.emptyList();

        QuestHoverRegistry.offerCurrentTarget(value);
        List<String> tooltip = getQuestTooltip(value.getValue(), value.getKey());
        QuestTooltipRegistry.appendTooltip(value, tooltip);
        return tooltip;
    }

    private List<String> getQuestTooltip(IQuest quest, UUID qID) {
        List<String> tooltip = getStandardTooltip(quest, qID);
        boolean advanced = false;
        try {
            Minecraft mc = Minecraft.getMinecraft();
            advanced = mc != null && mc.gameSettings != null && mc.gameSettings.advancedItemTooltips;
        } catch (RuntimeException ignored) {
            // Headless unit test.
        }
        if (advanced && viewContext.isEditMode()) {
            tooltip.add("");
            tooltip.addAll(getAdvancedTooltip(quest));
        }
        return tooltip;
    }

    private List<String> getStandardTooltip(IQuest quest, UUID qID) {
        List<String> list = new ArrayList<>();
        list.add(GuiTextToggles.applyMonochromeIfEnabled(QuestTranslation.translateQuestName(qID, quest)));

        UUID playerID = viewContext.viewerId();
        if (viewContext.isQuestComplete(qID, quest, playerID)) {
            list.add(EnumChatFormatting.GREEN + QuestTranslation.translate("betterquesting.tooltip.complete"));
            if (viewContext.canClaimBasically(quest, playerID)) {
                list.add(EnumChatFormatting.GRAY + QuestTranslation.translate("betterquesting.tooltip.rewards_pending"));
            } else if (!quest.hasClaimed(playerID)) {
                list.add(EnumChatFormatting.GRAY + QuestTranslation.translate("betterquesting.tooltip.repeatable"));
            } else if (quest.getProperty(NativeProps.REPEAT_TIME) > 0) {
                String timeTxt = formatDuration(getRepeatSeconds(quest, playerID));
                list.add(EnumChatFormatting.GRAY + QuestTranslation.translate("betterquesting.tooltip.repeat", timeTxt));
                if (viewContext.isEditMode()) {
                    list.add(EnumChatFormatting.RED
                        + QuestTranslation.translate("betterquesting.tooltip.repeat_with_edit_mode"));
                }
            }
        } else if (!viewContext.isUnlocked(quest, playerID)) {
            list.add(EnumChatFormatting.RED + "" + EnumChatFormatting.UNDERLINE
                + QuestTranslation.translate("betterquesting.tooltip.requires")
                + " (" + quest.getProperty(NativeProps.LOGIC_QUEST).toString().toUpperCase() + ")");

            for (UUID reqId : quest.getRequirements()) {
                IQuest req = viewContext.questDatabase().get(reqId);
                if (req != null && !viewContext.isQuestComplete(reqId, req, playerID)) {
                    list.add("- " + GuiTextToggles.applyMonochromeIfEnabled(
                        QuestTranslation.translateQuestName(reqId, req)));
                }
            }
        } else {
            int done = 0;
            for (DBEntry<ITask> task : quest.getTasks().getEntries()) {
                if (task.getValue() != null && task.getValue().isComplete(playerID)) {
                    done++;
                }
            }
            list.add(EnumChatFormatting.GRAY + QuestTranslation.translate(
                "betterquesting.tooltip.tasks_complete", done, quest.getTasks().size()));
        }
        return list;
    }

    private List<String> getAdvancedTooltip(IQuest quest) {
        List<String> list = new ArrayList<>();
        list.add(EnumChatFormatting.GRAY + QuestTranslation.translate(
            "betterquesting.tooltip.global_quest", quest.getProperty(NativeProps.GLOBAL)));
        if (Boolean.TRUE.equals(quest.getProperty(NativeProps.GLOBAL))) {
            list.add(EnumChatFormatting.GRAY + QuestTranslation.translate(
                "betterquesting.tooltip.global_share", quest.getProperty(NativeProps.GLOBAL_SHARE)));
        }
        list.add(EnumChatFormatting.GRAY + QuestTranslation.translate(
            "betterquesting.tooltip.quest_logic",
            quest.getProperty(NativeProps.LOGIC_QUEST).toString().toUpperCase()));
        list.add(EnumChatFormatting.GRAY + QuestTranslation.translate(
            "betterquesting.tooltip.simultaneous", quest.getProperty(NativeProps.SIMULTANEOUS)));
        list.add(EnumChatFormatting.GRAY + QuestTranslation.translate(
            "betterquesting.tooltip.auto_claim", quest.getProperty(NativeProps.AUTO_CLAIM)));
        int repeatTime = quest.getProperty(NativeProps.REPEAT_TIME);
        if (repeatTime >= 0) {
            list.add(EnumChatFormatting.GRAY + QuestTranslation.translate(
                "betterquesting.tooltip.repeat", formatDuration(repeatTime / 20L)));
        } else {
            list.add(EnumChatFormatting.GRAY + QuestTranslation.translate("betterquesting.tooltip.repeat", false));
        }
        return list;
    }

    private static String formatDuration(long time) {
        DecimalFormat df = new DecimalFormat("00");
        StringBuilder out = new StringBuilder();
        if (time < 0) {
            out.append('-');
            time = -time;
        }
        if (time >= 3600) {
            out.append(time / 3600).append("h ").append(df.format((time % 3600) / 60)).append("m ");
        } else if (time >= 60) {
            out.append(time / 60).append("m ");
        }
        return out.append(df.format(time % 60)).append('s').toString();
    }

    private long getRepeatSeconds(IQuest quest, UUID playerID) {
        if (quest.getProperty(NativeProps.REPEAT_TIME) < 0) return -1;
        NBTTagCompound ue = quest.getCompletionInfo(playerID);
        if (ue == null) return 0;
        return ((quest.getProperty(NativeProps.REPEAT_TIME) * 50L)
            - (System.currentTimeMillis() - ue.getLong("timestamp"))) / 1000L;
    }
}
