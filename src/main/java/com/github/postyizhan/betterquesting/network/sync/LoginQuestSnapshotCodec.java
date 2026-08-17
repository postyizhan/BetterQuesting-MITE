package com.github.postyizhan.betterquesting.network.sync;

import com.github.postyizhan.betterquesting.api.enums.EnumLogic;
import com.github.postyizhan.betterquesting.api.enums.EnumQuestVisibility;
import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.network.BoundedNbtWireCodec;
import com.github.postyizhan.betterquesting.network.NbtLimits;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTBase;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

/** Exact-schema bounded NBT codec for server-authored login quest definitions. */
public final class LoginQuestSnapshotCodec {
    private static final String QUESTS = "quests";
    private static final String QUEST_ID = "questId";
    private static final String NAME = "name";
    private static final String DESCRIPTION = "description";
    private static final String VISIBILITY = "visibility";
    private static final String QUEST_LOGIC = "questLogic";
    private static final String TASK_LOGIC = "taskLogic";
    private static final String REPEAT_TIME = "repeatTime";
    private static final String REPEAT_RELATIVE = "repeatRelative";
    private static final String LOCKED_PROGRESS = "lockedProgress";
    private static final String AUTO_CLAIM = "autoClaim";
    private static final String SILENT = "silent";
    private static final String MAIN = "main";
    private static final String GLOBAL = "global";
    private static final String GLOBAL_SHARE = "globalShare";
    private static final String SIMULTANEOUS = "simultaneous";
    private static final String COUNT_AS_QUEST = "countAsQuest";
    private static final String REQUIREMENTS = "requirements";
    private static final String REQUIREMENT_TYPE = "requirementType";
    private static final int TAG_BYTE = 1;
    private static final int TAG_INT = 3;
    private static final int TAG_STRING = 8;
    private static final int TAG_LIST = 9;
    private static final int TAG_COMPOUND = 10;

    public static final int MIN_ENCODED_BYTES = 18;
    public static final int MAX_ENCODED_BYTES = 8_388_544;
    private static final NbtLimits LIMITS = new NbtLimits(
        6,
        1_376_258,
        17,
        65_536,
        LoginQuestSnapshot.MAX_DESCRIPTION_UTF16,
        0,
        0,
        MAX_ENCODED_BYTES);

    private LoginQuestSnapshotCodec() {
    }

    public static byte[] encode(LoginQuestSnapshot snapshot) {
        if (snapshot == null) {
            throw new NullPointerException("snapshot");
        }
        NBTTagCompound root = new NBTTagCompound();
        NBTTagList questList = emptyOrTypedList();
        for (LoginQuestSnapshot.Quest quest : snapshot.quests()) {
            NBTTagCompound serialized = new NBTTagCompound();
            serialized.setString(QUEST_ID, quest.questId().toString());
            serialized.setString(NAME, quest.name());
            serialized.setString(DESCRIPTION, quest.description());
            serialized.setString(VISIBILITY, quest.visibility().name());
            serialized.setString(QUEST_LOGIC, quest.questLogic().name());
            serialized.setString(TASK_LOGIC, quest.taskLogic().name());
            serialized.setInteger(REPEAT_TIME, quest.repeatTime());
            serialized.setBoolean(REPEAT_RELATIVE, quest.repeatRelative());
            serialized.setBoolean(LOCKED_PROGRESS, quest.lockedProgress());
            serialized.setBoolean(AUTO_CLAIM, quest.autoClaim());
            serialized.setBoolean(SILENT, quest.silent());
            serialized.setBoolean(MAIN, quest.main());
            serialized.setBoolean(GLOBAL, quest.global());
            serialized.setBoolean(GLOBAL_SHARE, quest.globalShare());
            serialized.setBoolean(SIMULTANEOUS, quest.simultaneous());
            serialized.setBoolean(COUNT_AS_QUEST, quest.countAsQuest());
            NBTTagList requirements = emptyOrTypedList();
            for (LoginQuestSnapshot.Requirement requirement : quest.requirements()) {
                NBTTagCompound serializedRequirement = new NBTTagCompound();
                serializedRequirement.setString(QUEST_ID, requirement.questId().toString());
                serializedRequirement.setString(
                    REQUIREMENT_TYPE, requirement.requirementType().name());
                requirements.appendTag(serializedRequirement);
            }
            serialized.setTag(REQUIREMENTS, requirements);
            questList.appendTag(serialized);
        }
        root.setTag(QUESTS, questList);
        byte[] encoded = BoundedNbtWireCodec.encode(root, LIMITS);
        if (encoded.length < MIN_ENCODED_BYTES || encoded.length > MAX_ENCODED_BYTES) {
            throw new IllegalArgumentException("login quest snapshot has an invalid wire size");
        }
        return encoded;
    }

    public static Optional<LoginQuestSnapshot> decode(byte[] encoded) {
        if (encoded == null || encoded.length < MIN_ENCODED_BYTES
            || encoded.length > MAX_ENCODED_BYTES) {
            return Optional.empty();
        }
        if (!passesWirePreflight(encoded)) {
            return Optional.empty();
        }
        Optional<NBTTagCompound> decoded = BoundedNbtWireCodec.decode(encoded, LIMITS);
        if (decoded.isEmpty()) {
            return Optional.empty();
        }
        try {
            NBTTagCompound root = decoded.orElseThrow();
            if (root.getName() == null || !root.getName().isEmpty()
                || root.getTags().size() != 1
                || NbtCompat.getTagId(root, QUESTS) != TAG_LIST) {
                return Optional.empty();
            }
            NBTBase questTag = root.getTag(QUESTS);
            if (!(questTag instanceof NBTTagList questList)
                || !hasCompoundElementType(questList)
                || questList.tagCount() > LoginQuestSnapshot.MAX_QUESTS) {
                return Optional.empty();
            }

            Set<UUID> questIds = new HashSet<>();
            ArrayList<LoginQuestSnapshot.Quest> quests = new ArrayList<>(questList.tagCount());
            UUID previousQuest = null;
            int totalRequirements = 0;
            for (int questIndex = 0; questIndex < questList.tagCount(); questIndex++) {
                NBTBase rawQuest = questList.tagAt(questIndex);
                if (!(rawQuest instanceof NBTTagCompound quest)
                    || !hasExactFields(quest, 17, QUEST_ID, NAME, DESCRIPTION, VISIBILITY,
                        QUEST_LOGIC, TASK_LOGIC, REPEAT_TIME, REPEAT_RELATIVE,
                        LOCKED_PROGRESS, AUTO_CLAIM, SILENT, MAIN, GLOBAL, GLOBAL_SHARE,
                        SIMULTANEOUS, COUNT_AS_QUEST, REQUIREMENTS)
                    || NbtCompat.getTagId(quest, QUEST_ID) != TAG_STRING
                    || NbtCompat.getTagId(quest, NAME) != TAG_STRING
                    || NbtCompat.getTagId(quest, DESCRIPTION) != TAG_STRING
                    || NbtCompat.getTagId(quest, VISIBILITY) != TAG_STRING
                    || NbtCompat.getTagId(quest, QUEST_LOGIC) != TAG_STRING
                    || NbtCompat.getTagId(quest, TASK_LOGIC) != TAG_STRING
                    || NbtCompat.getTagId(quest, REPEAT_TIME) != TAG_INT
                    || NbtCompat.getTagId(quest, REPEAT_RELATIVE) != TAG_BYTE
                    || NbtCompat.getTagId(quest, LOCKED_PROGRESS) != TAG_BYTE
                    || NbtCompat.getTagId(quest, AUTO_CLAIM) != TAG_BYTE
                    || NbtCompat.getTagId(quest, SILENT) != TAG_BYTE
                    || NbtCompat.getTagId(quest, MAIN) != TAG_BYTE
                    || NbtCompat.getTagId(quest, GLOBAL) != TAG_BYTE
                    || NbtCompat.getTagId(quest, GLOBAL_SHARE) != TAG_BYTE
                    || NbtCompat.getTagId(quest, SIMULTANEOUS) != TAG_BYTE
                    || NbtCompat.getTagId(quest, COUNT_AS_QUEST) != TAG_BYTE
                    || NbtCompat.getTagId(quest, REQUIREMENTS) != TAG_LIST) {
                    return Optional.empty();
                }
                UUID questId = canonicalUuid(quest.getString(QUEST_ID));
                if (previousQuest != null && previousQuest.compareTo(questId) >= 0) {
                    return Optional.empty();
                }
                previousQuest = questId;
                if (!questIds.add(questId)) {
                    return Optional.empty();
                }
                EnumQuestVisibility visibility = enumValue(
                    EnumQuestVisibility.class, quest.getString(VISIBILITY));
                EnumLogic questLogic = enumValue(EnumLogic.class, quest.getString(QUEST_LOGIC));
                EnumLogic taskLogic = enumValue(EnumLogic.class, quest.getString(TASK_LOGIC));
                NBTBase requirementTag = quest.getTag(REQUIREMENTS);
                if (!(requirementTag instanceof NBTTagList requirementList)
                    || !hasCompoundElementType(requirementList)
                    || requirementList.tagCount() > LoginQuestSnapshot.MAX_REQUIREMENTS_PER_QUEST) {
                    return Optional.empty();
                }
                ArrayList<LoginQuestSnapshot.Requirement> requirements =
                    new ArrayList<>(requirementList.tagCount());
                Set<UUID> requirementIds = new HashSet<>();
                UUID previousRequirement = null;
                for (int requirementIndex = 0;
                    requirementIndex < requirementList.tagCount(); requirementIndex++) {
                    NBTBase rawRequirement = requirementList.tagAt(requirementIndex);
                    if (!(rawRequirement instanceof NBTTagCompound requirement)
                        || !hasExactFields(requirement, 2, QUEST_ID, REQUIREMENT_TYPE)
                        || NbtCompat.getTagId(requirement, QUEST_ID) != TAG_STRING
                        || NbtCompat.getTagId(requirement, REQUIREMENT_TYPE) != TAG_STRING) {
                        return Optional.empty();
                    }
                    UUID requirementId = canonicalUuid(requirement.getString(QUEST_ID));
                    if (previousRequirement != null
                        && previousRequirement.compareTo(requirementId) >= 0) {
                        return Optional.empty();
                    }
                    previousRequirement = requirementId;
                    if (!requirementIds.add(requirementId)) {
                        return Optional.empty();
                    }
                    IQuest.RequirementType type = enumValue(
                        IQuest.RequirementType.class, requirement.getString(REQUIREMENT_TYPE));
                    requirements.add(new LoginQuestSnapshot.Requirement(requirementId, type));
                }
                totalRequirements += requirements.size();
                if (totalRequirements > LoginQuestSnapshot.MAX_TOTAL_REQUIREMENTS) {
                    return Optional.empty();
                }
                quests.add(new LoginQuestSnapshot.Quest(
                    questId,
                    quest.getString(NAME),
                    quest.getString(DESCRIPTION),
                    visibility,
                    questLogic,
                    taskLogic,
                    quest.getInteger(REPEAT_TIME),
                    quest.getBoolean(REPEAT_RELATIVE),
                    quest.getBoolean(LOCKED_PROGRESS),
                    quest.getBoolean(AUTO_CLAIM),
                    quest.getBoolean(SILENT),
                    quest.getBoolean(MAIN),
                    quest.getBoolean(GLOBAL),
                    quest.getBoolean(GLOBAL_SHARE),
                    quest.getBoolean(SIMULTANEOUS),
                    quest.getBoolean(COUNT_AS_QUEST),
                    requirements));
            }
            return Optional.of(new LoginQuestSnapshot(quests));
        } catch (RuntimeException invalid) {
            return Optional.empty();
        }
    }

    private static <T extends Enum<T>> T enumValue(Class<T> type, String value) {
        return Enum.valueOf(type, value);
    }

    private static boolean hasExactFields(NBTTagCompound compound, int count, String... names) {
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

    private static UUID canonicalUuid(String value) {
        UUID id = UUID.fromString(value);
        if (!id.toString().equals(value)) {
            throw new IllegalArgumentException("UUID is not canonical");
        }
        return id;
    }

    private static boolean hasCompoundElementType(NBTTagList list) {
        return list.tagCount() == 0 || list.tagAt(0).getId() == TAG_COMPOUND;
    }

    private static boolean isPayloadTag(int tagId) {
        return tagId >= TAG_BYTE && tagId <= 11;
    }

    private static boolean hasCanonicalListTypes(byte[] encoded) {
        try {
            DataInputStream input = new DataInputStream(new ByteArrayInputStream(encoded));
            if (readTagId(input) != TAG_COMPOUND) {
                return false;
            }
            if (readModifiedUtfString(input, 0) == null) {
                return false;
            }
            return readPayload(input, TAG_COMPOUND, null, 1, new int[1])
                && input.available() == 0;
        } catch (IOException | RuntimeException malformed) {
            return false;
        }
    }

    static boolean passesWirePreflight(byte[] encoded) {
        return encoded != null && hasCanonicalListTypes(encoded);
    }

    private static boolean readPayload(
        DataInputStream input, int type, String fieldName, int depth, int[] totalNodes
    ) throws IOException {
        if (depth > LIMITS.maxDepth() || ++totalNodes[0] > LIMITS.maxTotalNodes()) {
            return false;
        }
        switch (type) {
            case 1 -> input.readByte();
            case 2 -> input.readShort();
            case 3 -> input.readInt();
            case 4 -> input.readLong();
            case 5 -> input.readFloat();
            case 6 -> input.readDouble();
            case 7 -> {
                int length = input.readInt();
                if (length < 0) {
                    return false;
                }
                input.skipNBytes(length);
            }
            case TAG_STRING -> {
                int maximum = NAME.equals(fieldName)
                    ? LoginQuestSnapshot.MAX_NAME_UTF16
                    : LoginQuestSnapshot.MAX_DESCRIPTION_UTF16;
                if (!readModifiedUtf(input, maximum)) {
                    return false;
                }
            }
            case TAG_LIST -> {
                int elementType = readTagId(input);
                int count = input.readInt();
                if (count < 0 || count > LIMITS.maxListItems()
                    || (count == 0 && elementType != 1)
                    || (count > 0 && elementType != TAG_COMPOUND)) {
                    return false;
                }
                for (int index = 0; index < count; index++) {
                    if (!readPayload(input, elementType, null, depth + 1, totalNodes)) {
                        return false;
                    }
                }
            }
            case TAG_COMPOUND -> {
                int childType;
                int entries = 0;
                while ((childType = readTagId(input)) != 0) {
                    if (++entries > LIMITS.maxCompoundEntries() || !isPayloadTag(childType)) {
                        return false;
                    }
                    String childName = readModifiedUtfString(input, 256);
                    if (childName == null
                        || !readPayload(input, childType, childName, depth + 1, totalNodes)) {
                        return false;
                    }
                }
            }
            case 11 -> {
                int length = input.readInt();
                if (length < 0) {
                    return false;
                }
                input.skipNBytes(Math.multiplyExact(length, Integer.BYTES));
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private static boolean readModifiedUtf(DataInputStream input, int maximumCharacters)
        throws IOException {
        int byteLength = input.readUnsignedShort();
        int characters = 0;
        int consumed = 0;
        while (consumed < byteLength) {
            int first = input.readUnsignedByte();
            consumed++;
            int width;
            if (first >= 0x01 && first <= 0x7f) {
                width = 1;
            } else if (first == 0xc0) {
                width = 2;
            } else if (first >= 0xc2 && first <= 0xdf) {
                width = 2;
            } else if (first >= 0xe0 && first <= 0xef) {
                width = 3;
            } else {
                return false;
            }
            if (consumed + width - 1 > byteLength) {
                return false;
            }
            int second = 0;
            for (int index = 1; index < width; index++) {
                int continuation = input.readUnsignedByte();
                consumed++;
                if ((continuation & 0xc0) != 0x80) {
                    return false;
                }
                if (index == 1) {
                    second = continuation;
                }
            }
            if ((first == 0xc0 && second != 0x80)
                || (first == 0xe0 && second < 0xa0)) {
                return false;
            }
            characters++;
            if (characters > maximumCharacters) {
                return false;
            }
        }
        return consumed == byteLength;
    }

    private static String readModifiedUtfString(DataInputStream input, int maximumCharacters)
        throws IOException {
        int byteLength = input.readUnsignedShort();
        StringBuilder value = new StringBuilder(Math.min(byteLength, maximumCharacters));
        int consumed = 0;
        while (consumed < byteLength) {
            int first = input.readUnsignedByte();
            consumed++;
            int width;
            if (first >= 0x01 && first <= 0x7f) {
                width = 1;
            } else if (first == 0xc0 || (first >= 0xc2 && first <= 0xdf)) {
                width = 2;
            } else if (first >= 0xe0 && first <= 0xef) {
                width = 3;
            } else {
                return null;
            }
            if (consumed + width - 1 > byteLength) {
                return null;
            }
            int second = 0;
            if (width > 1) {
                second = input.readUnsignedByte();
                consumed++;
                if ((second & 0xc0) != 0x80) {
                    return null;
                }
            }
            if (width == 2) {
                if (first == 0xc0 && second != 0x80) {
                    return null;
                }
                value.append((char) (((first & 0x1f) << 6) | (second & 0x3f)));
            } else if (width == 3) {
                int third = input.readUnsignedByte();
                consumed++;
                if ((third & 0xc0) != 0x80 || (first == 0xe0 && second < 0xa0)) {
                    return null;
                }
                value.append((char) (((first & 0x0f) << 12)
                    | ((second & 0x3f) << 6) | (third & 0x3f)));
            } else {
                value.append((char) first);
            }
            if (value.length() > maximumCharacters) {
                return null;
            }
        }
        return value.toString();
    }

    private static int readTagId(DataInputStream input) throws IOException {
        int diskId = input.readByte();
        return diskId > 0 ? 128 - diskId : diskId;
    }

    private static NBTTagList emptyOrTypedList() {
        NBTTagList list = new NBTTagList();
        list.appendTag(new NBTTagCompound());
        list.removeTag(0);
        return list;
    }
}
