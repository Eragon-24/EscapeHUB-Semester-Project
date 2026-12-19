package com.escapehub.integration.correlation;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.escapehub.puzzle.application.PuzzleFactUnavailableException;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class HttpOpenLibraryWorkLookupTest {

    private static final String ENDPOINT =
            "https://openlibrary.org/works/OL481122W.json";

    private static final String SEARCH_ENDPOINT =
            "https://openlibrary.org/search.json?q=key%3A%2Fworks%2FOL481122W"
                    + "&fields=key,title,first_publish_year&limit=5";

    private static final String USER_AGENT = "EscapeHub-test/0.7";

    @Test
    void parsesValidOpenLibraryWorkResponse() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server =
                MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(ENDPOINT))
                .andExpect(header("User-Agent", USER_AGENT))
                .andRespond(withSuccess(
                        "{\"key\":\"/works/OL481122W\","
                                + "\"title\":\"On the Origin of Species\","
                                + "\"first_publish_date\":\"1859\"}",
                        MediaType.APPLICATION_JSON));

        server.expect(requestTo(SEARCH_ENDPOINT))
                .andExpect(header("User-Agent", USER_AGENT))
                .andRespond(withSuccess(
                        "{\"docs\":[{\"key\":\"/works/OL481122W\","
                                + "\"title\":\"On the Origin of Species\","
                                + "\"first_publish_year\":1859}]}",
                        MediaType.APPLICATION_JSON));

        final HttpOpenLibraryWorkLookup lookup =
                new HttpOpenLibraryWorkLookup(builder, properties());

        final OpenLibraryWorkLookup.OpenLibraryWork work =
                lookup.fetchByWorkId("OL481122W");

        assertEquals("OL481122W", work.workId());
        assertEquals("On the Origin of Species", work.title());
        assertEquals(1859, work.firstPublishYear());

        server.verify();
    }

    @Test
    void usesSearchApiWhenWorkHasNoFirstPublishDate() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server =
                MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(
                        "{\"key\":\"/works/OL481122W\","
                                + "\"title\":\"On the Origin of Species\"}",
                        MediaType.APPLICATION_JSON));

        server.expect(requestTo(SEARCH_ENDPOINT))
                .andExpect(header("User-Agent", USER_AGENT))
                .andRespond(withSuccess(
                        "{\"docs\":[{\"key\":\"/works/OL481122W\","
                                + "\"title\":\"On the Origin of Species\","
                                + "\"first_publish_year\":1859}]}",
                        MediaType.APPLICATION_JSON));

        final HttpOpenLibraryWorkLookup lookup =
                new HttpOpenLibraryWorkLookup(builder, properties());

        final OpenLibraryWorkLookup.OpenLibraryWork work =
                lookup.fetchByWorkId("OL481122W");

        assertEquals("OL481122W", work.workId());
        assertEquals("On the Origin of Species", work.title());
        assertEquals(1859, work.firstPublishYear());

        server.verify();
    }

    @Test
    void prefersSearchApiPublicationYearOverInconsistentWorkFirstPublishDate() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server =
                MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(ENDPOINT))
                .andExpect(header("User-Agent", USER_AGENT))
                .andRespond(withSuccess(
                        "{\"key\":\"/works/OL481122W\","
                                + "\"title\":\"On the Origin of Species\","
                                + "\"first_publish_date\":\"1999\"}",
                        MediaType.APPLICATION_JSON));

        server.expect(requestTo(SEARCH_ENDPOINT))
                .andExpect(header("User-Agent", USER_AGENT))
                .andRespond(withSuccess(
                        "{\"docs\":[{\"key\":\"/works/OL481122W\","
                                + "\"title\":\"On the Origin of Species\","
                                + "\"first_publish_year\":1859}]}",
                        MediaType.APPLICATION_JSON));

        final HttpOpenLibraryWorkLookup lookup =
                new HttpOpenLibraryWorkLookup(builder, properties());

        final OpenLibraryWorkLookup.OpenLibraryWork work =
                lookup.fetchByWorkId("OL481122W");

        assertEquals(1859, work.firstPublishYear());

        server.verify();
    }

    @Test
    void fallsBackToWorkFirstPublishDateWhenSearchApiReturnsNoPublicationYear() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server =
                MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(ENDPOINT))
                .andExpect(header("User-Agent", USER_AGENT))
                .andRespond(withSuccess(
                        "{\"key\":\"/works/OL481122W\","
                                + "\"title\":\"On the Origin of Species\","
                                + "\"first_publish_date\":\"November 24, 1859\"}",
                        MediaType.APPLICATION_JSON));

        server.expect(requestTo(SEARCH_ENDPOINT))
                .andExpect(header("User-Agent", USER_AGENT))
                .andRespond(withSuccess(
                        "{\"docs\":[]}",
                        MediaType.APPLICATION_JSON));

        final HttpOpenLibraryWorkLookup lookup =
                new HttpOpenLibraryWorkLookup(builder, properties());

        final OpenLibraryWorkLookup.OpenLibraryWork work =
                lookup.fetchByWorkId("OL481122W");

        assertEquals("OL481122W", work.workId());
        assertEquals("On the Origin of Species", work.title());
        assertEquals(1859, work.firstPublishYear());

        server.verify();
    }

    @Test
    void rejectsWhenSearchApiTitleDoesNotCorrelateWithWorkRecord() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server =
                MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(
                        "{\"key\":\"/works/OL481122W\","
                                + "\"title\":\"On the Origin of Species\","
                                + "\"first_publish_date\":\"1859\"}",
                        MediaType.APPLICATION_JSON));

        server.expect(requestTo(SEARCH_ENDPOINT))
                .andRespond(withSuccess(
                        "{\"docs\":[{\"key\":\"/works/OL481122W\","
                                + "\"title\":\"Completely Different Book\","
                                + "\"first_publish_year\":1859}]}",
                        MediaType.APPLICATION_JSON));

        final HttpOpenLibraryWorkLookup lookup =
                new HttpOpenLibraryWorkLookup(builder, properties());

        assertThrows(
                PuzzleFactUnavailableException.class,
                () -> lookup.fetchByWorkId("OL481122W"));

        server.verify();
    }

    @Test
    void rejectsWhenWorkKeyDoesNotMatchRequestedWorkId() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server =
                MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(
                        "{\"key\":\"/works/OL999999W\","
                                + "\"title\":\"On the Origin of Species\","
                                + "\"first_publish_date\":\"1859\"}",
                        MediaType.APPLICATION_JSON));

        final HttpOpenLibraryWorkLookup lookup =
                new HttpOpenLibraryWorkLookup(builder, properties());

        assertThrows(
                PuzzleFactUnavailableException.class,
                () -> lookup.fetchByWorkId("OL481122W"));

        server.verify();
    }

    @Test
    void rejectsWhenSearchApiDoesNotReturnRequestedWorkAndWorkHasNoDate() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server =
                MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(ENDPOINT))
                .andRespond(withSuccess(
                        "{\"key\":\"/works/OL481122W\","
                                + "\"title\":\"On the Origin of Species\"}",
                        MediaType.APPLICATION_JSON));

        server.expect(requestTo(SEARCH_ENDPOINT))
                .andRespond(withSuccess(
                        "{\"docs\":[]}",
                        MediaType.APPLICATION_JSON));

        final HttpOpenLibraryWorkLookup lookup =
                new HttpOpenLibraryWorkLookup(builder, properties());

        assertThrows(
                PuzzleFactUnavailableException.class,
                () -> lookup.fetchByWorkId("OL481122W"));

        server.verify();
    }

    @Test
    void failsSafelyWhenOpenLibraryReturnsServerError() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server =
                MockRestServiceServer.bindTo(builder).build();

        server.expect(requestTo(ENDPOINT))
                .andRespond(withServerError());

        final HttpOpenLibraryWorkLookup lookup =
                new HttpOpenLibraryWorkLookup(builder, properties());

        assertThrows(
                PuzzleFactUnavailableException.class,
                () -> lookup.fetchByWorkId("OL481122W"));

        server.verify();
    }

    private static CorrelatedArchiveProperties properties() {
        return new CorrelatedArchiveProperties(
                "https://openlibrary.org/works/{workId}.json",
                USER_AGENT,
                Map.of());
    }
}