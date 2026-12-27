package com.github.postyizhan.betterquesting.network.questsync;

import com.github.postyizhan.betterquesting.api.questing.IQuest;
import com.github.postyizhan.betterquesting.api.storage.BQ_Settings;
import com.github.postyizhan.betterquesting.questing.QuestDatabase;
import com.github.postyizhan.betterquesting.questing.QuestInstance;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import net.minecraft.NBTTagCompound;

/**
 * 基于任务库的 {@link QuestSyncSource}，对齐上游 {@code NetQuestSync.sendSync}
 * （NetQuestSync.java:86-134）的服务端语义：
 *
 * <ol>
 *   <li>任务子集：请求未限定 ID（{@link QuestSyncRequest#requestsEverything()}）时取全库，
 *       否则只取 {@code requestIds} 中的任务；</li>
 *   <li>每个任务：{@code config} 旗标为真时写 {@code writeToNBT}，{@code progress} 旗标为真时写
 *       {@code writeProgressToNBT}，两者都可以只写其一；</li>
 *   <li>{@code data} 列表顺序 = {@link QuestDatabase#orderedEntries()} 的顺序；</li>
 *   <li>{@code merge = !config || idsSpecified}，由 {@link QuestSyncPayload#of} 推导；
 *       {@code resetCompletion} 本片固定 false（上游 {@code sendSync(player, questIDs, config, progress)} 的默认值）。</li>
 * </ol>
 *
 * <p><b>相对上游的收紧一（身份缺失 fail-closed）。</b>上游 {@code player == null} 时把
 * {@code pidList} 置 null 并走 {@code sendToAll} 广播，而 {@code writeProgressToNBT(nbt, null)}
 * 的语义是「写所有人的进度」——等于把全服所有玩家的进度广播给所有客户端。本实现在
 * 「请求了进度、但观看者身份解析不出来」时直接返回 null（拒绝回包），因为把全服进度发给
 * 一个身份未知的接收方是信息泄露。只请求配置的请求不受此限：配置本来就是发给所有人的。</p>
 *
 * <p><b>相对上游的收紧二（fail-closed）。</b>上游把 {@code writeToNBT} 放在
 * {@code BQThreadedIO} 后台线程里执行，任一任务序列化失败只会让那个后台任务死掉。
 * 本实现在主线程同步执行；若任一任务的 {@code writeToNBT} / {@code writeProgressToNBT}
 * 抛出 {@link RuntimeException}，整个 capture 返回 null——宁可这一条回包不发，也不发一份
 * 缺了某个任务的「全量」回包（在 {@code merge == false} 时那会让客户端清库后丢任务）。</p>
 *
 * <p><b>{@code BQ_Settings.noRewards}：</b>为真时从同步的 config 中剥离 {@code rewards} 键
 * （对齐上游 {@code NetQuestSync.java:135-137}）；默认为假时保持完整 config。</p>
 */
public final class QuestDatabaseQuestSyncSource implements QuestSyncSource {
    /**
     * 从不透明的接收方解析出「观看者」UUID，对应上游
     * {@code QuestingAPI.getQuestingUUID(player)}。
     *
     * <p>返回 null 表示无法解析身份。此时任何请求进度的请求都会被拒绝（见类 javadoc）。</p>
     */
    @FunctionalInterface
    public interface ViewerResolver {
        /**
         * @param recipient 接收回包的一方，对实现不透明
         * @return 观看者 UUID；无法解析时为 null
         */
        UUID resolve(Object recipient);
    }

    /** 永远解析不出身份的 resolver，等价于「只允许同步配置」。 */
    private static final ViewerResolver NO_VIEWER = recipient -> null;

    private final QuestDatabase database;
    private final ViewerResolver viewerResolver;

    /**
     * 便捷构造器：观看者永远为 null，因此任何请求进度的请求都会被拒绝，只能同步配置。
     *
     * @param database 任务库，非 null
     * @throws NullPointerException {@code database} 为 null
     */
    public QuestDatabaseQuestSyncSource(QuestDatabase database) {
        this(database, NO_VIEWER);
    }

    /**
     * @param database        任务库，非 null
     * @param viewerResolver  观看者解析器，非 null；返回 null 即视为身份缺失
     * @throws NullPointerException 任一参数为 null
     */
    public QuestDatabaseQuestSyncSource(QuestDatabase database, ViewerResolver viewerResolver) {
        this.database = Objects.requireNonNull(database, "database");
        this.viewerResolver = Objects.requireNonNull(viewerResolver, "viewerResolver");
    }

    /**
     * {@inheritDoc}
     *
     * <p>本实现的拒绝规则（返回 null）：{@code request} 为 null；请求了进度但
     * {@code viewerResolver} 对 {@code recipient} 返回 null；任一任务序列化时抛异常。</p>
     */
    @Override
    public QuestSyncPayload capture(QuestSyncRequest request, Object recipient) {
        if (request == null) {
            return null;
        }
        UUID viewerId = null;
        if (request.getProgress()) {
            // resolver 不属于本类可信范围：它抛异常一律按「身份解析失败」处理，
            // 而且只在请求进度时调用——config-only 同步不应被身份逻辑拖累。
            try {
                viewerId = viewerResolver.resolve(recipient);
            } catch (RuntimeException unresolvableViewer) {
                viewerId = null;
            }
        }
        // 身份缺失 fail-closed：writeProgressToNBT(nbt, null) 的语义是「写所有人的进度」，
        // 上游 player == null 的广播路径正是这样把全服进度发给所有客户端的。这里不发。
        if (request.getProgress() && viewerId == null) {
            return null;
        }

        boolean requestsEverything = request.requestsEverything();
        // subset == null 表示全库，对应上游 questIDs == null
        Set<UUID> subset = requestsEverything ? null : Set.copyOf(request.requestIds());
        boolean config = request.getConfig();
        boolean progress = request.getProgress();
        // 只允许在请求了进度时构造：进度路径上 viewerId 已保证非 null，
        // 而 List.of(null) 会抛 NPE，所以不能无条件构造
        List<UUID> viewerOnly = progress ? List.of(viewerId) : null;

        List<QuestSyncEntry> entries = new ArrayList<>();
        try {
            for (Map.Entry<UUID, IQuest> entry : database.orderedEntries().toList()) {
                IQuest quest = entry.getValue();
                if (quest == null) {
                    continue;
                }
                UUID questId = entry.getKey();
                if (subset != null && !subset.contains(questId)) {
                    continue;
                }
                NBTTagCompound configTag = config ? quest.writeToNBT(new NBTTagCompound()) : null;
                if (configTag != null && BQ_Settings.noRewards) {
                    // Match upstream NetQuestSync.java:135-137: hide rewards when noRewards is active.
                    configTag.removeTag("rewards");
                }
                // 只写观看者自己的进度（上游 singletonList(questingUUID(player))）
                NBTTagCompound progressTag = progress
                    ? quest.writeProgressToNBT(new NBTTagCompound(), viewerOnly)
                    : null;
                if (progressTag != null) {
                    // Global completion can be true with no record for this viewer.
                    progressTag.setBoolean(QuestSyncEntry.VIEWER_COMPLETED, quest.isComplete(viewerId));
                    if (quest instanceof QuestInstance && !progressTag.hasKey(QuestInstance.COMMAND_PROGRESS_TAG)) {
                        // A partial sync merges into the client database. Send zero when a counter was cleared.
                        var cleared = new NBTTagCompound();
                        cleared.setInteger(viewerId.toString(), 0);
                        progressTag.setTag(QuestInstance.COMMAND_PROGRESS_TAG, cleared);
                    }
                }
                entries.add(new QuestSyncEntry(questId, configTag, progressTag));
            }
        } catch (RuntimeException serializationFailure) {
            // fail-closed：见类 javadoc
            return null;
        }

        return QuestSyncPayload.of(entries, config, !requestsEverything, false);
    }
}
