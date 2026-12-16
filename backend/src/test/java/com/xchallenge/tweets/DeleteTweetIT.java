package com.xchallenge.tweets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

/** US2: DELETE /tweets/{id}. */
@ExtendWith(OutputCaptureExtension.class)
class DeleteTweetIT extends TweetIntegrationTest {

    private static final Instant AT = Instant.parse("2026-12-16T10:00:00Z");

    private UUID ada;
    private UUID grace;
    private UUID tweet;

    @BeforeEach
    void createTweet() {
        ada = given.user("ada");
        grace = given.user("grace");
        tweet = given.tweet(ada, "hola", AT);
    }

    @Test
    void should_hide_the_tweet_and_keep_its_row_when_the_author_deletes_it(CapturedOutput output) throws Exception {
        deleteAs(ada, tweet)
                .andExpect(status().isNoContent())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(content().string(""))
                .andExpect(contract.matches());

        mockMvc.perform(get(TWEET, tweet)).andExpect(status().isNotFound());
        assertThat(given.deletedAt(tweet)).isNotNull();
        assertThat(ownLogLines(output))
                .singleElement()
                .asString()
                .endsWith("tweet deleted tweetId=" + tweet + " userId=" + ada);
    }

    @Test
    void should_return_204_again_and_keep_the_deletion_time_when_the_author_repeats_it() throws Exception {
        deleteAs(ada, tweet).andExpect(status().isNoContent());
        Instant deletedAt = given.deletedAt(tweet);

        deleteAs(ada, tweet)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""))
                .andExpect(contract.matches());

        assertThat(given.deletedAt(tweet)).isEqualTo(deletedAt);
    }

    @Test
    void should_return_403_when_deleting_someone_elses_tweet() throws Exception {
        deleteAs(grace, tweet)
                .andExpect(status().isForbidden())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.requestId").exists())
                .andExpect(contract.matches());

        assertThat(given.deletedAt(tweet)).isNull();
        mockMvc.perform(get(TWEET, tweet)).andExpect(status().isOk());
    }

    @Test
    void should_return_404_when_someone_elses_tweet_is_already_deleted() throws Exception {
        given.markDeleted(tweet, AT);

        deleteAs(grace, tweet)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Tweet not found"))
                .andExpect(contract.matches());
    }

    @Test
    void should_return_404_when_the_tweet_never_existed() throws Exception {
        deleteAs(ada, UUID.randomUUID())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("Tweet not found"))
                .andExpect(contract.matches());
    }

    @Test
    void should_return_400_when_the_id_is_not_a_uuid() throws Exception {
        mockMvc.perform(delete(TWEET, "not-a-uuid").header(HttpHeaders.AUTHORIZATION, given.bearer(ada)))
                .andExpect(status().isBadRequest())
                .andExpect(contract.responseMatches());
    }

    @Test
    void should_return_401_and_keep_the_tweet_without_a_session() throws Exception {
        mockMvc.perform(delete(TWEET, tweet))
                .andExpect(status().isUnauthorized())
                .andExpect(contract.matches());

        assertThat(given.deletedAt(tweet)).isNull();
    }

    private ResultActions deleteAs(UUID user, UUID id) throws Exception {
        return mockMvc.perform(delete(TWEET, id).header(HttpHeaders.AUTHORIZATION, given.bearer(user)));
    }
}
