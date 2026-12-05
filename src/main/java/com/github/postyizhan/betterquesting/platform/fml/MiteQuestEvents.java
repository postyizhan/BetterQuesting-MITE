package com.github.postyizhan.betterquesting.platform.fml;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Actor;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.BlockBreak;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.BlockPosition;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.BlockSample;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Changes;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.HeldItem;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Interact;
import com.github.postyizhan.betterquesting.platform.fml.QuestEventBridge.Kill;
import com.github.postyizhan.betterquesting.platform.fml.mixin.EntityListAccessor;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.party.PartyManager;
import com.google.common.base.Suppliers;
import huix.glacier.api.registry.RegistryIds;
import huix.glacier.api.registry.sync.remappers.RegistryRemapper;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;
import moddedmite.rustedironcore.api.event.Handlers;
import moddedmite.rustedironcore.api.event.listener.IEntityEventListener;
import net.minecraft.Block;
import net.minecraft.DamageSource;
import net.minecraft.EntityList;
import net.minecraft.EntityLivingBase;
import net.minecraft.EntityPlayer;
import net.minecraft.EnumGameType;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.NBTTagCompound;
import net.minecraft.RaycastCollision;
import net.minecraft.ServerPlayer;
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
        current = progress == null ? null : new Session(server, Thread.currentThread(),
            new QuestEventBridge(QuestDatabase.INSTANCE, parties, progress,
                changes -> sync(server, changes), System::currentTimeMillis));
    }

    static void onServerStopping(MinecraftServer server) {
        Session session = current;
        if (session != null && session.server() == server) current = null;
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
                Class<?> target = PLAYER_ID.equals(id) ? EntityPlayer.class
                    : EntityListAccessor.bq$getStringToClassMapping().get(id);
                return target != null && target.isInstance(victim);
            }, Suppliers.memoize(() -> {
                NBTTagCompound tags = new NBTTagCompound();
                if (playerTarget) {
                    tags.setString("id", PLAYER_ID);
                    victim.writeToNBT(tags);
                } else {
                    victim.writeToNBTOptional(tags);
                }
                return tags;
            })));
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
        Item item = stack == null || stack.stackSize <= 0 ? null : stack.getItem();
        if (item == null) return EMPTY_HAND;
        var registry = RegistryRemapper.<Item>getRegistryRemapper(RegistryIds.ITEMS);
        var name = registry == null ? null : registry.getRegistry().getKey(item);
        String id = name == null ? "mite:" + item.itemID : name.toString();
        var tags = stack.getTagCompound();
        return new HeldItem(id, stack.getItemDamage(), item.isDamageable(),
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
        }
    }

    private record Session(MinecraftServer server, Thread thread, QuestEventBridge bridge) {
        boolean isCurrent() {
            return current == this && Thread.currentThread() == thread
                && CommonBootstrap.writableQuestProgress(server) != null;
        }
    }

    public record BreakCapture(Session session, BlockBreak event) {}
    public record InteractionCapture(Session session, Interact event) {}
}
