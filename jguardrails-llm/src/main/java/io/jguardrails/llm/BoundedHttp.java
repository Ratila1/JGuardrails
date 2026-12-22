package io.jguardrails.llm;

import io.jguardrails.core.GuardrailException;

import java.io.ByteArrayOutputStream;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Flow;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Bounded HTTP exchange helper: enforces a total request+body deadline and a byte limit while
 * streaming the response body, without buffering an unbounded body in memory.
 */
final class BoundedHttp {

    private static final ScheduledExecutorService TIMER =
            Executors.newSingleThreadScheduledExecutor(runnable -> {
                Thread thread = new Thread(runnable, "jguardrails-http-timeout");
                thread.setDaemon(true);
                return thread;
            });

    private BoundedHttp() {
    }

    static CompletableFuture<HttpResponse<String>> send(HttpClient client, HttpRequest request,
                                                        int maxBytes, long timeoutMs,
                                                        String provider) {
        CompletableFuture<HttpResponse<String>> raw = client.sendAsync(request,
                info -> new BoundedSubscriber(maxBytes, provider));
        CompletableFuture<HttpResponse<String>> result = new CompletableFuture<>();
        AtomicBoolean timedOut = new AtomicBoolean(false);
        ScheduledFuture<?> deadline = TIMER.schedule(() -> {
            timedOut.set(true);
            raw.cancel(true);
        }, timeoutMs, TimeUnit.MILLISECONDS);
        raw.whenComplete((response, error) -> {
            deadline.cancel(false);
            if (timedOut.get()) {
                result.completeExceptionally(new GuardrailException(
                        provider + " API request timed out"));
                return;
            }
            if (error != null) {
                Throwable cause = unwrap(error);
                if (cause instanceof CancellationException) {
                    result.completeExceptionally(new GuardrailException(
                            provider + " API request was cancelled"));
                } else if (cause instanceof GuardrailException guardrailException) {
                    result.completeExceptionally(guardrailException);
                } else if (cause instanceof java.net.http.HttpTimeoutException) {
                    result.completeExceptionally(new GuardrailException(
                            provider + " API request timed out"));
                } else {
                    result.completeExceptionally(new GuardrailException(
                            "Failed to call " + provider + " API", cause));
                }
                return;
            }
            result.complete(response);
        });
        return result;
    }

    static LlmResponse await(CompletableFuture<LlmResponse> future, String provider) {
        try {
            return future.join();
        } catch (CancellationException e) {
            throw new GuardrailException(provider + " API request was cancelled", e);
        } catch (CompletionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof GuardrailException guardrailException) {
                throw guardrailException;
            }
            if (cause instanceof CancellationException) {
                throw new GuardrailException(provider + " API request was cancelled", cause);
            }
            throw new GuardrailException("Failed to call " + provider + " API", cause);
        }
    }

    private static Throwable unwrap(Throwable error) {
        Throwable current = error;
        while (current instanceof CompletionException && current.getCause() != null) {
            current = current.getCause();
        }
        return current;
    }

    private static final class BoundedSubscriber
            implements HttpResponse.BodySubscriber<String> {

        private final CompletableFuture<String> result = new CompletableFuture<>();
        private final ByteArrayOutputStream buffer = new ByteArrayOutputStream();
        private final int maxBytes;
        private final String provider;
        private Flow.Subscription subscription;
        private boolean finished;

        private BoundedSubscriber(int maxBytes, String provider) {
            this.maxBytes = maxBytes;
            this.provider = provider;
        }

        @Override
        public void onSubscribe(Flow.Subscription subscription) {
            this.subscription = subscription;
            subscription.request(1);
        }

        @Override
        public void onNext(List<ByteBuffer> items) {
            if (finished) {
                return;
            }
            for (ByteBuffer item : items) {
                ByteBuffer view = item.slice();
                int remaining = view.remaining();
                if (buffer.size() + remaining > maxBytes) {
                    finished = true;
                    subscription.cancel();
                    result.completeExceptionally(new GuardrailException(
                            provider + " API response exceeded size limit"));
                    return;
                }
                byte[] bytes = new byte[remaining];
                view.get(bytes);
                buffer.write(bytes, 0, remaining);
            }
            subscription.request(1);
        }

        @Override
        public void onError(Throwable throwable) {
            if (!finished) {
                finished = true;
                result.completeExceptionally(throwable);
            }
        }

        @Override
        public void onComplete() {
            if (!finished) {
                finished = true;
                result.complete(new String(buffer.toByteArray(), StandardCharsets.UTF_8));
            }
        }

        @Override
        public CompletableFuture<String> getBody() {
            return result;
        }
    }
}
