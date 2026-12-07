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
import com.github.postyizhan.betterquesting.standard.rewards.RewardLootGroup;
import com.github.postyizhan.betterquesting.standard.rewards.RewardScoreboard;
import com.github.postyizhan.betterquesting.standard.rewards.RewardXP;
import com.github.postyizhan.betterquesting.standard.tasks.BlockTypeSpec;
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
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/** Detached fields for an objective or reward in the quest book. */
public record QuestEditEntry(ResourceKey type, String name, List<Field> fields, Definition definition, int sourceIndex) {
    static final String SOURCE_INDEX = "sourceIndex";
    static final int NEW_ENTRY = -1;
    private static final Set<String> EDITABLE_REWARDS = Set.of("item", "xp", "command", "scoreboard", "choice", "loot_group");

    public QuestEditEntry {
        fields = List.copyOf(fields);
        Objects.requireNonNull(definition, "definition");
    }

    public static QuestEditEntry task(ITask task, int sourceIndex) {
        return task(task, sourceIndex, false);
    }

    private static QuestEditEntry task(ITask task, int sourceIndex, boolean adding) {
        List<Field> fields = new ArrayList<>();
        boolean editable = adding || sourceIndex >= 0;
        Kind targetId = editable ? Kind.REQUIRED_TARGET_ID : Kind.TARGET_ID;
        fields.add(new Field(Kind.REQUIREMENT, task instanceof TaskOptionalRetrieval));
        if (task instanceof TaskHunt hunt) {
            target(fields, targetId, hunt.idName, hunt.targetTags);
            fields.add(new Field(Kind.QUANTITY, hunt.required));
        } else if (task instanceof TaskMeeting meeting) {
            target(fields, targetId, meeting.idName, meeting.targetTags);
            fields.add(new Field(Kind.QUANTITY, meeting.amount));
        } else if (task instanceof TaskInteractEntity interact) {
            target(fields, targetId, interact.entityID, interact.entityTags);
            itemTarget(fields, interact.targetItem);
            fields.add(new Field(Kind.QUANTITY, interact.required));
        } else if (task instanceof TaskInteractItem interact) {
            itemTarget(fields, interact.targetItem);
            target(fields, Kind.TARGET_ID, interact.targetBlock.blockId, interact.targetBlock.tags);
            fields.add(new Field(Kind.QUANTITY, interact.required));
        } else if (task instanceof TaskBlockBreak blocks) {
            List<BlockTypeSpec> specs = blocks.blockTypes;
            if (specs.isEmpty() && adding) specs = List.of(new BlockTypeSpec());
            if (specs.isEmpty()) target(fields, targetId, "", null);
            specs.forEach(block -> {
                target(fields, targetId, block.blockId, block.tags);
                fields.add(new Field(Kind.QUANTITY, block.amount));
            });
        } else if (task instanceof TaskRetrieval retrieval) {
            itemTargets(fields, retrieval.requiredItems, adding, editable);
        } else if (task instanceof TaskCrafting crafting) {
            itemTargets(fields, crafting.requiredItems, adding, editable);
        } else if (task instanceof TaskXP xp) {
            fields.add(new Field(Kind.XP, xp.amount));
            fields.add(new Field(Kind.XP_UNIT, xp.levels));
        } else if (task instanceof TaskScoreboard score) {
            fields.add(new Field(editable ? Kind.SCORE_NAME : Kind.TARGET_ID, score.scoreName));
            fields.add(new Field(Kind.SCORE_VALUE, score.target));
        } else if (task instanceof TaskLocation location) {
            fields.add(new Field(Kind.TARGET_ID, location.name));
            fields.add(new Field(Kind.LOCATION, location.dim + " / " + location.x + ", " + location.y + ", " + location.z));
        }
        return new QuestEditEntry(task.getFactoryID(), task.getUnlocalisedName(), fields,
            new Definition(task.writeToNBT(new NBTTagCompound())), sourceIndex);
    }

    private static void itemTargets(List<Field> fields, List<ItemTypeSpec> items, boolean adding, boolean editable) {
        if (adding) {
            itemFields(fields, items.isEmpty() ? List.of(new ItemTypeSpec()) : items);
            return;
        }
        if (items.isEmpty()) target(fields, Kind.TARGET_ID, "", null);
        for (ItemTypeSpec item : items) {
            if (item == null) continue;
            target(fields, editable ? Kind.ITEM_ID : Kind.TARGET_ID, item.itemId, item.tags);
            fields.add(new Field(Kind.QUANTITY, item.amount));
        }
    }

    private static void itemTarget(List<Field> fields, ItemTypeSpec item) {
        if (item != null) target(fields, Kind.TARGET_ID, item.itemId, item.tags);
    }

    private static void target(List<Field> fields, Kind kind, String id, NBTTagCompound tags) {
        fields.add(new Field(kind, id));
        fields.add(new Field(Kind.NBT_SUMMARY, tags == null ? 0 : NbtCompat.sortedKeys(tags).size()));
    }

    public static QuestEditEntry reward(IReward reward, int sourceIndex) {
        return reward(reward, sourceIndex, false);
    }

    private static QuestEditEntry reward(IReward reward, int sourceIndex, boolean adding) {
        List<Field> fields = new ArrayList<>();
        NBTTagCompound config = reward.writeToNBT(new NBTTagCompound());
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
            rewardItems(fields, items.items, adding);
        } else if (reward instanceof RewardChoice choice) {
            rewardItems(fields, choice.choices, adding);
        } else if (reward instanceof RewardLootGroup loot) {
            fields.add(new Field(Kind.LOOT_GROUP, loot.groupId()));
            fields.add(new Field(Kind.LOOT_ROLLS, config.getInteger("rolls")));
        }
        return new QuestEditEntry(reward.getFactoryID(), reward.getUnlocalisedName(), fields, new Definition(config),
            sourceIndex);
    }

    private static void rewardItems(List<Field> fields, List<ItemTypeSpec> items, boolean adding) {
        if (items.isEmpty() && !adding) {
            fields.add(new Field(Kind.ITEM_ID, ""));
            fields.add(new Field(Kind.QUANTITY, 1));
            fields.add(new Field(Kind.ITEM_META, 0));
            return;
        }
        itemFields(fields, items.isEmpty() ? List.of(new ItemTypeSpec()) : items);
    }

    private static void itemFields(List<Field> fields, List<ItemTypeSpec> items) {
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

    public static QuestEditEntry newEntry(ResourceKey type, boolean reward, boolean adding) {
        if (reward) {
            IReward entry = RewardRegistry.INSTANCE.createNew(type);
            return entry == null ? null : reward(entry, NEW_ENTRY, adding);
        }
        ITask entry = TaskRegistry.INSTANCE.createNew(type);
        return entry == null ? null : task(entry, NEW_ENTRY, adding);
    }

    public QuestEditEntry withFields(List<Field> values) {
        return new QuestEditEntry(type, name, values, definition, sourceIndex);
    }

    /** Applies validated form fields to the detached definition. */
    public QuestEditEntry configure(boolean reward) {
        if (fields.stream().noneMatch(field -> field.kind().limits() != null || field.kind() == Kind.LOOT_GROUP)) {
            return this;
        }
        NBTTagCompound config = reward ? configureReward() : configureTask();
        return new QuestEditEntry(type, name, fields, new Definition(config), sourceIndex);
    }

    private NBTTagCompound configureTask() {
        ITask task = TaskRegistry.INSTANCE.getFactory(type).loadFromData(definition.copy());
        if (task instanceof TaskHunt hunt) {
            hunt.idName = value(Kind.REQUIRED_TARGET_ID);
            hunt.required = number(Kind.QUANTITY);
        } else if (task instanceof TaskMeeting meeting) {
            meeting.idName = value(Kind.REQUIRED_TARGET_ID);
            meeting.amount = number(Kind.QUANTITY);
        } else if (task instanceof TaskInteractEntity interact) {
            interact.entityID = value(Kind.REQUIRED_TARGET_ID);
            interact.required = number(Kind.QUANTITY);
        } else if (task instanceof TaskInteractItem interact) {
            interact.required = number(Kind.QUANTITY);
        } else if (task instanceof TaskBlockBreak blocks) {
            if (blocks.blockTypes.isEmpty()) blocks.blockTypes.add(new BlockTypeSpec());
            var ids = values(Kind.REQUIRED_TARGET_ID);
            var counts = values(Kind.QUANTITY);
            for (int i = 0; i < blocks.blockTypes.size(); i++) {
                var block = blocks.blockTypes.get(i);
                block.blockId = ids.get(i);
                block.amount = Integer.parseInt(counts.get(i));
            }
        } else if (task instanceof TaskRetrieval retrieval) {
            applyItems(retrieval.requiredItems);
        } else if (task instanceof TaskCrafting crafting) {
            applyItems(crafting.requiredItems);
        } else if (task instanceof TaskXP xp) {
            xp.amount = number(Kind.XP);
            xp.levels = enabled(Kind.XP_UNIT);
        } else if (task instanceof TaskScoreboard score) {
            score.scoreName = value(Kind.SCORE_NAME);
            score.target = number(Kind.SCORE_VALUE);
        }
        return task.writeToNBT(new NBTTagCompound());
    }

    private NBTTagCompound configureReward() {
        IReward reward = RewardRegistry.INSTANCE.getFactory(type).loadFromData(definition.copy());
        if (reward instanceof RewardXP xp) {
            xp.amount = number(Kind.XP);
            xp.levels = enabled(Kind.XP_UNIT);
        } else if (reward instanceof RewardCommand command) {
            command.command = value(Kind.COMMAND);
        } else if (reward instanceof RewardScoreboard score) {
            score.score = value(Kind.SCORE_NAME);
            score.value = number(Kind.SCORE_VALUE);
            score.relative = enabled(Kind.SCORE_MODE);
        } else if (reward instanceof RewardItem items) {
            applyItems(items.items);
        } else if (reward instanceof RewardChoice choice) {
            applyItems(choice.choices);
        } else if (reward instanceof RewardLootGroup) {
            reward = new RewardLootGroup(number(Kind.LOOT_GROUP), number(Kind.LOOT_ROLLS));
        }
        return reward.writeToNBT(new NBTTagCompound());
    }

    private void applyItems(List<ItemTypeSpec> items) {
        var ids = values(Kind.ITEM_ID);
        if (ids.isEmpty()) return;
        if (items.isEmpty()) items.add(new ItemTypeSpec());
        var counts = values(Kind.QUANTITY);
        var metadata = values(Kind.ITEM_META);
        for (int i = 0; i < items.size(); i++) {
            var item = items.get(i);
            item.itemId = ids.get(i);
            item.amount = Integer.parseInt(counts.get(i));
            if (!metadata.isEmpty()) item.meta = Integer.parseInt(metadata.get(i));
        }
    }

    private List<String> values(Kind kind) {
        return fields.stream().filter(field -> field.kind() == kind).map(Field::value).toList();
    }

    private String value(Kind kind) {
        return fields.stream().filter(field -> field.kind() == kind).findFirst().orElseThrow().value();
    }

    private int number(Kind kind) { return Integer.parseInt(value(kind)); }

    private boolean enabled(Kind kind) { return Boolean.parseBoolean(value(kind)); }

    /** A replaced table uses its draft order as the stored index. */
    public static NBTTagList writeTable(List<QuestEditEntry> entries, boolean reward) {
        NBTTagList table = new NBTTagList();
        for (int index = 0; index < entries.size(); index++) {
            var entry = entries.get(index);
            NBTTagCompound config = entry.definition.copy();
            config.setString(reward ? "rewardID" : "taskID", entry.type().toString());
            config.setInteger("index", index);
            config.setInteger(SOURCE_INDEX, entry.sourceIndex());
            table.appendTag(config);
        }
        return table;
    }

    private record Definition(NBTTagCompound tag) {
        Definition {
            // Some definition writers attach their current target NBT by reference.
            tag = NbtCompat.copyWithNormalizedLists(tag);
        }

        NBTTagCompound copy() { return (NBTTagCompound) tag.copy(); }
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
        TARGET_ID("target_id"), NBT_SUMMARY("nbt_summary"), LOCATION("location"), LOOT_GROUP("loot_group"),
        REQUIRED_TARGET_ID("target_id", 128), LOOT_ROLLS("loot_rolls", 11),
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
            if (this == COMMAND && value.isBlank()) return "error_command_blank";
            if (EditFieldLimits.check(value, limits) != EditFieldLimits.Violation.OK) return "error_" + label;
            switch (this) {
                case COMMAND -> {
                    if (commandAllowlist.isEmpty()) return "command_policy_unavailable";
                    return commandAllowlist.get().test(value) ? null : "error_command";
                }
                case ITEM_ID -> { return itemIds.test(value) ? null : "error_item_id"; }
                case QUANTITY, XP, ITEM_META, SCORE_VALUE, LOOT_ROLLS -> {
                    try {
                        int amount = Integer.parseInt(value);
                        int minimum = this == QUANTITY || this == LOOT_ROLLS ? 1
                            : this == SCORE_VALUE ? Integer.MIN_VALUE : 0;
                        int maximum = this == LOOT_ROLLS ? RewardLootGroup.MAX_ROLLS : Integer.MAX_VALUE;
                        return amount >= minimum && amount <= maximum ? null : "error_" + label;
                    } catch (NumberFormatException invalid) {
                        return "error_" + label;
                    }
                }
                default -> { return null; }
            }
        }
    }
}
