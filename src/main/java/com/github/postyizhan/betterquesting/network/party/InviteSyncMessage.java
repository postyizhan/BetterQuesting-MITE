package com.github.postyizhan.betterquesting.network.party;

import net.minecraft.NBTBase;
import net.minecraft.NBTTagList;

import java.util.Arrays;

/**
 * 不可变值对象：一条队伍邀请同步报文（上游 {@code NetInviteSync}，
 * 通道 {@code betterquesting:invite_sync}，只在客户端注册 handler）。
 *
 * <p>上游用 {@code "action"} 整数区分两个互斥的形状（NetInviteSync.java:40/49）：</p>
 * <ul>
 *   <li>{@link Kind#INBOX}（action 0）：{@code "data"} 是 {@code PartyInvitations.writeToNBT}
 *       产出的 list，客户端 {@code readFromNBT(list, true)} 合并进本地邀请簿
 *       （NetInviteSync.java:58）；</li>
 *   <li>{@link Kind#REVOKED}（action 1）：{@code "IDs"} 是 int 数组，客户端
 *       {@code revokeInvites(myUUID, IDs)} 逐个撤销（NetInviteSync.java:62）。
 *       <b>空数组也是合法形状</b>：上游 {@code sendRevoked} 对空可变参数仍写长度 0 的数组。</li>
 * </ul>
 *
 * <p>不变量：{@code inbox} 永不为 null；{@code revokedPartyIds} 永不为 null。
 * 不属于当前形状的那一半永远是空的（空 list / 空数组），不会是 null。</p>
 *
 * <p>与 {@link PartySyncRequest} 一致，故意<b>不</b>实现 {@code equals}/{@code hashCode}，
 * 只支持同一性比较。</p>
 */
public final class InviteSyncMessage {

    /** 报文形状，与上游 {@code "action"} 一一对应。 */
    public enum Kind {
        /** action 0：全量/合并同步当前玩家的邀请簿。 */
        INBOX,
        /** action 1：撤销指定队伍的邀请。 */
        REVOKED
    }

    private final Kind kind;
    private final NBTTagList inbox;
    private final int[] revokedPartyIds;

    private InviteSyncMessage(Kind kind, NBTTagList inbox, int[] revokedPartyIds) {
        this.kind = kind;
        this.inbox = inbox;
        this.revokedPartyIds = revokedPartyIds;
    }

    /**
     * 构造 INBOX 报文（action 0）。
     *
     * <p><b>对 {@code entries} 做的是深拷贝</b>：MITE 的 {@code NBTTagList.copy()} 会为每个元素
     * 调用 {@code NBTBase.copy()}（javap 已确认），所以列表容器与元素都是新的，
     * 调用方之后改原始列表或元素内容都不会影响报文。</p>
     *
     * @param entries 邀请簿列表；null 按空 list 处理
     * @return INBOX 报文
     */
    public static InviteSyncMessage inbox(NBTTagList entries) {
        return new InviteSyncMessage(Kind.INBOX, copyOf(entries), new int[0]);
    }

    /**
     * 构造 REVOKED 报文（action 1）。
     *
     * @param partyIds 要撤销的队伍 ID，按线上顺序；null 与空数组都按空数组处理
     * @return REVOKED 报文
     */
    public static InviteSyncMessage revoked(int... partyIds) {
        return new InviteSyncMessage(Kind.REVOKED, new NBTTagList(), copyOf(partyIds));
    }

    /**
     * @return 报文形状
     */
    public Kind kind() {
        return kind;
    }

    /**
     * INBOX 报文的邀请簿列表。
     *
     * <p>返回的是<b>深拷贝</b>（见 {@link #inbox(NBTTagList)}）；
     * REVOKED 报文返回空 list，不是 null。</p>
     *
     * @return 邀请簿列表的深拷贝，永不为 null
     */
    public NBTTagList inbox() {
        return copyOf(inbox);
    }

    /**
     * @return 要撤销的队伍 ID 的副本，按线上顺序，永不为 null；INBOX 报文返回空数组
     */
    public int[] revokedPartyIds() {
        return Arrays.copyOf(revokedPartyIds, revokedPartyIds.length);
    }

    /**
     * @return 要撤销的队伍数量；INBOX 报文恒为 0
     */
    public int revokedCount() {
        return revokedPartyIds.length;
    }

    private static NBTTagList copyOf(NBTTagList source) {
        if (source == null) {
            return new NBTTagList();
        }
        NBTBase copied = source.copy();
        return copied instanceof NBTTagList ? (NBTTagList) copied : new NBTTagList();
    }

    private static int[] copyOf(int[] source) {
        return source == null ? new int[0] : Arrays.copyOf(source, source.length);
    }
}
