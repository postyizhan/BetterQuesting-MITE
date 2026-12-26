package com.github.postyizhan.betterquesting.platform.fml;

/**
 * CB4BQ Hardcore Switch Block (upstream {@code lokko12.CB4BQ.BlockHSB}).
 */
final class BlockHSB extends BlockCb4BqBase {
    BlockHSB(int id) {
        super(id, Cb4BqActions.Action.HARDCORE_TOGGLE);
    }
}
