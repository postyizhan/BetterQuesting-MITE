package com.github.postyizhan.betterquesting.client.importers;

import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import java.util.List;
import java.util.UUID;
import net.minecraft.NBTTagList;

/**
 * Isolated staging quest database that ignores progress serialization during imports.
 */
public class ImportedQuests extends QuestDatabase {
    @Override
    public NBTTagList writeProgressToNBT(NBTTagList nbt, List<UUID> users) {
        return nbt;
    }

    @Override
    public void readProgressFromNBT(NBTTagList nbt, boolean merge) {
    }
}
