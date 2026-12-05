package com.github.postyizhan.betterquesting.network.standard;

/**
 * {@code bq_standard} 两条小通道（{@code score_sync} / {@code task_checkbox}）的纯判定规则，
 * 每个方法对应上游 {@code NetScoreSync} / {@code NetTaskCheckbox} 里的一处表达式。
 *
 * <p>拆成纯函数是为了让「merge 旗标怎么算」「客户端何时清库」「点击请求何时被接受」
 * 可以脱离 {@code ScoreboardBQ} 与网络层单独被测试锁定。</p>
 */
public final class StandardChannelRules {

    private StandardChannelRules() {
        // 静态工具类
    }

    /**
     * 记分板同步报文的 {@code "merge"} 旗标。
     *
     * <p>上游（NetScoreSync.java:36）：{@code payload.setBoolean("merge", player != null)}。
     * 指定了单个玩家（只发该玩家的分数）→ 增量合并；广播给所有人 → 全量替换。</p>
     *
     * @param playerSelected 是否只针对单个玩家（对应上游 {@code player != null}）
     * @return 线上 {@code "merge"} 的值
     */
    public static boolean scoreSyncMerges(boolean playerSelected) {
        return playerSelected;
    }

    /**
     * 客户端应用记分板同步前是否先清空记分板。
     *
     * <p>上游（ScoreboardBQ.java:34，由 NetScoreSync.java:48 调用）：
     * {@code ScoreboardBQ.INSTANCE.readFromNBT(list, merge)} 开头的
     * {@code if (!merge) objectives.clear();}</p>
     *
     * @param merge 报文携带的 {@code "merge"} 旗标
     * @return true 表示先清空记分板再应用
     */
    public static boolean clearsBeforeApply(boolean merge) {
        return !merge;
    }

    /**
     * 服务端是否接受一次复选框点击并继续执行 {@code task.setComplete}。
     *
     * <p>对应上游 {@code NetTaskCheckbox.onServer} 的三处闸门：</p>
     * <ul>
     *   <li>{@code taskId < 0} 直接 return（NetTaskCheckbox.java:49-53）；</li>
     *   <li>{@code quest == null} 直接 return（NetTaskCheckbox.java:55-56）；</li>
     *   <li>{@code !(task instanceof TaskCheckbox)} 直接 return（NetTaskCheckbox.java:58-60）。</li>
     * </ul>
     *
     * <p><b>参数划分</b>：{@code questResolved} 由调用方把「quest 存在」与
     * 「{@code quest.getTasks().getValue(taskId)} 存在」合并成一个布尔——两者对上游是同一种
     * 处理（静默早退），合并后不丢信息。{@code taskIsCheckbox} <b>单独传入</b>而不并进
     * {@code questResolved}：任务存在但不是 {@code TaskCheckbox} 属于客户端发错目标或
     * 协议被篡改，日志需要把「目标不存在」与「目标类型不符」区分开。</p>
     *
     * @param questResolved   quest 存在且其任务列表里存在下标 {@code taskId} 的任务
     * @param taskIsCheckbox  该任务是否为 {@code TaskCheckbox} 实例
     * @param taskId          请求里的任务下标
     * @return true 表示三处闸门全部通过
     */
    public static boolean acceptsCheckboxClick(boolean questResolved, boolean taskIsCheckbox, int taskId) {
        return questResolved && taskIsCheckbox && taskId >= 0;
    }

    public static CheckboxStatus checkboxDecision(boolean taskResolved, boolean taskIsCheckbox, int taskId,
                                                   boolean clickable, boolean completed) {
        if (!taskResolved) return CheckboxStatus.UNKNOWN_TASK;
        if (!acceptsCheckboxClick(taskResolved, taskIsCheckbox, taskId)) return CheckboxStatus.NOT_CLICKABLE;
        if (completed) return CheckboxStatus.ALREADY_COMPLETED;
        return clickable ? CheckboxStatus.CHECKED : CheckboxStatus.NOT_CLICKABLE;
    }
}
