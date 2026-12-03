package com.github.postyizhan.betterquesting.network.party;

import java.util.Arrays;

/**
 * 不可变值对象：一条队伍同步请求（上游 {@code NetPartySync.requestSync}，
 * 通道 {@code betterquesting:party_sync}）。
 *
 * <p>上游只在 {@code partyIDs != null} 时写 {@code "partyIDs"} 键
 * （NetPartySync.java:108），服务端则用 {@code !payload.hasKey(...)} 区分
 * 「没给」与「给了」（NetPartySync.java:114）。因此线上必须保留两种形态：</p>
 * <ul>
 *   <li>{@code idsSpecified == false}：线上<b>没有</b> {@code "partyIDs"} 键，
 *       表示请求全部队伍；</li>
 *   <li>{@code idsSpecified == true}：键存在（<b>空数组也写</b>），表示只请求
 *       列出的队伍。空数组是合法值，服务端收到后走
 *       {@code partyIDs != null && partyIDs.length == 0} 提前返回、不发包
 *       （NetPartySync.java:77）。</li>
 * </ul>
 *
 * <p>不变量：{@code partyIds} 永不为 null；构造器与 {@link #partyIds()} 都做防御拷贝，
 * 调用方改数组不影响内部状态。</p>
 *
 * <p>与 {@link PartyActionMessage} 一致，故意<b>不</b>实现 {@code equals}/{@code hashCode}，
 * 只支持同一性比较。</p>
 */
public final class PartySyncRequest {

    private final int[] partyIds;
    private final boolean idsSpecified;

    /**
     * 唯一构造器；对 {@code partyIds} 做防御拷贝。
     *
     * @param partyIds     请求的队伍 ID；null 按空数组处理
     * @param idsSpecified 线上是否带 {@code "partyIDs"} 键
     */
    public PartySyncRequest(int[] partyIds, boolean idsSpecified) {
        this.partyIds = partyIds == null ? new int[0] : Arrays.copyOf(partyIds, partyIds.length);
        this.idsSpecified = idsSpecified;
    }

    /**
     * 请求全部队伍：线上不写 {@code "partyIDs"} 键。
     *
     * <p>规格里的名字是 {@code requestsEverything()}，但那与同名同参的实例方法
     * 冲突（Java 不允许静态工厂与实例方法签名相同），故工厂改为 {@code everything()}。</p>
     *
     * @return 请求对象
     */
    public static PartySyncRequest everything() {
        return new PartySyncRequest(new int[0], false);
    }

    /**
     * 只请求指定队伍：线上写 {@code "partyIDs"} int 数组（空数组也写）。
     *
     * @param partyIds 请求的队伍 ID
     * @return 请求对象
     */
    public static PartySyncRequest restrictedTo(int... partyIds) {
        return new PartySyncRequest(partyIds, true);
    }

    /**
     * @return 队伍 ID 的副本，按请求顺序；永不为 null
     */
    public int[] partyIds() {
        return Arrays.copyOf(partyIds, partyIds.length);
    }

    /**
     * @return 请求的队伍数量
     */
    public int partyIdCount() {
        return partyIds.length;
    }

    /**
     * @return 线上是否带显式 ID 限制（{@code "partyIDs"} 存在，可能为空）
     */
    public boolean idsSpecified() {
        return idsSpecified;
    }

    /**
     * @return 线上完全没有 {@code "partyIDs"} 键时为 true；显式空数组<b>不算</b>
     *         「请求全部」（上游对它不发包）
     */
    public boolean requestsEverything() {
        return !idsSpecified;
    }
}
