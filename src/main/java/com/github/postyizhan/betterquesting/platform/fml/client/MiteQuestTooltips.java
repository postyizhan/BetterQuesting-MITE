package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api2.utils.QuestTranslation;
import com.github.postyizhan.betterquesting.core.identity.DeterministicPlayerIdentityService;
import com.github.postyizhan.betterquesting.platform.fml.MiteItemLookup;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestTooltipIndex.ItemKey;
import com.github.postyizhan.betterquesting.platform.fml.client.QuestTooltipIndex.ItemType;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import java.util.List;
import java.util.UUID;
import java.util.function.Function;
import moddedmite.rustedironcore.api.event.Handlers;
import moddedmite.rustedironcore.api.event.listener.ITooltipListener;
import net.minecraft.EntityClientPlayerMP;
import net.minecraft.EntityPlayer;
import net.minecraft.IntegratedServer;
import net.minecraft.Item;
import net.minecraft.ItemStack;
import net.minecraft.Minecraft;
import net.minecraft.NetClientHandler;
import net.minecraft.Slot;

/** Client-only entry point for RIC's mutable item tooltip and the integrated world view. */
public final class MiteQuestTooltips implements ITooltipListener {
    private static final MiteQuestTooltips LISTENER = new MiteQuestTooltips();
    private static final DeterministicPlayerIdentityService IDENTITIES = new DeterministicPlayerIdentityService();
    private static volatile HostSession host;
    private static volatile Object hostDefinitions = new Object();

    private MiteQuestTooltips() {}

    static void register() {
        Handlers.Tooltip.register(LISTENER);
    }

    public static void onLogin(NetClientHandler connection) {
        Minecraft client = Minecraft.getMinecraft();
        IntegratedServer server = client != null && client.isIntegratedServerRunning() ? client.getIntegratedServer() : null;
        host = server == null ? null : new HostSession(server, connection, viewerId(client.thePlayer),
            QuestDatabase.INSTANCE, MiteQuestTooltips::resolveItem);
    }

    public static void onTerminal(NetClientHandler connection) {
        HostSession session = host;
        if (session != null && session.connection == connection) host = null;
    }

    public static void hostDefinitionsChanged(QuestDatabase database) {
        if (database == QuestDatabase.INSTANCE) hostDefinitions = new Object();
    }

    public static void onHostTick(IntegratedServer server) {
        HostSession session = host;
        if (session != null && session.server == server) session.tick(hostDefinitions);
    }

    @Override
    public void onTooltipTail(ItemStack stack, List<String> tooltip, EntityPlayer player, boolean detailed, Slot slot) {
        if (!(player instanceof EntityClientPlayerMP client) || client.sendQueue == null) return;
        HostSession session = host;
        QuestTooltipView view = session != null && session.connection == client.sendQueue
            ? session.currentView(hostDefinitions) : QuestSyncClientWiring.currentTooltip(client.sendQueue);
        if (view != null) view.append(new ItemKey(stack.itemID, stack.getItemSubtype()), tooltip, MiteQuestTooltips::translate);
    }

    static UUID viewerId(EntityPlayer player) {
        String name = player == null ? null : player.getEntityName();
        return name == null ? null : IDENTITIES.resolveUsername(name).identity().map(identity -> identity.id()).orElse(null);
    }

    static ItemType resolveItem(String id) {
        try {
            Item item = MiteItemLookup.findTaskItem(id);
            return item == null ? null : new ItemType(item.itemID, item.isDamageable());
        } catch (IllegalArgumentException malformedId) {
            return null;
        }
    }

    private static String translate(String key, Object... arguments) {
        return QuestTranslation.translate(key, arguments);
    }

    static final class HostSession {
        private final IntegratedServer server;
        private final NetClientHandler connection;
        private final UUID viewer;
        private final QuestDatabase database;
        private final QuestTooltipView view;
        private volatile Object indexedDefinitions;

        HostSession(IntegratedServer server, NetClientHandler connection, UUID viewer, QuestDatabase database,
                    Function<String, ItemType> resolver) {
            this.server = server;
            this.connection = connection;
            this.viewer = viewer;
            this.database = database;
            this.view = new QuestTooltipView(database, resolver);
        }

        QuestTooltipView currentView(Object definitions) {
            return indexedDefinitions == definitions ? view : null;
        }

        void tick(Object definitions) {
            try {
                if (indexedDefinitions != definitions) {
                    view.rebuild();
                    indexedDefinitions = definitions;
                }
                view.sampleHover(() -> viewer, (id, player) -> database.get(id).isComplete(player));
            } catch (RuntimeException | LinkageError failure) {
                view.clear();
                indexedDefinitions = definitions;
                BetterQuestingMod.LOGGER.warn("Could not prepare BetterQuesting item tooltips for the integrated world", failure);
            }
        }
    }
}
