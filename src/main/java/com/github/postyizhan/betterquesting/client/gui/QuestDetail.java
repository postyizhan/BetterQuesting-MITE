package com.github.postyizhan.betterquesting.client.gui;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.questing.rewards.IReward;
import com.github.postyizhan.betterquesting.api.storage.DBEntry;
import com.github.postyizhan.betterquesting.standard.rewards.RewardChoice;
import com.github.postyizhan.betterquesting.standard.rewards.RewardItem;
import com.github.postyizhan.betterquesting.standard.tasks.ItemTypeSpec;
import java.util.List;
import java.util.Objects;

/** Detached presentation of a quest definition, shared by the remote and integrated quest books. */
public record QuestDetail(String title, String description, List<String> objectives, List<Reward> rewards) {
    public QuestDetail {
        objectives = List.copyOf(objectives);
        rewards = List.copyOf(rewards);
    }

    public record Reward(String name, List<ItemSlotView.Stack> items) {
        public Reward {
            items = List.copyOf(items);
        }
    }

    public static QuestDetail capture(IQuest quest) {
        return new QuestDetail(quest.getProperty(NativeProps.NAME), quest.getProperty(NativeProps.DESC),
            quest.getTasks().getEntries().stream().map(DBEntry::getValue).filter(Objects::nonNull)
                .map(task -> task.getUnlocalisedName()).toList(),
            quest.getRewards().getEntries().stream().map(DBEntry::getValue).filter(Objects::nonNull)
                .map(QuestDetail::captureReward).toList());
    }

    private static Reward captureReward(IReward reward) {
        List<ItemTypeSpec> items = List.of();
        if (reward instanceof RewardItem item) {
            items = item.items;
        } else if (reward instanceof RewardChoice choice) {
            items = choice.choices;
        }
        return new Reward(reward.getUnlocalisedName(), items.stream()
            .filter(item -> item != null && item.amount > 0)
            .map(item -> new ItemSlotView.Stack(item, item.amount)).toList());
    }
}
