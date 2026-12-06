package com.github.postyizhan.betterquesting.questing.edit;

import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.registry.IFactoryData;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.ResourceKey;
import com.github.postyizhan.betterquesting.questing.edit.EditFieldLimits.Limits;
import com.github.postyizhan.betterquesting.questing.rewards.RewardRegistry;
import com.github.postyizhan.betterquesting.questing.tasks.TaskRegistry;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardCommand;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.rewards.RewardScoreboard;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import com.github.postyizhan.betterquesting.standard.tasks.TaskBlockBreak;
import com.github.postyizhan.betterquesting.standard.tasks.TaskCrafting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskHunt;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractEntity;
import com.github.postyizhan.betterquesting.standard.tasks.TaskInteractItem;
import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskOptionalRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import com.github.postyizhan.betterquesting.standard.tasks.TaskScoreboard;
import com.github.postyizhan.betterquesting.standard.tasks.TaskXP;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.NBTTagCompound;

/** Detached fields for an objective or reward in the quest book. */
public record QuestEditEntry(ResourceKey type, String name, List<Field> fields) {
    private static final Set<String> EDITABLE_REWARDS = Set.of("item", "xp", "command", "scoreboard", "choice");

    public QuestEditEntry {
        fields = List.copyOf(fields);
    }

    public static QuestEditEntry task(ITask task) {
        List<Field> fields = new ArrayList<>();
        fields.add(new Field(Kind.REQUIREMENT, task instanceof TaskOptionalRetrieval));
        if (task instanceof TaskHunt hunt) {
            target(fields, hunt.idName, hunt.targetTags);
            fields.add(new Field(Kind.QUANTITY, hunt.required));
        } else if (task instanceof TaskMeeting meeting) {
            target(fields, meeting.idName, meeting.targetTags);
            fields.add(new Field(Kind.QUANTITY, meeting.amount));
        } else if (task instanceof TaskInteractEntity interact) {
            target(fields, interact.entityID, interact.entityTags);
            itemTarget(fields, interact.targetItem);
            fields.add(new Field(Kind.QUANTITY, interact.required));
        } else if (task instanceof TaskInteractItem interact) {
            itemTarget(fields, interact.targetItem);
            target(fields, interact.targetBlock.blockId, interact.targetBlock.tags);
            fields.add(new Field(Kind.QUANTITY, interact.required));
        } else if (task instanceof TaskBlockBreak blocks) {
            if (blocks.blockTypes.isEmpty()) target(fields, "", null);
            blocks.blockTypes.forEach(block -> {
                target(fields, block.blockId, block.tags);
                fields.add(new Field(Kind.QUANTITY, block.amount));
            });
        } else if (task instanceof TaskRetrieval retrieval) {
            itemTargets(fields, retrieval.requiredItems);
        } else if (task instanceof TaskCrafting crafting) {
            itemTargets(fields, crafting.requiredItems);
        } else if (task instanceof TaskXP xp) {
            fields.add(new Field(Kind.XP, xp.amount));
            fields.add(new Field(Kind.XP_UNIT, xp.levels));
        } else if (task instanceof TaskScoreboard score) {
            fields.add(new Field(Kind.TARGET_ID, score.scoreName));
            fields.add(new Field(Kind.SCORE_VALUE, score.target));
        } else if (task instanceof TaskLocation location) {
            fields.add(new Field(Kind.TARGET_ID, location.name));
            fields.add(new Field(Kind.LOCATION, location.dim + " / " + location.x + ", " + location.y + ", " + location.z));
        }
        return new QuestEditEntry(task.getFactoryID(), task.getUnlocalisedName(), fields);
    }

    private static void itemTargets(List<Field> fields, List<ItemTypeSpec> items) {
        if (items.isEmpty()) target(fields, "", null);
        for (ItemTypeSpec item : items) {
            itemTarget(fields, item);
            if (item != null) fields.add(new Field(Kind.QUANTITY, item.amount));
        }
    }

    private static void itemTarget(List<Field> fields, ItemTypeSpec item) {
        if (item != null) target(fields, item.itemId, item.tags);
    }

    private static void target(List<Field> fields, String id, NBTTagCompound tags) {
        fields.add(new Field(Kind.TARGET_ID, id));
        fields.add(new Field(Kind.NBT_SUMMARY, tags == null ? 0 : NbtCompat.sortedKeys(tags).size()));
    }

    public static QuestEditEntry reward(IReward reward) {
        List<Field> fields = new ArrayList<>();
        if (reward instanceof RewardXP xp) {
            fields.add(new Field(Kind.XP, xp.amount));
            fields.add(new Field(Kind.XP_UNIT, xp.levels));
        } else if (reward instanceof RewardCommand command) {
            fields.add(new Field(Kind.COMMAND, command.command));
        } else if (reward instanceof RewardScoreboard score) {
            fields.add(new Field(Kind.SCORE_NAME, score.score));
            fields.add(new Field(Kind.SCORE_VALUE, score.value));
            fields.add(new Field(Kind.SCORE_MODE, score.relative));
        } else if (reward instanceof RewardItem items) {
            rewardItems(fields, items.items);
        } else if (reward instanceof RewardChoice choice) {
            rewardItems(fields, choice.choices);
        }
        return new QuestEditEntry(reward.getFactoryID(), reward.getUnlocalisedName(), fields);
    }

    private static void rewardItems(List<Field> fields, List<ItemTypeSpec> items) {
        if (items.isEmpty()) {
            fields.add(new Field(Kind.ITEM_ID, ""));
            fields.add(new Field(Kind.QUANTITY, 1));
            fields.add(new Field(Kind.ITEM_META, 0));
        }
        for (ItemTypeSpec item : items) {
            fields.add(new Field(Kind.ITEM_ID, item == null ? "" : item.itemId));
            fields.add(new Field(Kind.QUANTITY, item == null ? 1 : item.amount));
            fields.add(new Field(Kind.ITEM_META, item == null ? 0 : item.meta));
        }
    }

    public static List<ResourceKey> types(boolean reward) {
        var factories = reward ? RewardRegistry.INSTANCE.getAll() : TaskRegistry.INSTANCE.getAll();
        return factories.stream().map(IFactoryData::getRegistryName)
            .filter(id -> !reward || "bq_standard".equals(id.getDomain()) && EDITABLE_REWARDS.contains(id.getPath()))
            .sorted(Comparator.comparing(ResourceKey::toString)).toList();
    }

    public static QuestEditEntry newEntry(ResourceKey type, boolean reward) {
        if (reward) {
            IReward entry = RewardRegistry.INSTANCE.createNew(type);
            return entry == null ? null : reward(entry);
        }
        ITask entry = TaskRegistry.INSTANCE.createNew(type);
        return entry == null ? null : task(entry);
    }

    public record Field(Kind kind, String value) {
        public Field {
            if (value == null) value = "";
        }

        Field(Kind kind, int value) { this(kind, Integer.toString(value)); }
        Field(Kind kind, boolean value) { this(kind, Boolean.toString(value)); }
    }

    public enum Kind {
        REQUIREMENT("requirement", "optional", "required"),
        XP_UNIT("xp_unit", "levels", "points"),
        SCORE_MODE("score_mode", "relative", "absolute"),
        TARGET_ID("target_id"), NBT_SUMMARY("nbt_summary"), LOCATION("location"),
        QUANTITY("quantity", 11), XP("xp", 11), ITEM_META("item_meta", 11), SCORE_VALUE("score_value", 11),
        ITEM_ID("item_id", 128), COMMAND("command", 4096), SCORE_NAME("score_name", 16);

        private final String label;
        private final Limits limits;
        private final String on;
        private final String off;

        Kind(String label, Limits limits, String on, String off) {
            this.label = label;
            this.limits = limits;
            this.on = on;
            this.off = off;
        }

        Kind(String label) { this(label, null, null, null); }
        Kind(String label, int length) { this(label, new Limits(length, false), null, null); }
        Kind(String label, String on, String off) { this(label, null, on, off); }

        public String label() { return label; }

        public Limits limits() { return limits; }

        public boolean isToggle() { return on != null; }

        public String toggleLabel(boolean enabled) { return enabled ? on : off; }

        public String error(String value, Predicate<String> itemIds, Optional<Predicate<String>> commandAllowlist) {
            if (limits == null) return null;
            if (EditFieldLimits.check(value, limits) != EditFieldLimits.Violation.OK) return "error_" + label;
            switch (this) {
                case COMMAND -> {
                    if (commandAllowlist.isEmpty()) return "command_policy_unavailable";
                    return commandAllowlist.get().test(value) ? null : "error_command";
                }
                case ITEM_ID -> { return itemIds.test(value) ? null : "error_item_id"; }
                case QUANTITY, XP, ITEM_META, SCORE_VALUE -> {
                    try {
                        int amount = Integer.parseInt(value);
                        int minimum = this == QUANTITY ? 1 : this == SCORE_VALUE ? Integer.MIN_VALUE : 0;
                        return amount >= minimum ? null : "error_" + label;
                    } catch (NumberFormatException invalid) {
                        return "error_" + label;
                    }
                }
                default -> { return null; }
            }
        }
    }
}
