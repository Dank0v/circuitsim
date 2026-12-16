package com.circuitsim.testutil;

import com.circuitsim.block.ResistorBlock;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertSame;

class TestBlocksTest {
    @Test
    void blocksAreAllocatedOnceAfterBootstrap() {
        ResistorBlock r = TestBlocks.block(ResistorBlock.class);
        assertSame(r, TestBlocks.block(ResistorBlock.class));
    }
}
