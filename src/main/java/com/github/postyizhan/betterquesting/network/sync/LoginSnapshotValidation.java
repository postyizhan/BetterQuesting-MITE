package com.github.postyizhan.betterquesting.network.sync;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

final class LoginSnapshotValidation {
    static final int TAG_COMPOUND = 10;

    private LoginSnapshotValidation() {
    }

    static void validateText(String value, int maximum, String field) {
        Objects.requireNonNull(value, field);
        if (value.length() > maximum) {
            throw new IllegalArgumentException(field + " exceeds the UTF-16 bound");
        }
        for (int index = 0; index < value.length(); index++) {
            char current = value.charAt(index);
            if (Character.isHighSurrogate(current)) {
                if (index + 1 >= value.length()
                    || !Character.isLowSurrogate(value.charAt(index + 1))) {
                    throw new IllegalArgumentException(field + " contains an unpaired surrogate");
                }
                index++;
            } else if (Character.isLowSurrogate(current)) {
                throw new IllegalArgumentException(field + " contains an unpaired surrogate");
            }
        }
    }

    static boolean hasExactFields(NBTTagCompound compound, int count, String... names) {
        if (compound.getName() == null || !compound.getName().isEmpty()
            || compound.getTags().size() != count) {
            return false;
        }
        for (String name : names) {
            if (compound.getTag(name) == null) {
                return false;
            }
        }
        return true;
    }

    static UUID canonicalUuid(String value) {
        UUID id = UUID.fromString(value);
        if (!id.toString().equals(value)) {
            throw new IllegalArgumentException("UUID is not canonical");
        }
        return id;
    }

    static boolean hasCompoundElementType(NBTTagList list) {
        return list.tagCount() == 0 || list.tagAt(0).getId() == TAG_COMPOUND;
    }
}
