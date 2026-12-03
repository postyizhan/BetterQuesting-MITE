package com.github.postyizhan.betterquesting.network.standard;

import java.util.Objects;
import java.util.UUID;

/**
 * 不可变值对象：一次复选框任务点击请求（上游 {@code NetTaskCheckbox.requestClick} 构造的
 * payload，通道 {@code bq_standard:task_checkbox}）。
 *
 * <p>只携带目标 {@code questId} 与该任务在任务列表里的下标 {@code taskId}；
 * 由哪个玩家点的、是否允许点，都不在报文里，由服务端从连接与权限推导。</p>
 *
 * <p>不变量：{@code questId} 非 null；{@code taskId >= 0}。</p>
 */
public final class CheckboxClick {

    private final UUID questId;
    private final int taskId;

    /**
     * @param questId 目标任务所属的任务 ID，非 null
     * @param taskId  任务在任务列表里的下标，必须 {@code >= 0}
     * @throws NullPointerException     {@code questId} 为 null
     * @throws IllegalArgumentException {@code taskId} 为负
     */
    public CheckboxClick(UUID questId, int taskId) {
        if (taskId < 0) {
            throw new IllegalArgumentException("taskId < 0: " + taskId);
        }
        this.questId = Objects.requireNonNull(questId, "questId");
        this.taskId = taskId;
    }

    /**
     * @return 目标任务所属的任务 ID，永不为 null
     */
    public UUID questId() {
        return questId;
    }

    /**
     * @return 任务下标，永不为负
     */
    public int taskId() {
        return taskId;
    }
}
