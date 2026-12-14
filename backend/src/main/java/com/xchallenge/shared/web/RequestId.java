package com.xchallenge.shared.web;

import java.util.regex.Pattern;
import org.slf4j.MDC;

/** Correlation id of the current request (constitution, rule XI). Set by {@link RequestIdFilter}. */
public final class RequestId {

    /** Request and response header that carries the id. */
    public static final String HEADER = "X-Request-Id";

    /** MDC key; the log pattern prints it on every line. */
    public static final String MDC_KEY = "requestId";

    /** Accepted client-supplied ids; anything else is replaced by a server UUID. */
    static final Pattern VALID = Pattern.compile("^[A-Za-z0-9-]{8,64}$");

    private RequestId() {}

    /** The id of the request being handled on this thread, or {@code null} outside a request. */
    public static String current() {
        return MDC.get(MDC_KEY);
    }
}
