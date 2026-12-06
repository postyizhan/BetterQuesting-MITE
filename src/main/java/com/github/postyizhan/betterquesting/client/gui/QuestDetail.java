package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Detached presentation of a quest definition, shared by the remote and integrated quest books. */
public record QuestDetail(String title, String description, List<String> objectives, List<Reward> rewards) {
    public QuestDetail {
        objectives = List.copyOf(objectives);
        rewards = List.copyOf(rewards);
    }

    public record Reward(String name, List<ItemSlotView.Stack> items, int choiceSlot, List<Integer> optionIndices) {
        public Reward {
            items = List.copyOf(items);
            optionIndices = List.copyOf(optionIndices);
        }

        public Reward(String name, List<ItemSlotView.Stack> items) {
            this(name, items, -1, List.of());
        }
    }

    public static QuestDetail capture(IQuest quest) {
        return new QuestDetail(quest.getProperty(NativeProps.NAME), quest.getProperty(NativeProps.DESC),
            quest.getTasks().getEntries().stream().map(DBEntry::getValue).filter(Objects::nonNull)
                .map(task -> task.getUnlocalisedName()).toList(),
            quest.getRewards().getEntries().stream().filter(entry -> entry.getValue() != null)
                .map(QuestDetail::captureReward).toList());
    }

    private static Reward captureReward(DBEntry<IReward> entry) {
        IReward reward = entry.getValue();
        String name = reward.getUnlocalisedName();
        if (reward instanceof RewardChoice choice) {
            List<ItemSlotView.Stack> items = new ArrayList<>();
            List<Integer> indices = new ArrayList<>();
            for (int index = 0; index < choice.choices.size(); index++) {
                if (!choice.hasClaimableOption(index)) continue;
                ItemTypeSpec spec = choice.choices.get(index);
                items.add(new ItemSlotView.Stack(spec, spec.amount));
                indices.add(index);
            }
            return new Reward(name, items, entry.getID(), indices);
        }
        return new Reward(name, reward instanceof RewardItem item ? item.items.stream()
            .filter(spec -> spec != null && spec.amount > 0)
            .map(spec -> new ItemSlotView.Stack(spec, spec.amount)).toList() : List.of());
    }
}
