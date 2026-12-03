package com.github.postyizhan.betterquesting.network.party;

import com.github.postyizhan.betterquesting.api.util.NbtCompat;
import net.minecraft.NBTTagCompound;

import java.util.Objects;
import java.util.Optional;

/**
 * {@link PartySyncRequest} 的 NBT 编解码，逐键对齐上游
 * {@code NetPartySync.requestSync} / {@code onServer} 的线上布局
 * （NetPartySync.java:106-116）。
 *
 * <p><b>为什么「缺键」与「空数组」必须区分。</b>上游两者都走
 * {@code payload.hasKey(TAG_PARTY_IDS)} 一个判断（NetPartySync.java:114）：</p>
 * <ul>
 *   <li>缺键 → {@code reqIDs == null} → {@code PartyManager.INSTANCE.getEntries()}，
 *       回包 {@code merge = false}，客户端先 {@code reset()} 清库；</li>
 *   <li>空数组 → {@code reqIDs.length == 0} → 提前 return，<b>不发包</b>
 *       （NetPartySync.java:77）。</li>
 * </ul>
 * <p>两者线上行为完全不同，所以不能像 quest 那边那样把空限制折叠成「全部」；
 * 把空数组当缺键，会让一个「什么都不发」的请求变成「全量清库再重灌」。</p>
 *
 * <p><b>解码是入站闸门，严格 fail-closed。</b>MITE 的
 * {@code NBTTagCompound.getIntArray} 在标签类型不符时抛
 * {@code ReportedException} 而不是返回空数组（javap 已核实：checkcast 失败被包成
 * {@code ReportedException}），所以必须先用 {@link NbtCompat#getTagId} 判 11 号
 * int 数组再读。类型不对一律 {@link Optional#empty()}，不让畸形包升级成全量请求。</p>
 */
public final class PartySyncRequestCodec {

    /** 上游 {@code TAG_PARTY_IDS}：可选的队伍 ID 限制。 */
    public static final String TAG_PARTY_IDS = "partyIDs";

    private static final int TAG_INT_ARRAY = 11;

    private PartySyncRequestCodec() {
        // 静态工具类
    }

    /**
     * 序列化一条客户端请求，与上游 {@code requestSync} 逐键一致。
     *
     * <p>只有 {@link PartySyncRequest#idsSpecified()} 为真时才写
     * {@code "partyIDs"}，<b>空数组也写</b>；请求全部队伍时完全不写该键。
     * 不写其他键。</p>
     *
     * @param request 待序列化的请求，非 null
     * @return 线上 compound
     * @throws NullPointerException {@code request} 为 null
     */
    public static NBTTagCompound encode(PartySyncRequest request) {
        Objects.requireNonNull(request, "request");

        NBTTagCompound payload = new NBTTagCompound();
        if (request.idsSpecified()) {
            payload.setIntArray(TAG_PARTY_IDS, request.partyIds());
        }
        return payload;
    }

    /**
     * 从不可信线上数据反序列化队伍同步请求，畸形输入 fail-closed。
     *
     * <p>以下情况返回 {@link Optional#empty()}：</p>
     * <ul>
     *   <li>{@code payload} 为 null；</li>
     *   <li>{@code "partyIDs"} 存在但不是 11 号 int 数组。</li>
     * </ul>
     *
     * <p>缺键解码为 {@link PartySyncRequest#everything()}；键存在且为空数组
     * 解码为 {@code idsSpecified == true}、数量 0 的显式空限制（上游对它不发包）。
     * 未知多余键忽略。本方法对畸形输入不抛异常，也不修改 {@code payload}。</p>
     *
     * @param payload 原始线上 compound，可为 null
     * @return 解码结果，畸形输入为 empty
     */
    public static Optional<PartySyncRequest> decode(NBTTagCompound payload) {
        if (payload == null) {
            return Optional.empty();
        }

        int tagId = NbtCompat.getTagId(payload, TAG_PARTY_IDS);
        if (tagId == 0) {
            return Optional.of(PartySyncRequest.everything());
        }
        if (tagId != TAG_INT_ARRAY) {
            return Optional.empty();
        }

        return Optional.of(PartySyncRequest.restrictedTo(payload.getIntArray(TAG_PARTY_IDS)));
    }
}
