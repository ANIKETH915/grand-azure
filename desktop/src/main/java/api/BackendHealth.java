package api;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import java.net.ProxySelector;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/**
 * Centralized, non-overlapping backend readiness monitor for the connected desktop client.
 * All network I/O runs off the Swing EDT on a single daemon thread.
 */
public final class BackendHealth implements AutoCloseable {
    public enum State { CHECKING, WAKING, READY, UNAVAILABLE }

    public record Snapshot(State state, int attempts, long elapsedMs, String lastError, boolean timedOut) {
        public boolean isReady() { return state == State.READY; }
        public boolean isUnavailable() { return state == State.UNAVAILABLE; }
    }

    public record ProbeResult(boolean ok, String reason) {
        public static ProbeResult up() { return new ProbeResult(true, null); }
        public static ProbeResult fail(String reason) { return new ProbeResult(false, reason); }
    }

    public static final long MAX_WAIT_MS = 180_000L;
    public static final long FIRST_RETRY_MS = 1_000L;
    public static final long LONGEST_RETRY_MS = 12_000L;
    public static final long REQUEST_TIMEOUT_MS = 12_000L;

    private final URI healthUri;
    private final HttpClient http;
    private final long maxWaitMs;
    private final long firstRetryMs;
    private final long requestTimeoutMs;
    private final LongSupplier clockMs;
    private final ScheduledExecutorService scheduler;
    private final List<Consumer<Snapshot>> listeners = new CopyOnWriteArrayList<>();

    private final Object lock = new Object();
    private State state = State.CHECKING;
    private int attempts;
    private long startedAtMs;
    private long deadlineAtMs;
    private String lastError;
    private boolean timedOut;
    private boolean inFlight;
    private boolean closed;
    private long generation;
    private ScheduledFuture<?> retryTask;
    private CompletableFuture<HttpResponse<byte[]>> activeRequest;

    public BackendHealth(URI healthUri) {
        this(healthUri, MAX_WAIT_MS, FIRST_RETRY_MS, REQUEST_TIMEOUT_MS, System::currentTimeMillis);
    }

    public BackendHealth(URI healthUri, long maxWaitMs, long firstRetryMs, long requestTimeoutMs, LongSupplier clockMs) {
        if (healthUri == null || !healthUri.isAbsolute()) {
            throw new IllegalArgumentException("Health URI must be absolute.");
        }
        String scheme = healthUri.getScheme() == null ? "" : healthUri.getScheme().toLowerCase(Locale.ROOT);
        if (!"https".equals(scheme) && !"http".equals(scheme)) {
            throw new IllegalArgumentException("Unsupported health URI scheme: " + scheme);
        }
        this.healthUri = healthUri;
        this.maxWaitMs = Math.max(1L, maxWaitMs);
        this.firstRetryMs = Math.max(1L, firstRetryMs);
        this.requestTimeoutMs = Math.max(1L, requestTimeoutMs);
        this.clockMs = clockMs;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .followRedirects(HttpClient.Redirect.NEVER)
                .proxy(ProxySelector.of(null))
                .build();
        AtomicInteger counter = new AtomicInteger(1);
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "grandazure-health-" + counter.getAndIncrement());
            t.setDaemon(true);
            return t;
        });
    }

    public static boolean isAcceptedJsonContentType(String rawHeader) {
        if (rawHeader == null || rawHeader.isBlank()) return false;
        String mime = rawHeader.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
        return "application/json".equals(mime)
                || "application/vnd.spring-boot.actuator.v3+json".equals(mime)
                || "application/vnd.spring-boot.actuator.v2+json".equals(mime);
    }

    public static ProbeResult evaluateResponse(int statusCode, String contentType, byte[] body) {
        if (statusCode != 200) {
            return ProbeResult.fail("The service is temporarily unavailable. Please try again.");
        }
        if (!isAcceptedJsonContentType(contentType)) {
            return ProbeResult.fail("The service is temporarily unavailable. Please try again.");
        }
        if (body == null || body.length == 0 || body.length > 65_536) {
            return ProbeResult.fail("The service is temporarily unavailable. Please try again.");
        }
        try {
            JsonElement parsed = JsonParser.parseString(new String(body, StandardCharsets.UTF_8));
            if (!parsed.isJsonObject()) {
                return ProbeResult.fail("The service is temporarily unavailable. Please try again.");
            }
            JsonObject obj = parsed.getAsJsonObject();
            String status = obj.has("status") && obj.get("status").isJsonPrimitive()
                    ? obj.get("status").getAsString()
                    : "";
            if ("UP".equalsIgnoreCase(status)) {
                return ProbeResult.up();
            }
            return ProbeResult.fail("Getting things ready. Please wait.");
        } catch (JsonParseException | IllegalStateException ex) {
            return ProbeResult.fail("The service is temporarily unavailable. Please try again.");
        }
    }

    /** Waits longer after every failed try, and never exactly as long as other computers do. */
    static long retryDelay(long first, int attempt, double random) {
        return (long) (Math.min(LONGEST_RETRY_MS, first * Math.pow(1.7, Math.max(0, attempt - 1))) * (.75 + random / 2));
    }

    private static boolean offline(Throwable problem) {
        for (Throwable t = problem; t != null; t = t.getCause()) if (t instanceof java.nio.channels.UnresolvedAddressException || t instanceof java.net.UnknownHostException) return true;
        return false;
    }

    public Snapshot snapshot() {
        synchronized (lock) {
            long elapsed = startedAtMs <= 0L ? 0L : Math.max(0L, clockMs.getAsLong() - startedAtMs);
            return new Snapshot(state, attempts, elapsed, lastError, timedOut);
        }
    }

    public void addListener(Consumer<Snapshot> listener) {
        if (listener == null) return;
        listeners.add(listener);
        listener.accept(snapshot());
    }

    public void removeListener(Consumer<Snapshot> listener) {
        if (listener != null) listeners.remove(listener);
    }

    private void emit(Snapshot snap) {
        for (Consumer<Snapshot> listener : listeners) {
            try {
                listener.accept(snap);
            } catch (RuntimeException ignored) {
                // Keep monitor resilient against listener failures.
            }
        }
    }

    public void start() {
        startInternal(false);
    }

    public void retry() {
        startInternal(true);
    }

    public void reportUnavailable(String reason) {
        Snapshot snap;
        long gen;
        synchronized (lock) {
            if (closed || inFlight || retryTask != null) return;
            cancelPendingLocked();
            gen = generation;
            startedAtMs = clockMs.getAsLong();
            deadlineAtMs = startedAtMs + maxWaitMs;
            attempts = 0;
            timedOut = false;
            lastError = (reason == null || reason.isBlank()) ? "The service is temporarily unavailable. Please try again." : reason;
            state = State.WAKING;
            snap = new Snapshot(state, attempts, 0L, lastError, false);
        }
        emit(snap);
        dispatchAttempt(gen);
    }

    private void startInternal(boolean force) {
        Snapshot snap;
        long gen;
        synchronized (lock) {
            if (closed) return;
            if (inFlight) return;
            if (!force && (state == State.READY || retryTask != null)) return;
            cancelPendingLocked();
            gen = generation;
            startedAtMs = clockMs.getAsLong();
            deadlineAtMs = startedAtMs + maxWaitMs;
            attempts = 0;
            timedOut = false;
            lastError = null;
            state = State.CHECKING;
            snap = new Snapshot(state, attempts, 0L, lastError, false);
        }
        emit(snap);
        dispatchAttempt(gen);
    }

    private void dispatchAttempt(long gen) {
        long timeoutMs;
        synchronized (lock) {
            if (closed || gen != generation || inFlight) return;
            long remaining = deadlineAtMs - clockMs.getAsLong();
            if (remaining <= 0L) {
                transitionUnavailableLocked("This is taking longer than expected.", true);
                return;
            }
            inFlight = true;
            attempts++;
            timeoutMs = Math.max(1L, Math.min(requestTimeoutMs, remaining));
        }

        HttpRequest request = HttpRequest.newBuilder(healthUri)
                .timeout(Duration.ofMillis(timeoutMs))
                .header("Accept", "application/json, application/vnd.spring-boot.actuator.v3+json")
                .GET()
                .build();

        CompletableFuture<HttpResponse<byte[]>> future;
        try {
            future = http.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
        } catch (RuntimeException ex) {
            handleFailure(gen, "The service is temporarily unavailable. Please try again.");
            return;
        }

        ScheduledFuture<?> timeoutGuard;
        synchronized (lock) {
            if (closed || gen != generation) {
                future.cancel(true);
                inFlight = false;
                return;
            }
            activeRequest = future;
            timeoutGuard = scheduler.schedule(() -> {
                if (future.cancel(true)) {
                    handleFailure(gen, "This is taking longer than expected.");
                }
            }, timeoutMs, TimeUnit.MILLISECONDS);
        }

        future.whenComplete((response, throwable) -> {
            timeoutGuard.cancel(false);
            if (offline(throwable)) {
                // Without a network the server isn't starting; it just can't be reached.
                synchronized (lock) {
                    if (!closed && gen == generation) transitionUnavailableLocked("This computer is offline.", false);
                }
                return;
            }
            if (throwable != null) {
                handleFailure(gen, "The service is temporarily unavailable. Please try again.");
                return;
            }
            String contentType = response.headers().firstValue("content-type").orElse("");
            ProbeResult result = evaluateResponse(response.statusCode(), contentType, response.body());
            if (result.ok()) {
                handleSuccess(gen);
            } else {
                handleFailure(gen, result.reason());
            }
        });
    }

    private void handleSuccess(long gen) {
        Snapshot snap;
        synchronized (lock) {
            if (closed || gen != generation) return;
            clearTimersAndRequestLocked();
            inFlight = false;
            state = State.READY;
            timedOut = false;
            lastError = null;
            snap = new Snapshot(state, attempts, Math.max(0L, clockMs.getAsLong() - startedAtMs), null, false);
        }
        emit(snap);
    }

    private void handleFailure(long gen, String reason) {
        Snapshot snap;
        boolean expired;
        synchronized (lock) {
            if (closed || gen != generation) return;
            clearTimersAndRequestLocked();
            inFlight = false;
            long remaining = deadlineAtMs - clockMs.getAsLong();
            if (remaining <= 0L) {
                expired = true;
                timedOut = true;
                state = State.UNAVAILABLE;
                lastError = "This is taking longer than expected.";
                snap = new Snapshot(state, attempts, Math.max(0L, clockMs.getAsLong() - startedAtMs), lastError, true);
            } else {
                expired = false;
                timedOut = false;
                state = State.WAKING;
                lastError = (reason == null || reason.isBlank()) ? "Getting things ready. Please wait." : reason;
                snap = new Snapshot(state, attempts, Math.max(0L, clockMs.getAsLong() - startedAtMs), lastError, false);
                long delay = Math.min(retryDelay(firstRetryMs, attempts, Math.random()), remaining);
                retryTask = scheduler.schedule(() -> {
                    synchronized (lock) {
                        retryTask = null;
                    }
                    dispatchAttempt(gen);
                }, delay, TimeUnit.MILLISECONDS);
            }
        }
        emit(snap);
        if (expired) {
            // Stay idle until manual retry().
        }
    }

    private void transitionUnavailableLocked(String reason, boolean isTimeout) {
        clearTimersAndRequestLocked();
        inFlight = false;
        state = State.UNAVAILABLE;
        timedOut = isTimeout;
        lastError = reason;
        Snapshot snap = new Snapshot(state, attempts, Math.max(0L, clockMs.getAsLong() - startedAtMs), lastError, isTimeout);
        // Notify outside lock via scheduler to avoid deadlocks with EDT listeners.
        if (!closed) {
            scheduler.execute(() -> emit(snap));
        }
    }

    private void clearTimersAndRequestLocked() {
        if (retryTask != null) {
            retryTask.cancel(false);
            retryTask = null;
        }
        if (activeRequest != null) {
            activeRequest.cancel(true);
            activeRequest = null;
        }
    }

    private void cancelPendingLocked() {
        generation++;
        clearTimersAndRequestLocked();
        inFlight = false;
    }

    public void cancelPending() {
        synchronized (lock) {
            cancelPendingLocked();
        }
    }

    @Override
    public void close() {
        synchronized (lock) {
            closed = true;
            cancelPendingLocked();
        }
        listeners.clear();
        scheduler.shutdownNow();
    }
}
