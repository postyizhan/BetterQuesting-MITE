package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.properties.NativeProps;
import com.github.postyizhan.betterquesting.api.questing.rewards.RewardClaimTarget;
import com.github.postyizhan.betterquesting.api.util.NbtTagComparison;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Actor;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.BlockBreak;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.BlockPosition;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.BlockSample;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Changes;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.HeldItem;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Interact;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Kill;
import com.github.postyizhan.betterquesting.platform.fml.QuestPollingBridge.ExperienceAccess;
import com.github.postyizhan.betterquesting.platform.fml.QuestPollingBridge.PlayerView;
import com.github.postyizhan.betterquesting.platform.fml.QuestPollingBridge.ScoreReading;
import com.github.postyizhan.betterquesting.platform.fml.QuestPollingBridge.XpReading;
import com.github.postyizhan.betterquesting.platform.fml.mixin.EntityListAccessor;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestTickDriver;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.github.postyizhan.betterquesting.standard.tasks.TaskLocation;
import com.github.postyizhan.betterquesting.standard.tasks.TaskMeeting;
import com.github.postyizhan.betterquesting.standard.tasks.TaskRetrieval;
import com.github.postyizhan.betterquesting.storage.QuestSettings;
import com.google.common.base.Suppliers;
import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import moddedmite.rustedironcore.api.event.Handlers;
import moddedmite.rustedironcore.api.event.listener.IEntityEventListener;
import net.minecraft.Block;
import net.minecraft.DamageSource;
import net.minecraft.Entity;
import net.minecraft.EntityList;
import net.minecraft.EntityLivingBase;
import net.minecraft.EntityPlayer;
import net.minecraft.EnumGameType;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.MathHelper;
import net.minecraft.NBTTagCompound;
import net.minecraft.RaycastCollision;
import net.minecraft.Score;
import net.minecraft.ScoreObjective;
import net.minecraft.Scoreboard;
import net.minecraft.ServerPlayer;
import net.minecraft.SlotCrafting;
import net.minecraft.Vec3;
import net.minecraft.World;
import net.minecraft.WorldServer;
import net.minecraft.server.MinecraftServer;

/** Collects gameplay events in the owning server thread and hands them to the quest bridge. */
public final class MiteQuestEvents {
    private static final String PLAYER_ID = "Player";
    private static final BlockSample NO_BLOCK = new BlockSample(null, 0, null);
    private static final HeldItem EMPTY_HAND = new HeldItem(null, 0, false, null, id -> false);
    private static volatile Session current;

    private MiteQuestEvents() {}

    static void register() {
        Handlers.Command.register(event -> event.register(new OptionalRetrievalSkipCommand()));
        Handlers.EntityEvent.register(new IEntityEventListener() {
            @Override
            public void onDeath(EntityLivingBase victim, DamageSource source) {
                if (!(victim instanceof ServerPlayer)) onEntityDeath(victim, source);
            }
        });
    }

    static void onServerStarted(MinecraftServer server) {
        QuestProgressLifecycle progress = CommonBootstrap.writableQuestProgress(server);
        PartyManager parties = CommonBootstrap.partyManagerActiveForSync(server) ? PartyManager.INSTANCE : null;
        if (progress == null) {
            current = null;
            return;
        }
        var partyRewards = new PartyRewardDistribution(QuestDatabase.INSTANCE, progress,
            CommonBootstrap.questLootGroups(server), () -> onlineRewardPlayers(server));
        var bridge = new QuestEventBridge(QuestDatabase.INSTANCE, parties, progress,
            changes -> sync(server, changes), System::currentTimeMillis, partyRewards);
        current = new Session(server, Thread.currentThread(), bridge, new QuestPollingBridge(bridge));
    }

    static void onServerStopping(MinecraftServer server) {
        Session session = current;
        if (session != null && session.server() == server) current = null;
    }

    static void onPlayerLoggedIn(ServerPlayer player) {
        Session session = sessionFor(player);
        if (session != null && actor(player, player.worldObj).canProgress() && !editMode()) {
            session.polling().connected(player.playerNetServerHandler, xpReading(player), ownScores(player));
        }
    }

    static void onPlayerLoggedOut(ServerPlayer player) {
        Session session = sessionFor(player);
        if (session != null) session.polling().disconnected(player.playerNetServerHandler);
    }

    static void onServerTick(MinecraftServer server) {
        Session session = current;
        if (session == null || session.server() != server || !session.isCurrent()) return;
        if (editMode()) {
            session.polling().reset();
            return;
        }
        int tick = server.getTickCounter();
        session.bridge().drainPending(tick);
        var manager = server.getConfigurationManager();
        if (!QuestPollingBridge.shouldPoll(tick) || manager == null || manager.playerEntityList.isEmpty()) return;
        var tasks = QuestTickDriver.pollTasks(QuestDatabase.INSTANCE);
        for (Object entry : manager.playerEntityList) {
            if (!(entry instanceof ServerPlayer player)) continue;
            try {
                var world = player.worldObj;
                Actor actor = actor(player, world);
                if (!actor.canProgress()) {
                    session.polling().disconnected(player.playerNetServerHandler);
                    continue;
                }
                Scoreboard board = world.getScoreboard();
                var own = board.func_96510_d(player.getEntityName());
                var xp = new ExperienceAccess(() -> xpReading(player), player::getExperienceLevel,
                    EntityPlayer::getExperienceRequired, cost -> player.addExperience(-cost));
                session.polling().poll(tick, tasks, new PlayerView(actor, player.playerNetServerHandler,
                    world.provider.dimensionId, player.posX, player.posY, player.posZ, xp, () -> ownScores(player),
                    name -> scoreReading(board, own, name), task -> passesLocationFilters(player, world, task),
                    task -> meetingCount(player, world, task)));
            } catch (RuntimeException failure) {
                BetterQuestingMod.LOGGER.error("Could not poll BetterQuesting tasks for {}", player.getEntityName(), failure);
            }
        }
    }

    private static XpReading xpReading(ServerPlayer player) {
        return new XpReading(player.experience, player.getExperienceLevel());
    }

    private static Map<String, ScoreReading> ownScores(ServerPlayer player) {
        Map<String, ScoreReading> scores = new HashMap<>();
        Map<?, ?> entries = player.worldObj.getScoreboard().func_96510_d(player.getEntityName());
        entries.forEach((key, value) -> {
            if (key instanceof ScoreObjective objective && value instanceof Score score) {
                scores.put(objective.getName(), new ScoreReading(objective, score.getScorePoints()));
            }
        });
        return scores;
    }

    static ScoreReading scoreReading(Scoreboard board, Map<?, ?> ownScores, String name) {
        ScoreObjective objective = board.getObjective(name);
        if (objective == null) return null;
        return new ScoreReading(objective, ownScores.get(objective) instanceof Score score ? score.getScorePoints() : null);
    }

    private static boolean passesLocationFilters(ServerPlayer player, World world, TaskLocation task) {
        if (task.biome >= 0 && world.getBiomeGenForCoords(MathHelper.floor_double(player.posX),
            MathHelper.floor_double(player.posZ)).biomeID != task.biome) return false;
        if (!task.visible || task.range <= 0) return true;
        var hit = world.getBlockCollisionForVision(
            Vec3.createVectorHelper(player.posX, player.posY + player.getEyeHeight(), player.posZ),
            Vec3.createVectorHelper(task.x, task.y, task.z), false);
        return hit == null || !hit.isBlock();
    }

    private static int meetingCount(ServerPlayer player, World world, TaskMeeting task) {
        if (task.range < 0) return 0;
        Class<?> target = entityClass(task.idName);
        if (target == null) return 0;
        var box = player.boundingBox.expand(task.range, task.range, task.range);
        // Large edited ranges would otherwise iterate every chunk in the rectangle, including unloaded ones.
        var nearby = task.range <= 64 ? world.getEntitiesWithinAABBExcludingEntity(player, box) : world.loadedEntityList;
        int count = 0;
        for (Object candidate : nearby) {
            if (!(candidate instanceof Entity entity) || entity == player || !entity.isEntityAlive()
                || !box.intersectsWith(entity.boundingBox)) continue;
            String id = entity instanceof EntityPlayer ? PLAYER_ID : EntityList.getEntityString(entity);
            if (!task.matchesEntityType(id, target.isInstance(entity))) continue;
            if (!task.ignoreNBT && !NbtTagComparison.compareCompounds(task.targetTags, entityTags(entity), true)) continue;
            if (task.reachedBy(++count)) break;
        }
        return count;
    }

    private static Class<?> entityClass(String id) {
        return PLAYER_ID.equals(id) ? EntityPlayer.class : EntityListAccessor.bq$getStringToClassMapping().get(id);
    }

    private static NBTTagCompound entityTags(Entity entity) {
        NBTTagCompound tags = new NBTTagCompound();
        if (entity instanceof EntityPlayer) {
            tags.setString("id", PLAYER_ID);
            entity.writeToNBT(tags);
        } else {
            entity.writeToNBTOptional(tags);
        }
        return tags;
    }

    static QuestEventBridge stationBridge(MinecraftServer server) {
        Session session = current;
        return session != null && session.server() == server && session.isCurrent() ? session.bridge() : null;
    }

    static boolean detectQuests(ServerPlayer player, java.util.List<UUID> questIds) {
        Session session = sessionFor(player);
        if (session == null || editMode() || questIds == null || questIds.isEmpty()) return false;
        var world = player.worldObj;
        Actor actor = actor(player, world);
        if (!actor.canProgress()) return false;
        int tick = session.server().getTickCounter();
        boolean changedAny = false;
        var inv = player.inventory == null ? null : player.inventory.mainInventory;
        var uniqueIds = new java.util.LinkedHashSet<>(questIds);
        if (inv != null) {
            java.util.List<TaskRetrieval.ObservedItem> observed = new java.util.ArrayList<>();
            for (ItemStack stack : inv) {
                if (stack == null || stack.stackSize <= 0) continue;
                HeldItem item = taskItem(stack);
                if (item.id() == null) continue;
                observed.add(new TaskRetrieval.ObservedItem(item.matchesId(), item.meta(), item.damageable(), item.tags(), stack.stackSize));
            }
            for (UUID questId : uniqueIds) {
                if (questId == null || !(QuestDatabase.INSTANCE.get(questId) instanceof com.github.postyizhan.betterquesting.questing.QuestInstance quest)) {
                    continue;
                }
                if (!actor.canProgress()) break;
                if (!observed.isEmpty()) {
                    changedAny |= session.bridge().onDetectSnapshot(actor.id(), tick, questId, observed) > 0;
                }
                for (var entryTask : quest.getTasks().getEntries()) {
                    if (!(entryTask.getValue() instanceof TaskRetrieval task) || !task.consume) continue;
                    var ref = new com.github.postyizhan.betterquesting.questing.QuestTickDriver.TaskRef(questId, quest, entryTask.getID(), task);
                    for (int slot = 0; slot < inv.length; slot++) {
                        ItemStack stack = inv[slot];
                        if (stack == null || stack.stackSize <= 0) continue;
                        HeldItem item = taskItem(stack);
                        if (item.id() == null) continue;
                        if (!task.canAcceptItem(actor.id(), item.matchesId(), item.meta(), item.damageable(), item.tags())) {
                            continue;
                        }
                        final int slotIdx = slot;
                        int taken = session.bridge().onSubmit(actor.id(), tick, ref, item, stack.stackSize, amount -> {
                            stack.stackSize -= amount;
                            if (stack.stackSize <= 0) {
                                inv[slotIdx] = null;
                            }
                            player.inventory.onInventoryChanged();
                        });
                        if (taken > 0) {
                            changedAny = true;
                        }
                    }
                }
            }
            if (changedAny && player.inventoryContainer != null) {
                player.inventoryContainer.detectAndSendChanges();
            }
        }
        Scoreboard board = world.getScoreboard();
        var own = board.func_96510_d(player.getEntityName());
        var xp = new ExperienceAccess(() -> xpReading(player), player::getExperienceLevel,
            EntityPlayer::getExperienceRequired, cost -> player.addExperience(-cost));
        var tasks = QuestTickDriver.pollTasks(QuestDatabase.INSTANCE).stream()
            .filter(ref -> uniqueIds.contains(ref.questId())).toList();
        if (!tasks.isEmpty()) {
            session.polling().pollNow(tick, tasks, new PlayerView(actor, player.playerNetServerHandler,
                world.provider.dimensionId, player.posX, player.posY, player.posZ, xp, () -> ownScores(player),
                name -> scoreReading(board, own, name), task -> passesLocationFilters(player, world, task),
                task -> meetingCount(player, world, task)));
        }
        return changedAny;
    }

    static boolean skipOptional(ServerPlayer player, UUID quest, int task) {
        Session session = sessionFor(player);
        return session != null && !editMode() && session.bridge().skipOptional(actor(player, player.worldObj),
            session.server().getTickCounter(), quest, task);
    }

    public static CraftCapture beforeCraftPickup(ServerPlayer player, SlotCrafting slot, ItemStack stack) {
        try {
            Session session = sessionFor(player);
            if (session == null || editMode() || player.openContainer != slot.getContainer() || stack == null
                || stack.stackSize <= 0 || slot.getStack() != stack || !player.openContainer.canInteractWith(player)
                || !slot.canPlayerCraftItem(player)) return null;
            Actor actor = actor(player, player.worldObj);
            if (!actor.canProgress()) return null;
            HeldItem item = taskItem(stack);
            return item.id() == null ? null : new CraftCapture(session, actor, item, stack.stackSize);
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("Could not capture BetterQuesting crafting result", failure);
            return null;
        }
    }

    public static void afterCraftPickup(CraftCapture capture) {
        if (capture == null || !capture.session().isCurrent()) return;
        try {
            capture.session().bridge().onCrafted(capture.actor(), capture.session().server().getTickCounter(),
                capture.item(), capture.amount());
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("Could not apply BetterQuesting crafting result", failure);
        }
    }

    private static boolean editMode() {
        return QuestSettings.INSTANCE.getProperty(NativeProps.EDIT_MODE);
    }

    public static BreakCapture beforeBlockRemoval(ServerPlayer player, World world, int x, int y, int z) {
        try {
            Session session = sessionFor(player);
            if (session == null) return null;
            Actor actor = actor(player, world);
            if (!actor.canProgress()) return null;
            BlockSample block = blockAt(world, x, y, z);
            if (block.id() == null) return null;
            return new BreakCapture(session, new BlockBreak(actor, session.server().getTickCounter(),
                new BlockPosition(world.provider.dimensionId, x, y, z), block));
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("Could not capture BetterQuesting block break", failure);
            return null;
        }
    }

    public static void afterBlockRemoval(BreakCapture capture, boolean removed) {
        if (capture == null || !capture.session().isCurrent()) return;
        try {
            BlockBreak event = capture.event();
            int advanced = capture.session().bridge().onBlockBreak(event, removed);
            if (advanced > 0) {
                BetterQuestingMod.LOGGER.debug("BetterQuesting BlockBreak bridged {} at {} for {} player(s)",
                    event.block().id(), event.position(), advanced);
            }
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("Could not apply BetterQuesting block break", failure);
        }
    }

    public static void onEntityDeath(EntityLivingBase victim, DamageSource source) {
        if (victim == null || source == null || !(source.getResponsibleEntity() instanceof ServerPlayer player)
            || victim == player) return;
        try {
            Session session = sessionFor(player);
            if (session == null) return;
            Actor actor = actor(player, victim.worldObj);
            if (!actor.canProgress()) return;
            boolean playerTarget = victim instanceof ServerPlayer;
            String entityId = playerTarget ? PLAYER_ID : EntityList.getEntityString(victim);
            if (entityId == null) return;
            session.bridge().onKill(new Kill(actor, entityId, source.getDamageType(), id -> {
                Class<?> target = entityClass(id);
                return target != null && target.isInstance(victim);
            }, Suppliers.memoize(() -> entityTags(victim))));
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("Could not apply BetterQuesting entity death", failure);
        }
    }

    public static void onBlockHit(ServerPlayer player, World world, int x, int y, int z) {
        applyInteraction(captureInteraction(player, world, true, x, y, z, true));
    }

    public static InteractionCapture beforeRightClick(ServerPlayer player, RaycastCollision hit) {
        if (hit == null) return captureInteraction(player, player.worldObj, false, 0, 0, 0, false);
        if (!hit.isBlock()) return null;
        return captureInteraction(player, hit.world, true, hit.block_hit_x, hit.block_hit_y, hit.block_hit_z, false);
    }

    public static void applyInteraction(InteractionCapture capture) {
        if (capture == null || !capture.session().isCurrent()) return;
        try {
            capture.session().bridge().onInteract(capture.event());
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("Could not apply BetterQuesting item interaction", failure);
        }
    }

    private static InteractionCapture captureInteraction(ServerPlayer player, World world, boolean hasBlock,
                                                          int x, int y, int z, boolean hit) {
        try {
            Session session = sessionFor(player);
            if (session == null) return null;
            Actor actor = actor(player, world);
            if (!actor.canProgress()) return null;
            HeldItem item = heldItem(player.getHeldItemStack());
            if (!hasBlock && item.id() == null) return null;
            return new InteractionCapture(session, new Interact(actor, item, hasBlock ? blockAt(world, x, y, z)
                : NO_BLOCK, hit));
        } catch (RuntimeException failure) {
            BetterQuestingMod.LOGGER.error("Could not capture BetterQuesting item interaction", failure);
            return null;
        }
    }

    private static Session sessionFor(ServerPlayer player) {
        Session session = current;
        return session != null && player != null && player.mcServer == session.server() && session.isCurrent()
            ? session : null;
    }

    private static Actor actor(ServerPlayer player, World world) {
        boolean connected = world instanceof WorldServer serverWorld && !world.isRemote && player.worldObj == world
            && serverWorld.getMinecraftServer() == player.mcServer
            && player.isEntityAlive() && isConnected(player);
        UUID id = connected ? QuestSyncServerWiring.resolveViewer(player) : null;
        EnumGameType mode = player.theItemInWorldManager == null ? null : player.theItemInWorldManager.getGameType();
        boolean creative = mode == EnumGameType.CREATIVE || player.capabilities.isCreativeMode;
        boolean spectator = mode != EnumGameType.SURVIVAL && mode != EnumGameType.ADVENTURE && mode != EnumGameType.CREATIVE
            || (id != null && player.isGhost());
        return new Actor(id, connected, creative, spectator);
    }

    private static boolean isConnected(ServerPlayer player) {
        var manager = player.mcServer.getConfigurationManager();
        var handler = player.playerNetServerHandler;
        return manager != null && handler != null && !handler.isConnectionClosed() && player.getEntityName() != null
            && manager.getPlayerForUsername(player.getEntityName()) == player;
    }

    private static Map<UUID, Optional<RewardClaimTarget>> onlineRewardPlayers(MinecraftServer server) {
        var manager = server.getConfigurationManager();
        if (manager == null) return Map.of();
        Map<UUID, Optional<RewardClaimTarget>> online = new HashMap<>();
        for (Object entry : manager.playerEntityList) {
            if (!(entry instanceof ServerPlayer player) || player.mcServer != server || !isConnected(player)
                || player.playerNetServerHandler.playerEntity != player) continue;
            UUID id = QuestSyncServerWiring.resolveViewer(player);
            if (id == null) continue;
            RewardClaimTarget target = player.isGhost() || !player.isEntityAlive() ? null
                : new MiteRewardClaimTarget(player, id, QuestDatabase.INSTANCE);
            online.put(id, Optional.ofNullable(target));
        }
        return online;
    }

    private static BlockSample blockAt(World world, int x, int y, int z) {
        Block block = world.getBlock(x, y, z);
        if (block == null) return NO_BLOCK;
        var registry = RegistryRemapper.<Block>getRegistryRemapper(RegistryIds.BLOCKS);
        var name = registry == null ? null : registry.getRegistry().getKey(block);
        String id = name == null ? "mite:" + block.blockID : name.toString();
        NBTTagCompound tags = null;
        var tile = world.getBlockTileEntity(x, y, z);
        if (tile != null) {
            tags = new NBTTagCompound();
            tile.writeToNBT(tags);
        }
        return new BlockSample(id, world.getBlockMetadata(x, y, z), tags, blockIds(id, block.blockID));
    }

    static Predicate<String> blockIds(String id, int numericId) {
        String path = MiteItemLookup.legacyPath(id);
        String vanilla = path == null ? null : "minecraft:" + path;
        String number = Integer.toString(numericId);
        String mite = "mite:" + number;
        return configured -> configured != null && (configured.equals(id) || configured.equals(vanilla)
            || configured.equals(mite) || configured.equals(number));
    }

    private static HeldItem heldItem(ItemStack stack) {
        return sampleItem(stack, false);
    }

    static HeldItem taskItem(ItemStack stack) {
        return sampleItem(stack, true);
    }

    private static HeldItem sampleItem(ItemStack stack, boolean subtype) {
        Item item = stack == null || stack.stackSize <= 0 ? null : stack.getItem();
        if (item == null) return EMPTY_HAND;
        var registry = RegistryRemapper.<Item>getRegistryRemapper(RegistryIds.ITEMS);
        var name = registry == null ? null : registry.getRegistry().getKey(item);
        String id = name == null ? "mite:" + item.itemID : name.toString();
        var tags = stack.getTagCompound();
        return new HeldItem(id, subtype ? stack.getItemSubtype() : stack.getItemDamage(), item.isDamageable(),
            tags == null ? null : (NBTTagCompound) tags.copy(),
            configured -> configured != null && (id.equals(configured) || MiteItemLookup.findTaskItem(configured) == item));
    }

    private static void sync(MinecraftServer server, Changes changes) {
        for (Object entry : server.getConfigurationManager().playerEntityList) {
            if (!(entry instanceof ServerPlayer player) || !isConnected(player)) continue;
            UUID id = QuestSyncServerWiring.resolveViewer(player);
            if (id == null) continue;
            Set<UUID> quests = new HashSet<>(changes.globalQuests());
            quests.addAll(changes.players().getOrDefault(id, Set.of()));
            QuestSyncServerWiring.sendProgress(player, quests);
            Set<UUID> completed = changes.completedQuests().get(id);
            if (completed != null) {
                for (UUID questId : completed) {
                    NoticeServerWiring.sendCompletionNotice(player, questId, QuestDatabase.INSTANCE.get(questId));
                }
            }
        }
    }

    private record Session(MinecraftServer server, Thread thread, QuestEventBridge bridge, QuestPollingBridge polling) {
        boolean isCurrent() {
            return current == this && Thread.currentThread() == thread
                && CommonBootstrap.writableQuestProgress(server) != null;
        }
    }

    public record BreakCapture(Session session, BlockBreak event) {}
    public record InteractionCapture(Session session, Interact event) {}
    public record CraftCapture(Session session, Actor actor, HeldItem item, int amount) {}
}
