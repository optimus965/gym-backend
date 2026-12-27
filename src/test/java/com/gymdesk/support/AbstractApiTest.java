package com.gymdesk.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

/**
 * Base for HTTP-level integration tests: a real PostgreSQL (via {@link AbstractPostgresTest})
 * and a {@link TestRestTemplate} bound to a random port, plus the small set of request
 * helpers the new Phase 2/3 suites share (login, verbs, body/code extraction).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
public abstract class AbstractApiTest extends AbstractPostgresTest {

    @Autowired
    protected TestRestTemplate rest;

    @Autowired
    protected ObjectMapper mapper;

    /** Logs a known demo account in (demo accepts any non-blank password) and returns its JWT. */
    protected String login(String email) throws Exception {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> res = rest.postForEntity("/auth/login",
                new HttpEntity<>("{\"email\":\"" + email + "\",\"password\":\"any\"}", h), String.class);
        return mapper.readTree(res.getBody()).get("token").asText();
    }

    protected ResponseEntity<String> get(String url, String token) {
        return rest.exchange(url, HttpMethod.GET, entity(token, null), String.class);
    }

    protected ResponseEntity<String> post(String url, String token, String body, String... extraHeaders) {
        return rest.exchange(url, HttpMethod.POST, entity(token, body, extraHeaders), String.class);
    }

    protected ResponseEntity<String> put(String url, String token, String body) {
        return rest.exchange(url, HttpMethod.PUT, entity(token, body), String.class);
    }

    protected ResponseEntity<String> delete(String url, String token) {
        return rest.exchange(url, HttpMethod.DELETE, entity(token, null), String.class);
    }

    /** A request with no Authorization header (for 401 assertions). */
    protected ResponseEntity<String> anonymous(HttpMethod method, String url, String body) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        return rest.exchange(url, method, new HttpEntity<>(body, h), String.class);
    }

    protected HttpEntity<String> entity(String token, String body, String... extraHeaders) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            h.setBearerAuth(token);
        }
        for (int i = 0; i + 1 < extraHeaders.length; i += 2) {
            h.add(extraHeaders[i], extraHeaders[i + 1]);
        }
        return new HttpEntity<>(body, h);
    }

    protected JsonNode body(ResponseEntity<String> res) throws Exception {
        return mapper.readTree(res.getBody());
    }

    /** The stable machine-readable error {@code code}, or null if the body has none. */
    protected String code(ResponseEntity<String> res) throws Exception {
        JsonNode node = mapper.readTree(res.getBody());
        return node.has("code") ? node.get("code").asText() : null;
    }
}
