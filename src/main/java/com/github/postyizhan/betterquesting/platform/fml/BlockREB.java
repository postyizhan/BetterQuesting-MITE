package com.github.postyizhan.betterquesting.platform.fml;

/**
 * CB4BQ Reset Quest Block (upstream {@code lokko12.CB4BQ.BlockREB}).
 */
final class BlockREB extends BlockCb4BqBase {
    BlockREB(int id) {
        super(id, Cb4BqActions.Action.RESET_SELF);
    }
}
