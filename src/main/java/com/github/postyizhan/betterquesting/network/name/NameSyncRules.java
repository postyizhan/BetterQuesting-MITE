package com.github.postyizhan.betterquesting.network.name;

/**
 * 名称缓存同步的纯判定规则，每个方法对应上游 {@code NetNameSync} 里的一处表达式。
 *
 * <p>拆成纯函数是为了让「是否算显式筛选」「merge 旗标怎么算」「客户端何时清库」
 * 可以脱离 {@code NameCache} 与网络层单独被测试锁定。只有三个方法：
 * {@link #hasSelection} / {@link #mergeFlag} / {@link #clearsBeforeApply}。</p>
 *
 * <p><b>接线约束。</b></p>
 * <ul>
 *   <li>服务端必须按 {@link #hasSelection} 决定传给 {@code NameCache.writeToNBT} 的
 *       {@code idList} 是 {@code null} 还是非 null 空列表（上游 NetNameSync.java:109、119）。
 *       <b>查无结果时不能退化成 {@code null}</b>：{@code null} 表示「不过滤」，
 *       「一个人都没查到」会变成全量回包。</li>
 *   <li>客户端清库由 {@code NameCache.readFromNBT(list, merge)} 内部完成
 *       （{@code if (!merge) cache.clear()}，NameCache.java:104）。{@link #clearsBeforeApply}
 *       只供不调用该方法的实现使用，两者不要重复清。</li>
 * </ul>
 */
public final class NameSyncRules {

    private NameSyncRules() {
        // 静态工具类
    }

    /**
     * 请求是否带显式筛选（任一维度给了键）。
     *
     * <p>上游（NetNameSync.java:109）：</p>
     * <pre>
     * List&lt;UUID&gt; idList = (uuids == null && names == null) ? null : new ArrayList&lt;&gt;();
     * </pre>
     * <p>本方法返回 {@code idList == null} 的否定，即 {@code uuidsSpecified || namesSpecified}。
     * 注意列表<b>是否为空</b>不影响结果：只要键存在就算有筛选，服务端 {@code idList}
     * 非 null，回包 {@code merge = true}。</p>
     *
     * @param uuidsSpecified 线上是否带 {@code "uuids"} 键
     * @param namesSpecified 线上是否带 {@code "names"} 键
     * @return true 表示服务端会构造非 null 的 {@code idList}，回包走增量合并
     */
    public static boolean hasSelection(boolean uuidsSpecified, boolean namesSpecified) {
        return uuidsSpecified || namesSpecified;
    }

    /**
     * 回包的 {@code "merge"} 旗标。
     *
     * <p>上游（NetNameSync.java:120）：{@code payload.setBoolean(TAG_MERGE, idList != null)}。
     * 带显式筛选 → 增量合并；请求全部 → 全量替换。</p>
     *
     * @param hasSelection 请求是否带显式筛选，见 {@link #hasSelection}
     * @return 线上 {@code "merge"} 的值
     */
    public static boolean mergeFlag(boolean hasSelection) {
        return hasSelection;
    }

    /**
     * 客户端应用回包前是否先清空名称缓存。
     *
     * <p>上游（NetNameSync.java:155-156）把线上 {@code merge} 原样传给
     * {@code NameCache.INSTANCE.readFromNBT(list, merge)}，后者开头是
     * {@code if (!merge) cache.clear()}（NameCache.java:104）。
     * 本方法只供不调用 {@code readFromNBT} 的实现使用，调用方不要再自己清一遍。</p>
     *
     * @param merge 回包携带的 {@code "merge"} 旗标
     * @return true 表示先清库再应用
     */
    public static boolean clearsBeforeApply(boolean merge) {
        return !merge;
    }
}
