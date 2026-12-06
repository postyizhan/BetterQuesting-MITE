package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.tasks.ITask;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestTooltipIndex.ItemKey;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestTooltipIndex.ItemType;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestTooltipIndex.Match;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestTooltipIndex.Target;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import net.minecraft.NBTTagCompound;

/** A render snapshot, with database reads confined to its owning tick thread. */
final class QuestTooltipView {
    private static final String LANG = "betterquesting.tooltip.quest.";
    private static final int MAX_NAME_CODE_POINTS = 24;
    private static final Progress UNKNOWN = new Progress(null, false);

    private final QuestDatabase database;
    private final Function<String, ItemType> resolver;
    private final AtomicReference<ItemKey> hovered = new AtomicReference<>();
    private volatile View view;

    QuestTooltipView(QuestDatabase database, Function<String, ItemType> resolver) {
        this.database = database;
        this.resolver = resolver;
    }

    void rebuild() {
        view = null;
        view = new View(QuestTooltipIndex.build(database, resolver), null, List.of());
    }

    void clear() {
        view = null;
        hovered.set(null);
    }

    void sampleHover(Supplier<UUID> viewer, BiFunction<UUID, UUID, Boolean> completion) {
        ItemKey item = hovered.getAndSet(null);
        View current = view;
        if (item == null || current == null) return;
        UUID player = viewer.get();
        List<Progress> progress = current.index().find(item).shown().stream()
            .map(match -> progress(match, player, completion)).toList();
        view = new View(current.index(), item, progress);
    }

    void append(ItemKey item, List<String> tooltip, Text text) {
        View current = view;
        if (current == null) return;
        var matches = current.index().find(item);
        if (matches.shown().isEmpty()) return;
        hovered.set(item);
        List<Progress> sampled = item.equals(current.sampledItem()) ? current.progress() : List.of();
        for (int i = 0; i < matches.shown().size(); i++) {
            tooltip.add(format(matches.shown().get(i), sampled.isEmpty() ? UNKNOWN : sampled.get(i), text));
        }
        if (matches.more() > 0) tooltip.add(text.get(LANG + "more", matches.more()));
    }

    private Progress progress(Match match, UUID player, BiFunction<UUID, UUID, Boolean> completion) {
        if (player == null) return UNKNOWN;
        IQuest quest = database.get(match.quest());
        if (quest == null) return UNKNOWN;
        Boolean complete = completion.apply(match.quest(), player);
        Counts counts;
        if (match.exactTargets().isEmpty() && match.anyTargets().isEmpty()) {
            counts = complete == null ? null : new Counts(complete ? 1 : 0, 1);
        } else {
            Map<Integer, Optional<int[]>> counters = new HashMap<>();
            Counts exact = counts(match.exactTargets(), quest, player, counters);
            Counts any = counts(match.anyTargets(), quest, player, counters);
            counts = exact == null || any == null ? null
                : new Counts(exact.current() + any.current(), exact.required() + any.required());
        }
        return new Progress(counts, Boolean.TRUE.equals(complete));
    }

    private static Counts counts(List<Target> targets, IQuest quest, UUID player,
                                 Map<Integer, Optional<int[]>> counters) {
        long current = 0;
        long required = 0;
        for (Target target : targets) {
            int[] counts = counters.computeIfAbsent(target.taskSlot(), id ->
                recordedCounts(quest.getTasks().getValue(id), player)).orElse(null);
            if (counts == null || target.itemSlot() >= counts.length) return null;
            current += Math.max(0, Math.min(counts[target.itemSlot()], target.amount()));
            required += target.amount();
        }
        return new Counts(current, required);
    }

    private static Optional<int[]> recordedCounts(ITask task, UUID player) {
        if (task == null) return Optional.empty();
        // The task's gameplay getter supplies a zero array when the viewer has no record.
        var progress = task.writeProgressToNBT(new NBTTagCompound(), List.of(player));
        var records = NbtCompat.getListOrEmpty(progress, "userProgress");
        if (records.tagCount() == 0) return Optional.empty();
        NBTTagCompound record = NbtCompat.getCompoundAt(records, 0);
        return record != null && NbtCompat.getTagId(record, "data") == 11
            ? Optional.of(record.getIntArray("data")) : Optional.empty();
    }

    private static String format(Match match, Progress progress, Text text) {
        String name = shortName(text.get(match.name()));
        if (match.reward()) name = text.get(LANG + "reward", name);
        Counts counts = progress.counts();
        String line = counts == null ? text.get(LANG + "unsynced", name)
            : text.get(LANG + "progress", name, counts.current(), counts.required());
        return progress.completed() ? text.get(LANG + "completed", line) : line;
    }

    private static String shortName(String value) {
        StringBuilder name = new StringBuilder();
        int length = 0;
        for (int offset = 0; offset < value.length();) {
            int codePoint = value.codePointAt(offset);
            offset += Character.charCount(codePoint);
            if (codePoint == '§') {
                if (offset < value.length()) offset += Character.charCount(value.codePointAt(offset));
                continue;
            }
            if (length == MAX_NAME_CODE_POINTS) {
                name.setLength(name.offsetByCodePoints(0, MAX_NAME_CODE_POINTS - 1));
                return name.toString().stripTrailing() + "…";
            }
            name.appendCodePoint(Character.isISOControl(codePoint) ? ' ' : codePoint);
            length++;
        }
        return name.toString().strip();
    }

    @FunctionalInterface
    interface Text {
        String get(String key, Object... arguments);
    }

    private record Counts(long current, long required) {}
    private record Progress(Counts counts, boolean completed) {}
    private record View(QuestTooltipIndex index, ItemKey sampledItem, List<Progress> progress) {}
}
