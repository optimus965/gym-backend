package com.gymdesk.integration;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gymdesk.support.AbstractPostgresTest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ActiveProfiles;

/**
 * Proves the pessimistic member-row lock in
 * {@link com.gymdesk.memberships.application.MembershipService#renew} serialises
 * concurrent renewals so their terms chain instead of overlapping (CLAUDE.md §8, §12).
 *
 * <p>Without the {@code SELECT ... FOR UPDATE} lock, two renewals racing from the same
 * starting history would each compute their start from the <em>same</em> current expiry
 * and produce two overlapping terms (duplicated paid days). With the lock the second
 * renewal blocks until the first commits, then reads the first's new term and starts
 * after it — yielding contiguous, non-overlapping terms.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("test")
class ConcurrentRenewalTest extends AbstractPostgresTest {

    @Autowired
    TestRestTemplate rest;

    @Autowired
    ObjectMapper mapper;

    @Test
    @DisplayName("two concurrent renewals produce three contiguous, non-overlapping terms")
    void concurrentRenewalsChainWithoutOverlap() throws Exception {
        String owner = login("owner@demo.gymdesk");
        LocalDate today = LocalDate.now(java.time.ZoneId.of("Asia/Kolkata"));

        // A fresh member with a single current term (expiry = today + 29).
        String memberId = body(post("/orgs/org.iron/members", owner,
                "{\"branchId\":\"branch.iron.central\",\"name\":\"Race Subject\",\"phone\":\"+91 90000 22222\"}"))
                .get("id").asText();
        ResponseEntity<String> first = post("/members/" + memberId + "/memberships", owner,
                "{\"planId\":\"plan.iron.monthly\",\"startDate\":\"" + today + "\"}");
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        // Fire two renewals as simultaneously as the harness allows.
        String renewBody = "{\"planId\":\"plan.iron.monthly\",\"renewalDate\":\"" + today + "\"}";
        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<ResponseEntity<String>>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(pool.submit(() -> {
                start.await();
                return post("/members/" + memberId + "/memberships/renew", owner, renewBody);
            }));
        }
        start.countDown();
        for (Future<ResponseEntity<String>> f : futures) {
            assertThat(f.get(30, TimeUnit.SECONDS).getStatusCode()).isEqualTo(HttpStatus.CREATED);
        }
        pool.shutdown();

        // History must be exactly three terms, each starting the day after the previous expiry.
        JsonNode history = body(get("/members/" + memberId + "/memberships", owner));
        assertThat(history.size()).isEqualTo(3);

        record Term(LocalDate start, LocalDate expiry) {}
        List<Term> terms = new ArrayList<>();
        history.forEach(n -> terms.add(new Term(
                LocalDate.parse(n.get("startDate").asText()),
                LocalDate.parse(n.get("expiryDate").asText()))));
        terms.sort(Comparator.comparing(Term::start));

        for (int i = 1; i < terms.size(); i++) {
            // next term starts the day after the previous one expires: contiguous, no overlap
            assertThat(terms.get(i).start())
                    .as("term %d starts the day after term %d expires", i, i - 1)
                    .isEqualTo(terms.get(i - 1).expiry().plusDays(1));
        }
    }

    // --- helpers -----------------------------------------------------------

    private String login(String email) throws Exception {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        ResponseEntity<String> res = rest.postForEntity("/auth/login",
                new HttpEntity<>("{\"email\":\"" + email + "\",\"password\":\"any\"}", h), String.class);
        return mapper.readTree(res.getBody()).get("token").asText();
    }

    private ResponseEntity<String> get(String url, String token) {
        return rest.exchange(url, HttpMethod.GET, auth(token, null), String.class);
    }

    private ResponseEntity<String> post(String url, String token, String bodyJson) {
        return rest.exchange(url, HttpMethod.POST, auth(token, bodyJson), String.class);
    }

    private HttpEntity<String> auth(String token, String bodyJson) {
        HttpHeaders h = new HttpHeaders();
        h.setContentType(MediaType.APPLICATION_JSON);
        h.setBearerAuth(token);
        return new HttpEntity<>(bodyJson, h);
    }

    private JsonNode body(ResponseEntity<String> res) throws Exception {
        return mapper.readTree(res.getBody());
    }
}
