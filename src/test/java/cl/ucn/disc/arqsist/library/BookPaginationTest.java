/*
 * Copyright (c) 2026. Arquitectura de Sistemas, DISC, UCN, Antofagasta.
 */
package cl.ucn.disc.arqsist.library;

import cl.ucn.disc.arqsist.library.dao.OrmLiteBookDao;
import cl.ucn.disc.arqsist.library.db.Database;
import cl.ucn.disc.arqsist.library.model.Book;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Tests the paginated catalog through the real HTTP route and an in-memory database. */
final class BookPaginationTest {

    /**
     * Checks default and explicit page sizes, ordering, empty pages, and invalid parameters.
     *
     * @throws Exception if setup, an HTTP request, or cleanup fails
     */
    @Test
    void servesOrderedPagesAndRejectsInvalidParameters() throws Exception {
        Database database = new Database("jdbc:sqlite::memory:");
        try (var connection = database.connectionSource();
             var client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()) {
            var dao = new OrmLiteBookDao(connection);
            List<Integer> ids = new ArrayList<>();
            for (int i = 25; i >= 1; i--) {
                Book book = new Book("Book " + i, "Author", "isbn-" + i, 3);
                dao.create(book);
                ids.add(book.getId());
            }

            var app = App.create(database, Clock.systemUTC());
            try {
                app.start("127.0.0.1", 0);
                URI catalog = URI.create("http://127.0.0.1:" + app.port() + "/books");
                ObjectMapper mapper = new ObjectMapper();
                assertPage(mapper.readTree(get(client, catalog, 200)), 1, 20, ids.subList(0, 20));
                assertPage(mapper.readTree(get(client, URI.create(catalog + "?page=2"), 200)),
                        2, 20, ids.subList(20, 25));
                assertPage(mapper.readTree(get(client, URI.create(catalog + "?size=7"), 200)),
                        1, 7, ids.subList(0, 7));
                assertPage(mapper.readTree(get(client, URI.create(catalog + "?page=3&size=20"), 200)),
                        3, 20, List.of());
                assertPage(mapper.readTree(get(client, URI.create(catalog + "?page=2147483647&size=100"), 200)),
                        Integer.MAX_VALUE, 100, List.of());

                for (String query : List.of("page=0", "page=abc", "size=0", "size=101", "size=abc")) {
                    JsonNode error = mapper.readTree(get(client, URI.create(catalog + "?" + query), 400));
                    assertTrue(error.path("error").isTextual(), query);
                }
            } finally {
                app.stop();
            }
        }
    }

    /**
     * Requests a catalog URL and verifies its status code.
     *
     * @param client the HTTP client
     * @param url the requested URL
     * @param status the expected status code
     * @return the response body
     * @throws Exception if the request fails
     */
    private static String get(HttpClient client, URI url, int status) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(url).timeout(Duration.ofSeconds(10)).build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(status, response.statusCode(), () -> url + " returned " + response.body());
        return response.body();
    }

    /**
     * Checks the page metadata and the exact order of its book IDs.
     *
     * @param body the JSON page
     * @param page the expected one-based page number
     * @param size the requested page size
     * @param expectedIds the expected IDs in ascending order
     */
    private static void assertPage(JsonNode body, int page, int size, List<Integer> expectedIds) {
        assertEquals(page, body.path("page").asInt());
        assertEquals(size, body.path("size").asInt());
        assertEquals(25, body.path("total").asLong());
        JsonNode items = body.path("items");
        assertTrue(items.isArray());
        List<Integer> ids = new ArrayList<>();
        items.forEach(item -> ids.add(item.path("id").asInt()));
        assertEquals(expectedIds, ids);
    }
}
