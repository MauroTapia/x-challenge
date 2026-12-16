package com.xchallenge.tweets;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;

/** US1: GET /tweets/{id}. */
class GetTweetIT extends TweetIntegrationTest {

    private static final Instant AT = Instant.parse("2026-12-16T10:00:00.123456Z");

    private UUID ada;
    private UUID tweet;

    @BeforeEach
    void createTweet() {
        ada = given.user("ada");
        tweet = given.tweet(ada, "hola", AT);
    }

    @Test
    void should_show_the_like_count_to_everyone_and_liked_by_me_only_to_who_liked_it() throws Exception {
        UUID grace = given.user("grace");
        UUID linus = given.user("linus");
        given.like(grace, tweet);
        given.like(linus, tweet);
        given.like(ada, given.tweet(ada, "another", AT));

        mockMvc.perform(get(TWEET, tweet))
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.id").value(tweet.toString()))
                .andExpect(jsonPath("$.author.username").value("ada"))
                .andExpect(jsonPath("$.createdAt").value(AT.toString()))
                .andExpect(jsonPath("$.likeCount").value(2))
                .andExpect(jsonPath("$.likedByMe").value(false))
                .andExpect(contract.matches());
        for (int call = 0; call < 2; call++) { // idempotent (XII.5)
            mockMvc.perform(get(TWEET, tweet).header(HttpHeaders.AUTHORIZATION, given.bearer(grace)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.likeCount").value(2))
                    .andExpect(jsonPath("$.likedByMe").value(true))
                    .andExpect(contract.matches());
        }
        mockMvc.perform(get(TWEET, tweet).header(HttpHeaders.AUTHORIZATION, given.bearer(ada)))
                .andExpect(jsonPath("$.likeCount").value(2))
                .andExpect(jsonPath("$.likedByMe").value(false));
    }

    @Test
    void should_return_404_when_the_tweet_does_not_exist() throws Exception {
        mockMvc.perform(get(TWEET, UUID.randomUUID()))
                .andExpect(status().isNotFound())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.detail").value("Tweet not found"))
                .andExpect(contract.matches());
    }

    @Test
    void should_return_404_when_the_tweet_is_deleted_even_to_its_author() throws Exception {
        given.markDeleted(tweet, AT);

        mockMvc.perform(get(TWEET, tweet).header(HttpHeaders.AUTHORIZATION, given.bearer(ada)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Tweet not found"))
                .andExpect(contract.matches());
    }

    @Test
    void should_return_400_when_the_id_is_not_a_uuid() throws Exception {
        mockMvc.perform(get(TWEET, "not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andExpect(contract.responseMatches());
    }

    @Test
    void should_return_401_when_the_bearer_is_invalid() throws Exception {
        mockMvc.perform(get(TWEET, tweet).header(HttpHeaders.AUTHORIZATION, "Bearer garbage"))
                .andExpect(status().isUnauthorized())
                .andExpect(contract.matches());
    }
}
