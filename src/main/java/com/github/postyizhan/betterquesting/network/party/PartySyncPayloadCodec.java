package com.github.postyizhan.betterquesting.network.party;

import com.github.postyizhan.betterquesting.BetterQuestingMod;
import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import com.github.postyizhan.betterquesting.api.util.NbtNumbers;
import net.minecraft.NBTTagCompound;
import net.minecraft.NBTTagList;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

/**
 * {@link PartySyncPayload} 的 NBT 编解码（通道 {@code betterquesting:party_sync}）。
 * 成员快照携带 {@code memberCompletedQuests}，邀请预览只公开名称和到期时间。
 *
 * <p>解码时对信封结构有六处收紧，任一不符即整包拒绝。</p>
 * <ol>
 *   <li>{@code "merge"} 缺键或不是 byte；</li>
 *   <li>{@code "data"} 缺键或不是 list；</li>
 *   <li>元素不是 compound：上游把元素直接当 compound 读，本仓库在读之前先判类型；</li>
 *   <li>元素缺 {@code "partyID"} 或它不是数值：上游 {@code continue} 跳过该元素、
 *       其余照常应用，等于把畸形包当成<b>部分更新</b>；这里整包拒绝；</li>
 *   <li>元素缺 {@code "config"} 或它不是 compound：上游 {@code getCompoundTag} 缺键
 *       返回空 compound，随后 {@code readFromNBT(空)} 会把该队伍<b>清空</b>；
 *       这里不允许；</li>
 *   <li>{@code payload} 为 null。</li>
 * </ol>
 *
 * <p>合法形态：空 {@code "data"} 列表 + {@code merge == true} 也是合法回包
 * （请求的 ID 一个都查不到），客户端不清库、无变更。</p>
 */
public final class PartySyncPayloadCodec {

    /** 上游 {@code TAG_PARTY_LIST}：回包元素列表。 */
    public static final String TAG_PARTY_LIST = "data";
    /** 上游 {@code TAG_PARTY_ID}：元素内的队伍 ID。 */
    public static final String TAG_PARTY_ID = "partyID";
    /** 上游 {@code TAG_PARTY}：元素内的队伍配置 compound，线上键名 {@code "config"}。 */
    public static final String TAG_PARTY_CONFIG = "config";
    /** 上游 {@code TAG_MERGE}：是否增量合并。 */
    public static final String TAG_MERGE = "merge";

    private static final int TAG_BYTE = 1;
    private static final int TAG_INT = 3;
    private static final int TAG_LONG = 4;
    private static final int TAG_STRING = 8;
    private static final int TAG_LIST = 9;
    private static final int TAG_COMPOUND = 10;

    private PartySyncPayloadCodec() {
        // 静态工具类
    }

    /**
     * 序列化一条回包。
     *
     * <p>{@code "data"} 写成 NBTTagList，每个元素是新建的 compound，带
     * {@code partyID} 与 {@code config}。{@code "data"} 与 {@code "merge"} <b>总是写</b>，
     * 空列表也写。不写其他键。</p>
     *
     * @param payload 待序列化的回包，非 null
     * @return 线上 compound
     * @throws NullPointerException {@code payload} 为 null
     * @throws IllegalArgumentException 成员快照缺少有效的个人完成数
     */
    public static NBTTagCompound encode(PartySyncPayload payload) {
        Objects.requireNonNull(payload, "payload");

        NBTTagList list = new NBTTagList();
        for (PartySyncEntry entry : payload.entries()) {
            NBTTagCompound config = entry.config();
            if (!hasValidMemberCounts(config)) {
                throw new IllegalArgumentException("Invalid memberCompletedQuests for party " + entry.partyId());
            }
            NBTTagCompound element = new NBTTagCompound();
            element.setInteger(TAG_PARTY_ID, entry.partyId());
            // config() 已返回副本，直接放入，不做第二次拷贝
            element.setTag(TAG_PARTY_CONFIG, config);
            list.appendTag(element);
        }

        NBTTagCompound tag = new NBTTagCompound();
        tag.setTag(TAG_PARTY_LIST, list);
        tag.setBoolean(TAG_MERGE, payload.merge());
        return tag;
    }

    /**
     * 从不可信线上数据反序列化回包，严格 fail-closed。
     *
     * <p>以下情况返回 {@link Optional#empty()}：</p>
     * <ul>
     *   <li>{@code payload} 为 null；</li>
     *   <li>{@code "merge"} 缺键或不是 1 号 byte；</li>
     *   <li>{@code "data"} 缺键或不是 9 号 list；</li>
     *   <li>任一元素不是 compound；</li>
     *   <li>任一元素缺 {@code "partyID"} 或它不是数值；</li>
     *   <li>任一元素缺 {@code "config"} 或它不是 compound；</li>
     *   <li>任一成员快照缺少有效的 {@code memberCompletedQuests}，记录一次 WARN。</li>
     * </ul>
     *
     * <p>空 {@code "data"} 列表是合法回包：{@code merge == true} 时客户端不清库、无变更，
     * {@code merge == false} 时先清库再什么都不加。未知多余键（外层与元素内）忽略。
     * 本方法对畸形输入不抛异常；返回的 payload 拥有每个 config 的深拷贝，且不修改入参。</p>
     *
     * <p>{@code partyID} 可以是任意数值标签（1..6 号），按 {@link NbtNumbers#readAsInt} 的
     * 1.7.10 窄化规则读取（byte/short/long 直接窄化，float/double 先 floor 再转 int），与上游
     * {@code NBTTagCompound.getInteger} 对 {@code TAG_ANY_NUMERIC} 的行为一致。MITE 的
     * {@code getInteger} 对非 int 标签会抛 {@code ReportedException}，因此这里不能用它。</p>
     *
     * @param payload 原始线上 compound，可为 null
     * @return 解码结果，畸形输入为 empty
     */
    public static Optional<PartySyncPayload> decode(NBTTagCompound payload) {
        if (payload == null) {
            return Optional.empty();
        }
        if (NbtCompat.getTagId(payload, TAG_MERGE) != TAG_BYTE) {
            return Optional.empty();
        }
        if (NbtCompat.getTagId(payload, TAG_PARTY_LIST) != TAG_LIST) {
            return Optional.empty();
        }

        NBTTagList list = payload.getTagList(TAG_PARTY_LIST);
        int count = list.tagCount();
        List<PartySyncEntry> entries = new ArrayList<>(count);
        for (int index = 0; index < count; index++) {
            NBTTagCompound element = NbtCompat.getCompoundAt(list, index);
            if (element == null) {
                return Optional.empty();
            }
            if (!NbtCompat.isNumeric(element, TAG_PARTY_ID)) {
                return Optional.empty();
            }
            if (NbtCompat.getTagId(element, TAG_PARTY_CONFIG) != TAG_COMPOUND) {
                return Optional.empty();
            }
            int partyId = NbtNumbers.readAsInt(element.getTag(TAG_PARTY_ID));
            NBTTagCompound config = element.getCompoundTag(TAG_PARTY_CONFIG);
            if (!hasValidMemberCounts(config)) {
                BetterQuestingMod.LOGGER.warn("BetterQuesting rejected party-sync snapshot for party {} with missing or invalid memberCompletedQuests",
                    partyId);
                return Optional.empty();
            }
            entries.add(new PartySyncEntry(partyId, config));
        }

        return Optional.of(PartySyncPayload.fromWire(entries, payload.getBoolean(TAG_MERGE)));
    }

    private static boolean hasValidMemberCounts(NBTTagCompound config) {
        if (NbtCompat.getTagId(config, PartySyncSnapshot.INVITE_EXPIRY) == TAG_LONG && !config.hasKey("members")) {
            return true;
        }
        String key = PartySyncSnapshot.MEMBER_COMPLETED_QUESTS;
        if (NbtCompat.getTagId(config, key) != TAG_COMPOUND) return false;

        NBTTagCompound counts = config.getCompoundTag(key);
        NBTTagList members = NbtCompat.getListOrEmpty(config, "members");
        for (int i = 0; i < members.tagCount(); i++) {
            NBTTagCompound member = NbtCompat.getCompoundAt(members, i);
            if (member == null || NbtCompat.getTagId(member, "uuid") != TAG_STRING) continue;
            String memberId;
            try {
                memberId = UUID.fromString(member.getString("uuid")).toString();
            } catch (IllegalArgumentException malformedUuid) {
                // PartyInstance also skips roster rows whose UUID cannot be parsed.
                continue;
            }
            if (NbtCompat.getTagId(counts, memberId) != TAG_INT || counts.getInteger(memberId) < 0) return false;
        }
        return true;
    }
}
