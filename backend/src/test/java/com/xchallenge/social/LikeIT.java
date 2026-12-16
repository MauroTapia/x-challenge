package com.xchallenge.social;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xchallenge.social.SocialFixtures.Person;
import com.xchallenge.support.IntegrationTest;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

/** US2: like and unlike a tweet. */
@Import(SocialFixtures.class)
class LikeIT extends IntegrationTest {

    private static final String LIKE = "/api/v1/tweets/{id}/like";
    private static final Instant LONG_AGO = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    SocialFixtures social;

    private Person ada;
    private Person grace;
    private UUID tweet;

    @BeforeEach
    void createUsersAndTweet() {
        ada = social.user("soc_ada");
        grace = social.user("soc_grace");
        tweet = social.tweet(grace);
    }

    @AfterEach
    void deleteUsers() {
        social.deleteAll();
    }

    @Test
    void should_like_a_tweet_and_answer_204_without_body() throws Exception {
        expectNoContent(like(ada, tweet));

        assertThat(social.likes(ada, tweet)).isEqualTo(1);
        assertThat(social.likesOf(tweet)).isEqualTo(1);
    }

    @Test
    void should_keep_one_like_with_its_original_date_when_liking_again() throws Exception {
        social.like(ada, tweet, LONG_AGO);

        expectNoContent(like(ada, tweet));
        expectNoContent(like(ada, tweet));

        assertThat(social.likes(ada, tweet)).isEqualTo(1);
        assertThat(social.likedAt(ada, tweet)).isEqualTo(LONG_AGO);
    }

    @Test
    void should_unlike_and_answer_the_same_when_there_is_nothing_to_unlike() throws Exception {
        UUID other = social.tweet(grace);
        social.like(ada, tweet, LONG_AGO);
        social.like(ada, other, LONG_AGO);
        social.like(grace, tweet, LONG_AGO);

        expectNoContent(unlike(ada, tweet));
        expectNoContent(unlike(ada, tweet));

        assertThat(social.likes(ada, tweet)).isZero();
        assertThat(social.likes(ada, other)).as("her other likes stay").isEqualTo(1);
        assertThat(social.likes(grace, tweet)).as("the likes of others stay").isEqualTo(1);
    }

    @Test
    void should_let_the_author_like_their_own_tweet() throws Exception {
        expectNoContent(like(grace, tweet));

        assertThat(social.likes(grace, tweet)).isEqualTo(1);
    }

    @Test
    void should_return_404_and_change_nothing_when_the_tweet_does_not_exist_or_was_deleted() throws Exception {
        UUID deleted = social.deletedTweet(grace);
        social.like(grace, deleted, LONG_AGO);

        for (ResultActions response : List.of(
                like(ada, UUID.randomUUID()),
                unlike(ada, UUID.randomUUID()),
                like(ada, deleted),
                unlike(grace, deleted))) {
            response.andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("Tweet not found"))
                    .andExpect(jsonPath("$.requestId").exists())
                    .andExpect(contract.matches());
        }

        assertThat(social.likes(ada, deleted)).isZero();
        assertThat(social.likes(grace, deleted)).isEqualTo(1);
    }

    @Test
    void should_return_400_when_the_tweet_id_is_not_a_uuid() throws Exception {
        for (ResultActions response : List.of(
                mockMvc.perform(post(LIKE, "not-a-uuid").header(HttpHeaders.AUTHORIZATION, ada.bearer())),
                mockMvc.perform(delete(LIKE, "not-a-uuid").header(HttpHeaders.AUTHORIZATION, ada.bearer())))) {
            response.andExpect(status().isBadRequest()).andExpect(contract.responseMatches());
        }
    }

    @Test
    void should_return_401_and_change_nothing_without_a_session() throws Exception {
        UUID liked = social.tweet(grace);
        social.like(ada, liked, LONG_AGO);

        mockMvc.perform(post(LIKE, tweet)).andExpect(status().isUnauthorized()).andExpect(contract.matches());
        mockMvc.perform(delete(LIKE, liked))
                .andExpect(status().isUnauthorized())
                .andExpect(contract.matches());

        assertThat(social.likesOf(tweet)).isZero();
        assertThat(social.likesOf(liked)).isEqualTo(1);
    }

    @Test
    void should_store_one_like_when_the_same_like_arrives_at_once() throws Exception {
        List<Integer> statuses = Simultaneously.run(
                8, () -> like(ada, tweet).andReturn().getResponse().getStatus());

        assertThat(statuses).hasSize(8).containsOnly(204);
        assertThat(social.likesOf(tweet)).isEqualTo(1);
    }

    private ResultActions like(Person viewer, UUID tweetId) throws Exception {
        return mockMvc.perform(post(LIKE, tweetId).header(HttpHeaders.AUTHORIZATION, viewer.bearer()));
    }

    private ResultActions unlike(Person viewer, UUID tweetId) throws Exception {
        return mockMvc.perform(delete(LIKE, tweetId).header(HttpHeaders.AUTHORIZATION, viewer.bearer()));
    }

    private static void expectNoContent(ResultActions response) throws Exception {
        response.andExpect(status().isNoContent())
                .andExpect(content().string(""))
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(contract.matches());
    }
}
