package com.github.postyizhan.betterquesting.standard.tasks;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import java.util.Arrays;
import java.util.List;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;

/** NBT storage shared by tasks that track one count per requirement. */
final class TaskProgressArrayNbt {
    private static final String DATA = "data";
    private static final int TAG_LIST = 9;
    private static final int TAG_INT_ARRAY = 11;

    private TaskProgressArrayNbt() {
    }

    static int[] read(NBTTagCompound nbt, int requirementCount) {
        int[] progress = new int[requirementCount];
        int dataId = NbtCompat.getTagId(nbt, DATA);
        if (dataId == TAG_LIST) {
            List<NBTBase> elements = NbtCompat.elements(nbt.getTagList(DATA));
            for (int i = 0; i < progress.length && i < elements.size(); i++) {
                NBTBase element = elements.get(i);
                progress[i] = NbtNumbers.isNumeric(element) ? NbtNumbers.readAsInt(element) : 0;
            }
        } else if (dataId == TAG_INT_ARRAY) {
            int[] data = nbt.getIntArray(DATA);
            System.arraycopy(data, 0, progress, 0, Math.min(data.length, progress.length));
        }
        return progress;
    }

    static void write(NBTTagCompound nbt, int[] progress) {
        nbt.setIntArray(DATA, progress == null ? new int[0] : Arrays.copyOf(progress, progress.length));
    }
}
