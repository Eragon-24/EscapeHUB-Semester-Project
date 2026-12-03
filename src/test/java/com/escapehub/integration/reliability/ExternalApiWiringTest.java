package com.escapehub.integration.reliability;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.escapehub.puzzle.application.PuzzleFactProvider;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.web.client.RestClient;

/** The real application context applies the policy: adapters get the protected client and a safety net. */
@SpringBootTest
class ExternalApiWiringTest {

    @Autowired
    private RestClient.Builder builder;

    @Autowired
    @Qualifier("puzzleFactProvider")
    private PuzzleFactProvider facts;

    @Autowired
    private ExternalApiProperties policy;

    @Test
    void theSharedClientBuilderCarriesTheReliabilityInterceptor() {
        final List<ClientHttpRequestInterceptor> interceptors = new ArrayList<>();
        builder.requestInterceptors(interceptors::addAll);

        assertTrue(interceptors.stream().anyMatch(ResilientRequestInterceptor.class::isInstance));
    }

    @Test
    void theApplicationWidePuzzleFactProviderIsProtectedByTheSafetyNet() {
        assertInstanceOf(ResilientPuzzleFactProvider.class, facts);
    }

    @Test
    void theDocumentedDefaultsAreBoundFromTheConfiguration() {
        assertEquals(Duration.ofSeconds(2), policy.connectTimeout());
        assertEquals(Duration.ofSeconds(5), policy.readTimeout());
        assertEquals(Duration.ofSeconds(10), policy.totalDeadline());
        assertEquals(3, policy.maxAttempts());
        assertEquals(Duration.ofSeconds(1), policy.minRequestInterval());
    }
}