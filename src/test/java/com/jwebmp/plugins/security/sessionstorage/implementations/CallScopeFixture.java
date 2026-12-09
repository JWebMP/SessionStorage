package com.jwebmp.plugins.security.sessionstorage.implementations;

import com.guicedee.client.IGuiceContext;
import com.guicedee.client.scopes.CallScoper;
import io.vertx.core.Vertx;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

/**
 * Boots the real Guiced context once (HTTP listeners off) and runs test bodies inside a real call scope on a Vert.x
 * context, the same way an incoming Ajax call or WebSocket message is handled. Everything the plugin publishes to the
 * Vert.x event bus is recorded, so broadcasts can be asserted without a socket.
 */
final class CallScopeFixture {
    /** An event bus publication. */
    record Published(String address, String body) {}

    private static final List<Published> PUBLISHED = new CopyOnWriteArrayList<>();
    private static final Vertx VERTX;
    private static final CallScoper SCOPER;

    static {
        System.setProperty("HTTP_ENABLED", "false");
        VERTX = IGuiceContext.get(Vertx.class);
        SCOPER = IGuiceContext.get(CallScoper.class);
        VERTX.eventBus().addOutboundInterceptor(context -> {
            PUBLISHED.add(new Published(context.message().address(), String.valueOf(context.message().body())));
            context.next();
        });
    }

    private CallScopeFixture() {}

    /** Everything published to the event bus since the fixture last cleared it. */
    static List<Published> published() {
        return PUBLISHED;
    }

    /** Runs the body in a fresh call scope and returns its result; failures (including assertions) are rethrown. */
    static <T> T evaluateInCallScope(Callable<T> body) throws Exception {
        PUBLISHED.clear();
        try {
            return VERTX.executeBlocking(() -> {
                        SCOPER.enter();
                        try {
                            return body.call();
                        } finally {
                            SCOPER.exit();
                        }
                    })
                    .toCompletionStage()
                    .toCompletableFuture()
                    .get(30, TimeUnit.SECONDS);
        } catch (ExecutionException e) {
            if (e.getCause() instanceof Exception cause) {
                throw cause;
            }
            if (e.getCause() instanceof Error error) {
                throw error;
            }
            throw e;
        }
    }

    /** Runs a body that has no result. */
    static void inCallScope(ThrowingRunnable body) throws Exception {
        evaluateInCallScope(() -> {
            body.run();
            return null;
        });
    }

    @FunctionalInterface
    interface ThrowingRunnable {
        void run() throws Exception;
    }
}
