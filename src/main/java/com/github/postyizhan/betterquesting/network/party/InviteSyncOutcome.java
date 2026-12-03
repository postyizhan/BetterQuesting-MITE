package com.github.postyizhan.betterquesting.network.party;

/**
 * 队伍邀请同步的客户端应用判定，纯函数，每个方法对应上游 {@code NetInviteSync.onClient}
 * 里的一处表达式（NetInviteSync.java:56-64）。
 *
 * <p>拆成纯函数是为了让「这条报文该走哪个分支」「要不要发数据库事件」可以脱离
 * {@code PartyInvitations}、{@code Minecraft} 与事件总线单独被测试锁定。</p>
 */
public final class InviteSyncOutcome {

    private InviteSyncOutcome() {
        // 静态工具类
    }

    /**
     * 客户端对一条报文的处置。
     */
    public enum Plan {
        /** action 0：把 {@code "data"} 合并进本地邀请簿。 */
        APPLY_INBOX,
        /** action 1：按 {@code "IDs"} 撤销当前玩家的邀请。 */
        REVOKE,
        /** 没有报文，什么都不做。 */
        IGNORE
    }

    /**
     * 判定报文走哪个分支。
     *
     * <p>上游（NetInviteSync.java:57/60）：{@code if (action == 0) ... else if (action == 1) ...}。
     * 两个分支都不命中时上游什么都不做；这里入参已经过 {@link InviteSyncCodec#decode}
     * 的 action 校验，所以只剩「有报文」与「没报文」两种情况，null →
     * {@link Plan#IGNORE}。</p>
     *
     * @param message 已解码的报文，可为 null
     * @return 处置计划
     */
    public static Plan plan(InviteSyncMessage message) {
        if (message == null) {
            return Plan.IGNORE;
        }
        return message.kind() == InviteSyncMessage.Kind.INBOX ? Plan.APPLY_INBOX : Plan.REVOKE;
    }

    /**
     * INBOX 分支是否合并而不是先清空。
     *
     * <p>上游（NetInviteSync.java:58）：
     * {@code PartyInvitations.INSTANCE.readFromNBT(message.getTagList("data", 10), true)}，
     * 第二个参数写死 {@code true}：按玩家替换该玩家的整个收件箱，不清空其他玩家。</p>
     *
     * @return 恒为 true
     */
    public static boolean mergesInbox() {
        return true;
    }

    /**
     * 应用完成后是否要发数据库事件。
     *
     * <p>上游两个分支都 post（NetInviteSync.java:59/63）：
     * {@code MinecraftForge.EVENT_BUS.post(new DatabaseEvent.Update(DBType.PARTY))}，
     * <b>无条件</b>：INBOX 即使 {@code "data"} 为空 list、REVOKED 即使 {@code "IDs"} 为空数组
     * （上游 {@code revokeInvites} 对空数组是 no-op，但事件照发）都会 post。</p>
     *
     * <p>所以接线方对任何一条解码成功的报文都<b>无条件</b>发事件，不需要按 ID 数量做特判。
     * 注意这只覆盖解码成功的报文；畸形包在 {@link InviteSyncCodec#decode} 已整包拒绝，
     * 不会走到这里，也不发事件。</p>
     *
     * @return 恒为 true
     */
    public static boolean notifiesDatabase() {
        return true;
    }
}
