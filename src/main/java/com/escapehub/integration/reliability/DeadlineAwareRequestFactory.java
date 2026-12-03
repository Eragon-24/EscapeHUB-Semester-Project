package com.escapehub.integration.reliability;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.JdkClientHttpRequestFactory;

/**
 * Creates JDK HTTP requests whose timeout is the configured read timeout, but never more than the time that is left
 * of the total deadline of the logical request (see {@link AttemptTimeout}). The JDK request timeout covers the
 * connection, the wait for the response and the reading of the body.
 */
final class DeadlineAwareRequestFactory implements ClientHttpRequestFactory {

    private static final Duration SMALLEST_TIMEOUT = Duration.ofMillis(1);

    private final HttpClient client;
    private final Duration readTimeout;

    /**
     * Creates the factory.
     *
     * @param client the shared HTTP client, which also holds the connect timeout
     * @param readTimeout the longest time one attempt may take when the deadline allows it
     */
    DeadlineAwareRequestFactory(final HttpClient client, final Duration readTimeout) {
        this.client = client;
        this.readTimeout = readTimeout;
    }

    @Override
    public ClientHttpRequest createRequest(final URI uri, final HttpMethod httpMethod) throws IOException {
        Duration timeout = readTimeout;
        final Duration left = AttemptTimeout.current();
        if (left != null && left.compareTo(timeout) < 0) {
            timeout = left;
        }
        if (timeout.compareTo(SMALLEST_TIMEOUT) < 0) {
            timeout = SMALLEST_TIMEOUT;
        }
        final JdkClientHttpRequestFactory delegate = new JdkClientHttpRequestFactory(client);
        delegate.setReadTimeout(timeout);
        return delegate.createRequest(uri, httpMethod);
    }
}
