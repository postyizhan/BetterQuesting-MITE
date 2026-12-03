package com.github.postyizhan.betterquesting.network.name;

import net.minecraft.NBTTagCompound;

import java.util.Objects;

/**
 * 不可变值对象：名称缓存同步回包里的一个元素（上游 {@code NameCache.writeToNBT}
 * 构造的每个 compound，NameCache.java:81-85）。
 *
 * <p>名称缓存条目对本层是<b>不透明</b> compound：{@code uuid} / {@code name} /
 * {@code isOP} 三个键由 {@code NameCache} 负责，codec 不解析、不校验其中任何键，
 * 原样搬运，由客户端的 {@code NameCache.readFromNBT} 负责解释。</p>
 *
 * <p>不变量：{@code entry} 永不为 null；紧凑构造器做 {@code copy()}，
 * 访问器也返回 {@code copy()}，调用方拿到的永远是独立副本（与
 * {@code PartySyncEntry} 做法一致）。</p>
 *
 * <p>record 自带按 {@code entry} 内容比较的 {@code equals}，但 {@code NBTTagCompound}
 * 可变，同一对象比较结果会随时间变化；不应依赖 {@code equals}/{@code hashCode}。</p>
 */
public record NameSyncEntry(NBTTagCompound entry) {

    /**
     * 紧凑构造器：拒绝 null 并对 {@code entry} 做深拷贝。
     *
     * @param entry 名称缓存条目 compound，非 null（存副本）
     * @throws NullPointerException {@code entry} 为 null
     */
    public NameSyncEntry {
        Objects.requireNonNull(entry, "entry");
        entry = (NBTTagCompound) entry.copy();
    }

    /**
     * @return 条目的深拷贝，永不为 null
     */
    @Override
    public NBTTagCompound entry() {
        return (NBTTagCompound) entry.copy();
    }
}
