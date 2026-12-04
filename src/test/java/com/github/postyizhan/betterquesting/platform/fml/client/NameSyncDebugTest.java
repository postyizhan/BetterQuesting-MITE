package com.github.postyizhan.betterquesting.platform.fml.client;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

/** {@link NameSyncDebug#isEnabled} 是纯函数的开关判定；不加载 Minecraft，也不碰系统属性。 */
class NameSyncDebugTest {
    /** 开启取值：{@code 1}、{@code true}（忽略大小写）、带首尾空白的 {@code true}。 */
    @Test
    void enabledValuesAreRecognized() {
        assertTrue(NameSyncDebug.isEnabled("1"));
        assertTrue(NameSyncDebug.isEnabled("true"));
        assertTrue(NameSyncDebug.isEnabled("TRUE"));
        assertTrue(NameSyncDebug.isEnabled(" true "));
    }

    /** 关闭取值：null、空串、{@code 0}、{@code yes}、{@code false}。 */
    @Test
    void otherValuesAreRejected() {
        assertFalse(NameSyncDebug.isEnabled(null));
        assertFalse(NameSyncDebug.isEnabled(""));
        assertFalse(NameSyncDebug.isEnabled("0"));
        assertFalse(NameSyncDebug.isEnabled("yes"));
        assertFalse(NameSyncDebug.isEnabled("false"));
    }
}
