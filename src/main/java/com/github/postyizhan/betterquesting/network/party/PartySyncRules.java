package com.github.postyizhan.betterquesting.network.party;

/**
 * 队伍同步的纯判定规则，每个方法对应上游 {@code NetPartySync} 里的一处表达式。
 *
 * <p>拆成纯函数是为了让「什么情况下不发包」「merge 旗标怎么算」「客户端何时清库」
 * 可以脱离 {@code PartyManager} 与网络层单独被测试锁定。</p>
 */
public final class PartySyncRules {

    private PartySyncRules() {
        // 静态工具类
    }

    /**
     * 服务端是否应当不发包。
     *
     * <p>上游（NetPartySync.java:77-78）：</p>
     * <pre>
     * if (partyIDs != null && partyIDs.length == 0) return;
     * if (players != null && players.length == 0) return;
     * </pre>
     * <p>即 {@code (idsProvided && idsEmpty) || (playersProvided && playersEmpty)}。
     * {@code idsEmpty} / {@code playersEmpty} 在对应的 {@code *Provided} 为 false 时
     * 被忽略：上游 {@code null} 数组表示「不限制」/「发给所有人」，长度无意义。</p>
     *
     * @param idsProvided     请求是否带了 {@code partyIDs} 键（非 null）
     * @param idsEmpty        请求的 ID 数组是否为空（仅 {@code idsProvided} 为真时有意义）
     * @param playersProvided 目标玩家数组是否非 null
     * @param playersEmpty    目标玩家数组是否为空（仅 {@code playersProvided} 为真时有意义）
     * @return true 表示服务端直接返回、不发包
     */
    public static boolean sendsNothing(boolean idsProvided, boolean idsEmpty,
                                       boolean playersProvided, boolean playersEmpty) {
        return (idsProvided && idsEmpty) || (playersProvided && playersEmpty);
    }

    /**
     * 回包的 {@code "merge"} 旗标。
     *
     * <p>上游（NetPartySync.java:96）：{@code payload.setBoolean(TAG_MERGE, partyIDs != null)}。
     * 请求限制了队伍 → 增量合并；请求全部 → 全量替换。</p>
     *
     * @param idsProvided 请求是否带了 {@code partyIDs} 键（非 null）
     * @return 线上 {@code "merge"} 的值
     */
    public static boolean mergeFlag(boolean idsProvided) {
        return idsProvided;
    }

    /**
     * 客户端应用回包前是否先清空队伍库。
     *
     * <p>上游（NetPartySync.java:121）：{@code if (!payload.getBoolean(TAG_MERGE)) PartyManager.INSTANCE.reset();}</p>
     *
     * @param merge 回包携带的 {@code "merge"} 旗标
     * @return true 表示先清库再应用
     */
    public static boolean clearsBeforeApply(boolean merge) {
        return !merge;
    }
}
