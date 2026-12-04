package com.github.postyizhan.betterquesting.platform.fml.client;

import com.github.postyizhan.betterquesting.BetterQuestingMod;

/**
 * 客户端任务同步链路的运行时取证日志开关。
 *
 * <p><b>默认关闭。</b>只有设置系统属性 {@code -Dbq.debug.questsync=1} 或
 * {@code -Dbq.debug.questsync=true} 才会输出日志，其余取值（含未设置）一律不输出。</p>
 *
 * <p>本类只用于运行时取证：证明登录同步链路端到端真的跑过。它不改变任何业务行为，
 * 关闭时不产生任何副作用。所有日志行统一带 {@code BetterQuesting questsync: } 前缀，
 * 便于在日志里 grep {@code questsync}。</p>
 */
public final class QuestSyncDebug {
    /** 控制开关的系统属性名；取值 {@code 1} 或 {@code true}（忽略大小写与首尾空白）时开启。 */
    public static final String PROPERTY = "bq.debug.questsync";

    private static final String PREFIX = "BetterQuesting questsync: ";

    private QuestSyncDebug() {
    }

    /**
     * 纯函数：判断原始属性取值是否表示开启。
     *
     * <p>不直接用 {@link Boolean#getBoolean}，因为它只认 {@code "true"}，不认 {@code "1"}。</p>
     *
     * @param raw 系统属性的原始取值，可为 null
     * @return {@code raw} 非 null 且 trim 后等于 {@code "1"} 或忽略大小写等于 {@code "true"} 时为 true
     */
    static boolean isEnabled(String raw) {
        if (raw == null) {
            return false;
        }
        String trimmed = raw.trim();
        return trimmed.equals("1") || trimmed.equalsIgnoreCase("true");
    }

    /** 读取当前系统属性，判断调试日志是否开启。 */
    static boolean enabled() {
        return isEnabled(System.getProperty(PROPERTY));
    }

    /**
     * 开关开启时以 info 级别输出一条带统一前缀的日志；关闭时直接返回。
     *
     * <p>日志系统自身出问题（{@link RuntimeException} / {@link Error}）时吞掉，
     * 取证日志绝不能影响业务链路。</p>
     *
     * @param message 日志正文，不含前缀
     */
    static void info(String message) {
        if (!enabled()) {
            return;
        }
        try {
            BetterQuestingMod.LOGGER.info(PREFIX + message);
        } catch (RuntimeException | Error ignored) {
        }
    }
}
