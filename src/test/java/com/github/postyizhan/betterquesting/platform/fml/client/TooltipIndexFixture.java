package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.platform.fml.client.QuestTooltipIndex.ItemKey;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestTooltipIndex.ItemType;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.storage.QuestPerformanceFixture;
import java.util.HashMap;
import java.util.Map;
import java.util.function.IntSupplier;

/** Accesses the package-private production index from the benchmark without a game item registry. */
public final class TooltipIndexFixture {
    private static final int FIRST_ITEM_ID = 1_000;
    private static final Map<String, ItemType> ITEM_TYPES = itemTypes();

    private final QuestTooltipIndex index;

    public TooltipIndexFixture(QuestDatabase database) {
        index = QuestTooltipIndex.build(database, ITEM_TYPES::get);
    }

    public IntSupplier lookup(int variant, int subtype) {
        var key = new ItemKey(FIRST_ITEM_ID + variant, subtype);
        return () -> {
            var matches = index.find(key);
            return matches.shown().size() + matches.more();
        };
    }

    private static Map<String, ItemType> itemTypes() {
        Map<String, ItemType> types = new HashMap<>();
        for (int variant = 0; variant < QuestPerformanceFixture.MATERIALS; variant++) {
            types.put(QuestPerformanceFixture.materialName(variant),
                new ItemType(FIRST_ITEM_ID + variant, variant % 4 == 1));
        }
        return Map.copyOf(types);
    }
}
