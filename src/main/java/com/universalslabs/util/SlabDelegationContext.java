package com.universalslabs.util;

import com.universalslabs.block.entity.SlabHostBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicInteger;

public final class SlabDelegationContext {
    public static final AtomicInteger ACTIVE_DEPTH = new AtomicInteger(0);
    private static final ThreadLocal<Deque<Frame>> FRAMES = ThreadLocal.withInitial(ArrayDeque::new);

    private SlabDelegationContext() {}

    public record Frame(
            Level level,
            BlockPos pos,
            @Nullable SlabHostBlockEntity host,
            BlockState overrideState,
            boolean suppressSetBlock
    ) {}

    public static Handle enter(Level level, BlockPos pos, SlabHostBlockEntity host) {
        return enter(level, pos, host, false);
    }

    public static Handle enter(Level level, BlockPos pos, SlabHostBlockEntity host, boolean suppressSetBlock) {
        Deque<Frame> deque = FRAMES.get();
        deque.push(new Frame(level, pos.immutable(), host, host.getMountedState(), suppressSetBlock));
        ACTIVE_DEPTH.incrementAndGet();
        return new Handle(deque, 1);
    }

    /**
     * Delegates both halves of a horizontal multi-block (such as BedBlock FOOT + HEAD)
     * so vanilla/modded logic and DoubleBlockCombiner see both real states at once.
     */
    public static Handle enterPair(Level level, SlabHostBlockEntity primary, @Nullable SlabHostBlockEntity partner) {
        return enterPair(level, primary, partner, false);
    }

    public static Handle enterPair(Level level, SlabHostBlockEntity primary, @Nullable SlabHostBlockEntity partner,
                                   boolean suppressSetBlock) {
        Deque<Frame> deque = FRAMES.get();
        deque.push(new Frame(level, primary.getBlockPos().immutable(), primary,
                primary.getMountedState(), suppressSetBlock));
        int count = 1;
        if (partner != null) {
            deque.push(new Frame(level, partner.getBlockPos().immutable(), partner,
                    partner.getMountedState(), suppressSetBlock));
            count++;
        }
        ACTIVE_DEPTH.addAndGet(count);
        return new Handle(deque, count);
    }

    /**
     * Delegates a primary block and intercepts setBlock/getBlockState on an auxiliary position
     * (e.g. pos.above() during setPlacedBy of modded two-block-tall structures).
     */
    public static Handle enterWithSuppressedNeighbor(Level level, SlabHostBlockEntity primary,
                                                     BlockPos neighborPos, BlockState neighborState) {
        Deque<Frame> deque = FRAMES.get();
        deque.push(new Frame(level, primary.getBlockPos().immutable(), primary,
                primary.getMountedState(), false));
        deque.push(new Frame(level, neighborPos.immutable(), null, neighborState, true));
        ACTIVE_DEPTH.addAndGet(2);
        return new Handle(deque, 2);
    }

    @Nullable
    public static Frame findActive(Level level, BlockPos pos) {
        if (ACTIVE_DEPTH.get() == 0) return null;
        Deque<Frame> deque = FRAMES.get();
        if (deque.isEmpty()) return null;
        for (Frame frame : deque) {
            if (frame.level == level && frame.pos.equals(pos)) {
                return frame;
            }
        }
        return null;
    }

    public static final class Handle implements AutoCloseable {
        private final Deque<Frame> deque;
        private final int count;
        private boolean closed = false;

        private Handle(Deque<Frame> deque, int count) {
            this.deque = deque;
            this.count = count;
        }

        @Override
        public void close() {
            if (!closed) {
                closed = true;
                for (int i = 0; i < count; i++) {
                    deque.pop();
                }
                ACTIVE_DEPTH.addAndGet(-count);
            }
        }
    }
}
