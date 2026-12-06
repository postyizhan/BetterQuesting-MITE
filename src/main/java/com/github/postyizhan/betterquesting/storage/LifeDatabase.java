package com.github.postyizhan.betterquesting.storage;

import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.storage.ILifeDatabase;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

public final class LifeDatabase implements ILifeDatabase {
    public static final LifeDatabase INSTANCE = new LifeDatabase();
    private static final String ZERO_LIFE_ACTION = "zeroLifeAction";
    private static final String REDEEMED_HEARTS = "redeemedHearts";

    public enum ZeroLifeAction {
        BLOCK_RESPAWN, SPECTATE, KICK
    }

    private final Map<UUID, Integer> playerLives = new LinkedHashMap<>();
    private final Set<UUID> redeemedHearts = new HashSet<>();
    private ZeroLifeAction zeroLifeAction = ZeroLifeAction.BLOCK_RESPAWN;

    @Override
    public synchronized int getLives(UUID uuid) {
        Objects.requireNonNull(uuid, "uuid");
        return playerLives.computeIfAbsent(uuid, ignored -> defaultLives());
    }

    public synchronized int peekLives(UUID uuid) {
        Objects.requireNonNull(uuid, "uuid");
        return playerLives.getOrDefault(uuid, defaultLives());
    }

    @Override
    public synchronized void setLives(UUID uuid, int value) {
        Objects.requireNonNull(uuid, "uuid");
        playerLives.put(uuid, clampLives(value));
    }

    public synchronized int resetLives(UUID uuid) {
        playerLives.remove(Objects.requireNonNull(uuid, "uuid"));
        return defaultLives();
    }

    public synchronized ZeroLifeAction zeroLifeAction() {
        return zeroLifeAction;
    }

    public synchronized boolean hasRedeemedHeart(UUID heartId) {
        return redeemedHearts.contains(heartId);
    }

    public synchronized void rememberRedeemedHeart(UUID heartId) {
        redeemedHearts.add(Objects.requireNonNull(heartId, "heartId"));
    }

    private static int defaultLives() {
        return clampLives(QuestSettings.INSTANCE.getProperty(NativeProps.LIVES_DEF));
    }

    private static int clampLives(int value) {
        return Math.max(0, Math.min(value, QuestSettings.INSTANCE.getProperty(NativeProps.LIVES_MAX)));
    }

    synchronized LifeDatabase copy() {
        LifeDatabase copy = new LifeDatabase();
        copy.replaceWith(this);
        return copy;
    }

    synchronized void replaceWith(LifeDatabase snapshot) {
        playerLives.clear();
        playerLives.putAll(snapshot.playerLives);
        redeemedHearts.clear();
        redeemedHearts.addAll(snapshot.redeemedHearts);
        zeroLifeAction = snapshot.zeroLifeAction;
    }

    @Override
    public synchronized NBTTagCompound writeToNBT(NBTTagCompound nbt, List<UUID> users) {
        NBTTagList serialized = new NBTTagList();
        List<Map.Entry<UUID, Integer>> entries = new ArrayList<>(playerLives.entrySet());
        entries.sort(Map.Entry.comparingByKey(Comparator.comparing(UUID::toString)));
        for (Map.Entry<UUID, Integer> entry : entries) {
            if (users != null && !users.contains(entry.getKey())) continue;
            NBTTagCompound player = new NBTTagCompound();
            player.setString("uuid", entry.getKey().toString());
            player.setInteger("lives", entry.getValue());
            serialized.appendTag(player);
        }
        nbt.setTag("playerLives", serialized);
        if (users == null) {
            nbt.setString(ZERO_LIFE_ACTION, zeroLifeAction.name());
            NBTTagList receipts = new NBTTagList();
            redeemedHearts.stream().sorted().forEach(id -> {
                NBTTagCompound receipt = new NBTTagCompound();
                receipt.setString("id", id.toString());
                receipts.appendTag(receipt);
            });
            nbt.setTag(REDEEMED_HEARTS, receipts);
        }
        return nbt;
    }

    @Override
    public synchronized void readFromNBT(NBTTagCompound nbt, boolean merge) {
        if (!merge) {
            reset();
            if (nbt.hasKey(ZERO_LIFE_ACTION)) {
                if (NbtCompat.getTagId(nbt, ZERO_LIFE_ACTION) != 8) {
                    throw new IllegalArgumentException("Invalid zero-life action");
                }
                zeroLifeAction = ZeroLifeAction.valueOf(nbt.getString(ZERO_LIFE_ACTION));
            }
            if (nbt.hasKey(REDEEMED_HEARTS)) {
                if (NbtCompat.getTagId(nbt, REDEEMED_HEARTS) != 9) {
                    throw new IllegalArgumentException("Invalid extra life receipts");
                }
                NBTTagList receipts = nbt.getTagList(REDEEMED_HEARTS);
                for (int index = 0; index < receipts.tagCount(); index++) {
                    NBTTagCompound receipt = NbtCompat.getCompoundAt(receipts, index);
                    if (receipt == null || NbtCompat.getTagId(receipt, "id") != 8) {
                        throw new IllegalArgumentException("Invalid extra life receipt");
                    }
                    String text = receipt.getString("id");
                    UUID id = UUID.fromString(text);
                    if (!id.toString().equalsIgnoreCase(text)) {
                        throw new IllegalArgumentException("Invalid extra life receipt ID");
                    }
                    redeemedHearts.add(id);
                }
            }
        }
        NBTTagList serialized = NbtCompat.getListOrEmpty(nbt, "playerLives");
        for (int index = 0; index < serialized.tagCount(); index++) {
            NBTTagCompound player = NbtCompat.getCompoundAt(serialized, index);
            if (player == null) continue;
            try {
                playerLives.put(UUID.fromString(player.getString("uuid")), player.getInteger("lives"));
            } catch (RuntimeException ignored) {
            }
        }
    }

    @Override
    public synchronized void reset() {
        playerLives.clear();
        redeemedHearts.clear();
        zeroLifeAction = ZeroLifeAction.BLOCK_RESPAWN;
    }
}
