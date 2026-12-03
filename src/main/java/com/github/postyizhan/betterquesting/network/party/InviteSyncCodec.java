package com.github.postyizhan.betterquesting.network.party;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

import java.util.Objects;
import java.util.Optional;

/**
 * {@link InviteSyncMessage} 的 NBT 编解码，对齐上游 {@code NetInviteSync.sendSync} /
 * {@code sendRevoked} / {@code onClient} 的线上布局（通道 {@code betterquesting:invite_sync}）。
 *
 * <p><b>两个形状互斥，靠 {@code "action"} 整数区分：</b></p>
 * <ul>
 *   <li>action 0（INBOX）：键面 {@code {"action": int 0, "data": list}}，
 *       对应上游 {@code setInteger("action", 0)} + {@code setTag("data", ...)}
 *       （NetInviteSync.java:40-43）。<b>不写</b> {@code "IDs"}；
 *       {@code "data"} 是 {@code PartyInvitations.writeToNBT} 的产物，本层<b>不透明搬运</b>，
 *       不检查元素类型或元素内的键；</li>
 *   <li>action 1（REVOKED）：键面 {@code {"action": int 1, "IDs": int 数组}}，
 *       对应上游 {@code setInteger("action", 1)} + {@code setIntArray("IDs", IDs)}
 *       （NetInviteSync.java:49-50）。<b>不写</b> {@code "data"}；
 *       <b>空数组也写</b>——上游 {@code sendRevoked} 对空可变参数仍写长度 0 的数组。</li>
 * </ul>
 *
 * <p><b>相对上游的收紧，解码时整包拒绝（fail-closed）：</b></p>
 * <ul>
 *   <li>{@code "action"} 缺键或不是 3 号 int。上游 {@code getInteger} 缺键给 0，
 *       等于把任何没有 action 的包当成「全量邀请簿」；</li>
 *   <li>{@code "action"} 不是 0/1。上游是 {@code if (action == 0) ... else if (action == 1)}，
 *       未知动作码静默忽略；这里改为拒绝：<b>未知动作码意味着对端协议版本不同</b>，
 *       同一个包里其他键的含义也随之不可信，不能当成「什么也不做」放过去；</li>
 *   <li>action 0 但 {@code "data"} 缺键或不是 9 号 list。上游 {@code getTagList("data", 10)}
 *       缺键给空 list，{@code readFromNBT(空, true)} 是 no-op，所以这只是「不升级畸形包」
 *       的收紧，不改变合法包的行为；</li>
 *   <li>action 1 但 {@code "IDs"} 缺键或不是 11 号 int 数组。上游 {@code getIntArray}
 *       缺键给空数组并调用 {@code revokeInvites(player, 空)}，等于 no-op；这里改为拒绝。</li>
 * </ul>
 *
 * <p><b>「行为等价」只针对邀请簿状态，不针对事件。</b>action 0 缺/坏 {@code "data"}、
 * action 1 缺/坏 {@code "IDs"} 时，上游虽然 {@code readFromNBT(空)} /
 * {@code revokeInvites(空)} 是 no-op，但<b>仍会 post
 * {@code DatabaseEvent.Update(DBType.PARTY)}</b>（NetInviteSync.java:59/63）；
 * 本实现在 {@code decode} 层整包拒绝后不再触发任何事件。</p>
 *
 * <p>MITE 的 {@code NBTTagCompound.getIntArray} 在标签类型不符时抛异常而不是返回空数组，
 * 所以读之前必须先用 {@link NbtCompat#getTagId} 判 11 号。</p>
 */
public final class InviteSyncCodec {

    /** 上游 {@code "action"}：0 = INBOX，1 = REVOKED。 */
    public static final String TAG_ACTION = "action";
    /** 上游 {@code "data"}：INBOX 形状的邀请簿 list。 */
    public static final String TAG_INBOX = "data";
    /** 上游 {@code "IDs"}：REVOKED 形状的队伍 ID int 数组。 */
    public static final String TAG_REVOKED_IDS = "IDs";

    /** {@code "action"} 的 INBOX 值。 */
    public static final int ACTION_INBOX = 0;
    /** {@code "action"} 的 REVOKED 值。 */
    public static final int ACTION_REVOKED = 1;

    private static final int TAG_INT = 3;
    private static final int TAG_LIST = 9;
    private static final int TAG_INT_ARRAY = 11;

    private InviteSyncCodec() {
        // 静态工具类
    }

    /**
     * 序列化一条邀请同步报文，与上游 {@code sendSync} / {@code sendRevoked} 逐键一致。
     *
     * <p>INBOX 写 {@code "action" = 0} 与 {@code "data"}（list，空列表也写）；
     * REVOKED 写 {@code "action" = 1} 与 {@code "IDs"}（int 数组，<b>空数组也写</b>）。
     * 另一半形状的键<b>不写</b>。不写其他键。</p>
     *
     * @param message 待序列化的报文，非 null
     * @return 线上 compound
     * @throws NullPointerException {@code message} 为 null
     */
    public static NBTTagCompound encode(InviteSyncMessage message) {
        Objects.requireNonNull(message, "message");

        NBTTagCompound payload = new NBTTagCompound();
        if (message.kind() == InviteSyncMessage.Kind.INBOX) {
            payload.setInteger(TAG_ACTION, ACTION_INBOX);
            // inbox() 已返回新容器的拷贝，直接放入，不做第二次拷贝
            payload.setTag(TAG_INBOX, message.inbox());
        } else {
            payload.setInteger(TAG_ACTION, ACTION_REVOKED);
            payload.setIntArray(TAG_REVOKED_IDS, message.revokedPartyIds());
        }
        return payload;
    }

    /**
     * 从不可信线上数据反序列化邀请同步报文，畸形输入 fail-closed。
     *
     * <p>以下情况返回 {@link Optional#empty()}：</p>
     * <ul>
     *   <li>{@code payload} 为 null；</li>
     *   <li>{@code "action"} 缺键、不是 3 号 int，或值不是 0/1；</li>
     *   <li>action 0 时 {@code "data"} 缺键或不是 9 号 list；</li>
     *   <li>action 1 时 {@code "IDs"} 缺键或不是 11 号 int 数组。</li>
     * </ul>
     *
     * <p>合法的 action 0 包里 {@code "data"} 的<b>元素类型不检查</b>：邀请簿的元素形状由
     * {@code PartyInvitations.readFromNBT} 自己负责（它跳过非 compound 与坏 UUID），
     * 本层只做不透明搬运。空 list 与空数组都是合法值。未知多余键忽略。
     * 本方法对畸形输入不抛异常，也不修改 {@code payload}。</p>
     *
     * @param payload 原始线上 compound，可为 null
     * @return 解码结果，畸形输入为 empty
     */
    public static Optional<InviteSyncMessage> decode(NBTTagCompound payload) {
        if (payload == null) {
            return Optional.empty();
        }
        if (NbtCompat.getTagId(payload, TAG_ACTION) != TAG_INT) {
            return Optional.empty();
        }

        int action = payload.getInteger(TAG_ACTION);
        if (action == ACTION_INBOX) {
            if (NbtCompat.getTagId(payload, TAG_INBOX) != TAG_LIST) {
                return Optional.empty();
            }
            return Optional.of(InviteSyncMessage.inbox(payload.getTagList(TAG_INBOX)));
        }
        if (action == ACTION_REVOKED) {
            if (NbtCompat.getTagId(payload, TAG_REVOKED_IDS) != TAG_INT_ARRAY) {
                return Optional.empty();
            }
            return Optional.of(InviteSyncMessage.revoked(payload.getIntArray(TAG_REVOKED_IDS)));
        }
        return Optional.empty();
    }
}
