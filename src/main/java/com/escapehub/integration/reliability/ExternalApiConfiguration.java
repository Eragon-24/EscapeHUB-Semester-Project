package com.escapehub.integration.reliability;

import java.net.http.HttpClient;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

/**
 * US-034: the one place where outgoing HTTP clients of the integrations get their finite timeouts, retry policy
 * and rate limit. Every adapter receives this builder, so no integration can forget the policy.
 */
@Configuration
@EnableConfigurationProperties(ExternalApiProperties.class)
public class ExternalApiConfiguration {

    /**
     * Supplies the client builder used by all external API adapters.
     *
     * @param policy the bounded reliability policy
     * @return a builder with timeouts, retries and throttling already applied
     */
    @Bean
    @Primary
    RestClient.Builder externalApiRestClientBuilder(final ExternalApiProperties policy) {
        final HttpClient httpClient = HttpClient.newBuilder()
                .connectTimeout(policy.connectTimeout())
                .followRedirects(HttpClient.Redirect.NORMAL)
                .build();
        final JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(policy.readTimeout());
        final RequestThrottle throttle = new RequestThrottle(
                policy.minRequestInterval(), policy.maxThrottleWait(), System::nanoTime, Sleeper.THREAD);
        return RestClient.builder()
                .requestFactory(factory)
                .requestInterceptor(
                        new ResilientRequestInterceptor(policy, throttle, Sleeper.THREAD, System::nanoTime));
    }
}
