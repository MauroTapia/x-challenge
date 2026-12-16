package com.xchallenge.tweets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import com.fasterxml.jackson.databind.JsonNode;
import com.xchallenge.shared.pagination.Cursor;
import com.xchallenge.shared.pagination.CursorCodec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** US3: GET /users/{username}/tweets. */
@ExtendWith(OutputCaptureExtension.class)
class UserTweetsIT extends TweetIntegrationTest {

    private static final String USER_TWEETS = "/api/v1/users/{username}/tweets";
    private static final Instant AT = Instant.parse("2026-12-16T10:00:00.123456Z");

    private UUID ada;

    @BeforeEach
    void createAuthor() {
        ada = given.user("Ada_L");
    }

    @Test
    void should_page_through_the_tweets_newest_first() throws Exception {
        List<UUID> oldestFirst = tweets(5);

        JsonNode first = page(2, null);
        JsonNode second = page(2, next(first));
        JsonNode third = page(2, next(second));

        assertThat(ids(first)).containsExactly(oldestFirst.get(4), oldestFirst.get(3));
        assertThat(ids(second)).containsExactly(oldestFirst.get(2), oldestFirst.get(1));
        assertThat(ids(third)).containsExactly(oldestFirst.get(0));
        assertThat(third.get("nextCursor").isNull()).isTrue();
    }

    @Test
    void should_have_no_next_cursor_when_the_last_page_is_full() throws Exception {
        tweets(2);

        assertThat(page(2, null).get("nextCursor").isNull()).isTrue();
    }

    @Test
    void should_not_repeat_or_skip_tweets_when_some_are_created_or_deleted_between_pages() throws Exception {
        List<UUID> oldestFirst = tweets(6);
        JsonNode first = page(2, null);
        given.tweet(ada, "newer", AT.plusSeconds(1000));
        given.markDeleted(oldestFirst.get(4), AT); // the row the cursor points to
        given.markDeleted(oldestFirst.get(2), AT); // one still unread

        List<UUID> rest = readAll(2, next(first));

        assertThat(ids(first)).containsExactly(oldestFirst.get(5), oldestFirst.get(4));
        assertThat(rest).containsExactly(oldestFirst.get(3), oldestFirst.get(1), oldestFirst.get(0));
    }

    @Test
    void should_show_each_tweet_once_when_they_share_the_same_instant() throws Exception {
        List<UUID> created = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            created.add(given.tweet(ada, "same instant", AT));
        }

        assertThat(readAll(2, null)).hasSize(7).containsExactlyInAnyOrderElementsOf(created);
    }

    @Test
    void should_leave_out_deleted_tweets_and_those_of_other_users() throws Exception {
        UUID visible = given.tweet(ada, "visible", AT);
        given.markDeleted(given.tweet(ada, "deleted", AT), AT);
        given.tweet(given.user("grace"), "not mine", AT);

        assertThat(readAll(20, null)).containsExactly(visible);
    }

    @Test
    void should_show_likes_as_the_viewer_sees_them() throws Exception {
        UUID grace = given.user("grace");
        List<UUID> oldestFirst = tweets(2);
        given.like(grace, oldestFirst.get(0));
        given.like(ada, oldestFirst.get(0));

        mockMvc.perform(list("Ada_L").header(HttpHeaders.AUTHORIZATION, given.bearer(grace)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].likeCount").value(0))
                .andExpect(jsonPath("$.items[0].likedByMe").value(false))
                .andExpect(jsonPath("$.items[1].likeCount").value(2))
                .andExpect(jsonPath("$.items[1].likedByMe").value(true))
                .andExpect(contract.matches());
        mockMvc.perform(list("Ada_L"))
                .andExpect(jsonPath("$.items[1].likeCount").value(2))
                .andExpect(jsonPath("$.items[1].likedByMe").value(false))
                .andExpect(contract.matches());
    }

    @Test
    void should_find_the_user_whatever_the_case_of_the_username() throws Exception {
        tweets(1);

        for (int call = 0; call < 2; call++) { // idempotent (XII.5)
            mockMvc.perform(list("aDA_l"))
                    .andExpect(status().isOk())
                    .andExpect(header().exists("X-Request-Id"))
                    .andExpect(jsonPath("$.items", hasSize(1)))
                    .andExpect(jsonPath("$.items[0].author.username").value("Ada_L"))
                    .andExpect(contract.matches());
        }
    }

    @Test
    void should_return_an_empty_page_when_the_user_has_no_tweets() throws Exception {
        mockMvc.perform(list("Ada_L"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", hasSize(0)))
                .andExpect(jsonPath("$.nextCursor", nullValue()))
                .andExpect(contract.matches());
    }

    @Test
    void should_return_404_when_the_user_does_not_exist() throws Exception {
        mockMvc.perform(list("nobody"))
                .andExpect(status().isNotFound())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.detail").value("User not found"))
                .andExpect(contract.matches());
    }

    @Test
    void should_return_20_tweets_by_default_and_up_to_50() throws Exception {
        tweets(51);

        mockMvc.perform(list("Ada_L"))
                .andExpect(jsonPath("$.items", hasSize(20)))
                .andExpect(contract.matches());
        assertThat(ids(page(50, null))).hasSize(50);
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "51", "-1", "ten"})
    void should_return_400_when_the_limit_is_invalid(String limit) throws Exception {
        mockMvc.perform(list("Ada_L").param("limit", limit))
                .andExpect(status().isBadRequest())
                .andExpect(contract.responseMatches());
    }

    @Test
    void should_return_400_when_the_cursor_is_invalid() throws Exception {
        String impossibleDate = Base64.getUrlEncoder()
                .withoutPadding()
                .encodeToString(("31556889864403199|0|" + UUID.randomUUID()).getBytes(StandardCharsets.UTF_8));

        for (String cursor : List.of("tampered", impossibleDate)) {
            mockMvc.perform(list("Ada_L").param("cursor", cursor))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Invalid cursor"))
                    .andExpect(contract.matches());
        }
    }

    @Test
    void should_accept_the_latest_cursor_the_codec_allows() throws Exception {
        String cursor = CursorCodec.encode(new Cursor(Instant.parse("9999-12-31T23:59:59.999999Z"), UUID.randomUUID()));

        mockMvc.perform(list("Ada_L").param("cursor", cursor)).andExpect(status().isOk());
    }

    @Test
    void should_return_401_when_the_bearer_is_invalid() throws Exception {
        mockMvc.perform(list("Ada_L").header(HttpHeaders.AUTHORIZATION, "Bearer garbage"))
                .andExpect(status().isUnauthorized())
                .andExpect(contract.matches());
    }

    @Test
    void should_read_a_page_with_one_query_whatever_its_size(CapturedOutput output) throws Exception {
        tweets(10);
        Logger sql = (Logger) LoggerFactory.getLogger(JdbcTemplate.class);
        Level before = sql.getLevel();
        sql.setLevel(Level.DEBUG);
        try {
            page(10, null);
        } finally {
            sql.setLevel(before);
        }

        assertThat(output.getOut().split("Executing prepared SQL statement", -1))
                .as("one statement: text before it and text after it")
                .hasSize(2);
    }

    /** {@code count} tweets of ada, one per second, oldest first. */
    private List<UUID> tweets(int count) {
        List<UUID> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            ids.add(given.tweet(ada, "tweet " + i, AT.plusSeconds(i)));
        }
        return ids;
    }

    private static MockHttpServletRequestBuilder list(String username) {
        return get(USER_TWEETS, username);
    }

    private JsonNode page(int limit, String cursor) throws Exception {
        MockHttpServletRequestBuilder request = list("Ada_L").param("limit", String.valueOf(limit));
        if (cursor != null) {
            request.param("cursor", cursor);
        }
        return objectMapper.readTree(mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andReturn()
                .getResponse()
                .getContentAsString());
    }

    private List<UUID> readAll(int limit, String cursor) throws Exception {
        List<UUID> all = new ArrayList<>();
        String next = cursor;
        do {
            JsonNode page = page(limit, next);
            all.addAll(ids(page));
            next = next(page);
        } while (next != null);
        return all;
    }

    private static String next(JsonNode page) {
        return page.get("nextCursor").isNull() ? null : page.get("nextCursor").asText();
    }

    private static List<UUID> ids(JsonNode page) {
        List<UUID> ids = new ArrayList<>();
        page.get("items").forEach(item -> ids.add(UUID.fromString(item.get("id").asText())));
        return ids;
    }
}
