package com.project3.lms.catalog.common;

import java.util.UUID;

import org.slf4j.MDC;

public final class Trace {

    private static final String KEY = "traceId";

    /** Separate from MDC since tracing rewrites it. */
    private static final ThreadLocal<String> CURRENT = new ThreadLocal<>();

    private Trace() {
    }

    public static String current() {
        return CURRENT.get();
    }

    public static String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    public static Scope start(String traceId) {
        CURRENT.set(traceId);
        MDC.put(KEY, traceId);
        return () -> {
            CURRENT.remove();
            MDC.remove(KEY);
        };
    }

    public interface Scope extends AutoCloseable {
        @Override
        void close();
    }
}
