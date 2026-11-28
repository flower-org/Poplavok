package com.poplavok.bots;

import com.flower.conf.FlowExec;
import com.flower.engine.Flower;
import com.poplavok.bots.selldown.SellDownFlow;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * The one Flower engine every bot Flow runs on, created on first use. It has its own daemon threads, more than one
 * so that a Step blocked in a slow exchange call doesn't hold up other bots. Flow types must be registered in
 * {@link #create()}, as Flower takes no new ones once initialized.
 */
public final class FlowerService {
    private static final int THREADS = 4;

    private FlowerService() {
    }

    public static <T> FlowExec<T> flowExec(Class<T> flowType) {
        return Holder.FLOWER.getFlowExec(flowType);
    }

    private static final class Holder {
        static final Flower FLOWER = create();
    }

    private static Flower create() {
        AtomicInteger threadNo = new AtomicInteger();
        ScheduledExecutorService threads = Executors.newScheduledThreadPool(THREADS, runnable -> {
            Thread thread = new Thread(runnable, "bot-flower-" + threadNo.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        });
        Flower flower = new Flower(threads);
        flower.registerFlow(SellDownFlow.class);
        flower.initialize();
        return flower;
    }
}
