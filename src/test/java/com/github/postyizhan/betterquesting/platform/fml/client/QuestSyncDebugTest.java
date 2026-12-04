package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** {@link QuestSyncDebug#isEnabled} 是纯函数的开关判定；不加载 Minecraft，也不碰系统属性。 */
class QuestSyncDebugTest {
    /** 开启取值：{@code 1}、{@code true}（忽略大小写）、带首尾空白的 {@code true}。 */
    @Test
    void enabledValuesAreRecognized() {
        assertTrue(QuestSyncDebug.isEnabled("1"));
        assertTrue(QuestSyncDebug.isEnabled("true"));
        assertTrue(QuestSyncDebug.isEnabled("TRUE"));
        assertTrue(QuestSyncDebug.isEnabled(" true "));
    }

    /** 关闭取值：null、空串、{@code 0}、{@code yes}、{@code false}。 */
    @Test
    void otherValuesAreRejected() {
        assertFalse(QuestSyncDebug.isEnabled(null));
        assertFalse(QuestSyncDebug.isEnabled(""));
        assertFalse(QuestSyncDebug.isEnabled("0"));
        assertFalse(QuestSyncDebug.isEnabled("yes"));
        assertFalse(QuestSyncDebug.isEnabled("false"));
    }
}
