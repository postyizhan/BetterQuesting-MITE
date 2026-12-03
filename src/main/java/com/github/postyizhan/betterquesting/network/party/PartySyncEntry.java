package com.github.postyizhan.betterquesting.network.party;

import net.minecraft.NBTTagCompound;

import java.util.Objects;

/**
 * 不可变值对象：队伍同步回包里的一个元素（上游 {@code NetPartySync.sendSync} 构造的
 * 每个 compound，NetPartySync.java:85-91）。
 *
 * <p>队伍配置对本层是<b>不透明</b> compound：codec 不解析、不校验其中任何键，
 * 原样搬运，由客户端的 {@code IParty.readFromNBT} 负责。</p>
 *
 * <p>不变量：{@code config} 永不为 null；紧凑构造器做 {@code copy()}，
 * 访问器也返回 {@code copy()}，调用方拿到的永远是独立副本。</p>
 *
 * <p>record 自带按 {@code config} 内容比较的 {@code equals}，但 {@code NBTTagCompound}
 * 可变，同一对象比较结果会随时间变化；与 {@link PartyActionMessage} 一致，不应依赖
 * {@code equals}/{@code hashCode}。</p>
 */
public record PartySyncEntry(int partyId, NBTTagCompound config) {

    /**
     * 紧凑构造器：拒绝 null 并对 {@code config} 做深拷贝。
     *
     * @param config 队伍配置 compound，非 null（存副本）
     * @throws NullPointerException {@code config} 为 null
     */
    public PartySyncEntry {
        Objects.requireNonNull(config, "config");
        config = (NBTTagCompound) config.copy();
    }

    /**
     * @return 队伍配置的深拷贝，永不为 null
     */
    @Override
    public NBTTagCompound config() {
        return (NBTTagCompound) config.copy();
    }
}
