package com.xchallenge.timeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.xchallenge.auth.infrastructure.security.JwtService;
import com.xchallenge.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** US2: keyset pagination over {@code (created_at, id)} (constitution VI). */
class TimelinePaginationIT extends IntegrationTest {

    private static final Instant NOON = Instant.parse("2026-12-10T12:00:00.123456Z");

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    JwtService jwtService;

    private TimelineFixture data;
    private UUID me;
    private UUID followed;

    @BeforeEach
    void createUsers() {
        data = new TimelineFixture(jdbc, jwtService);
        me = data.user("tp_me");
        followed = data.user("tp_followed");
        data.follow(me, followed);
    }

    @AfterEach
    void deleteUsers() {
        data.clean();
    }

    @Test
    void should_return_every_tweet_once_and_in_order_when_several_share_a_timestamp() throws Exception {
        for (int i = 0; i < 7; i++) {
            data.tweet(i % 2 == 0 ? me : followed, "tweet " + i, NOON.plusSeconds(i / 3)); // groups of three
        }
        List<String> whole = ids(page(null, 50));
        assertThat(whole).hasSize(7);

        List<String> paged = new ArrayList<>();
        String cursor = null;
        int pages = 0;
        do {
            JsonNode page = page(cursor, 2);
            paged.addAll(ids(page));
            cursor = page.get("nextCursor").textValue();
            pages++;
        } while (cursor != null && pages < 10);

        assertThat(paged).isEqualTo(whole);
        assertThat(pages).isEqualTo(4);
    }

    @Test
    void should_not_repeat_or_skip_when_tweets_arrive_between_pages() throws Exception {
        for (int i = 0; i < 4; i++) {
            data.tweet(followed, "tweet " + i, NOON.plusSeconds(i));
        }
        List<String> before = ids(page(null, 50));
        JsonNode first = page(null, 2);

        data.tweet(followed, "new", NOON.plusSeconds(100));
        data.tweet(me, "also new", NOON.plusSeconds(101));
        JsonNode second = page(first.get("nextCursor").textValue(), 2);

        assertThat(ids(first)).isEqualTo(before.subList(0, 2));
        assertThat(ids(second)).isEqualTo(before.subList(2, 4));
        assertThat(second.get("nextCursor").isNull()).isTrue();
    }

    @Test
    void should_return_20_tweets_and_a_cursor_by_default() throws Exception {
        for (int i = 0; i < 21; i++) {
            data.tweet(me, "tweet " + i, NOON.plusSeconds(i));
        }

        JsonNode page = page(null, null);

        assertThat(ids(page)).hasSize(20);
        assertThat(ids(page(page.get("nextCursor").textValue(), null))).hasSize(1);
    }

    @Test
    void should_have_no_next_cursor_when_the_tweets_fill_the_page_exactly() throws Exception {
        data.tweet(me, "one", NOON);
        data.tweet(me, "two", NOON.plusSeconds(1));

        JsonNode page = page(null, 2);

        assertThat(ids(page)).hasSize(2);
        assertThat(page.get("nextCursor").isNull()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "51", "many"})
    void should_return_400_for_an_invalid_limit(String limit) throws Exception {
        mockMvc.perform(request().param("limit", limit))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.requestId").exists())
                .andExpect(contract.responseMatches());
    }

    @ParameterizedTest
    @ValueSource(strings = {"garbage", "not-base64!"})
    void should_return_400_for_a_cursor_that_was_tampered_with(String cursor) throws Exception {
        mockMvc.perform(request().param("cursor", cursor))
                .andExpect(status().isBadRequest())
                .andExpect(contract.responseMatches());
    }

    @Test
    void should_return_400_for_a_cursor_with_an_impossible_date() throws Exception {
        String raw = "31556889864403199|0|" + UUID.randomUUID();
        String cursor = Base64.getUrlEncoder().withoutPadding().encodeToString(raw.getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(request().param("cursor", cursor))
                .andExpect(status().isBadRequest())
                .andExpect(contract.matches());
    }

    private JsonNode page(String cursor, Integer limit) throws Exception {
        MockHttpServletRequestBuilder request = request();
        if (cursor != null) {
            request.param("cursor", cursor);
        }
        if (limit != null) {
            request.param("limit", limit.toString());
        }
        String body = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andReturn()
                .getResponse()
                .getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(body);
    }

    private MockHttpServletRequestBuilder request() {
        return get("/api/v1/timeline").header(HttpHeaders.AUTHORIZATION, data.bearer(me));
    }

    private static List<String> ids(JsonNode page) {
        List<String> ids = new ArrayList<>();
        page.get("items").forEach(tweet -> ids.add(tweet.get("id").asText()));
        return ids;
    }
}
