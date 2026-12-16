package com.xchallenge.timeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xchallenge.auth.infrastructure.security.JwtService;
import com.xchallenge.support.IntegrationTest;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.ResultActions;

/** US1: the home timeline has my tweets and those of the people I follow, newest first. */
class TimelineIT extends IntegrationTest {

    private static final String TIMELINE = "/api/v1/timeline";
    private static final Instant NOON = Instant.parse("2026-12-10T12:00:00Z");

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
        me = data.user("tl_me");
        followed = data.user("tl_followed");
        data.follow(me, followed);
    }

    @AfterEach
    void deleteUsers() {
        data.clean();
    }

    @Test
    void should_show_my_tweets_and_those_of_who_i_follow_newest_first() throws Exception {
        UUID stranger = data.user("tl_stranger");
        data.tweet(me, "mine, oldest", NOON);
        data.tweet(followed, "followed, middle", NOON.plusSeconds(60));
        data.tweet(stranger, "stranger", NOON.plusSeconds(90));
        data.tweet(me, "mine, newest", NOON.plusSeconds(120));

        timeline(me)
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.items[*].content", contains("mine, newest", "followed, middle", "mine, oldest")))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()))
                .andExpect(contract.matches());
    }

    @Test
    void should_describe_each_tweet_with_its_author_and_time() throws Exception {
        UUID tweet = data.tweet(followed, "hola ñandú 🐦", Instant.parse("2026-12-10T12:00:00.123456Z"));

        timeline(me)
                .andExpect(jsonPath("$.items[0].id").value(tweet.toString()))
                .andExpect(jsonPath("$.items[0].content").value("hola ñandú 🐦"))
                .andExpect(jsonPath("$.items[0].createdAt").value("2026-12-10T12:00:00.123456Z"))
                .andExpect(jsonPath("$.items[0].author.id").value(followed.toString()))
                .andExpect(jsonPath("$.items[0].author.username").value("tl_followed"))
                .andExpect(jsonPath("$.items[0].author.displayName").value("Name of tl_followed"))
                .andExpect(contract.matches());
    }

    @Test
    void should_not_show_the_tweets_of_a_follower_i_do_not_follow() throws Exception {
        UUID fan = data.user("tl_fan");
        data.follow(fan, me);
        data.tweet(fan, "from a fan", NOON);

        timeline(me).andExpect(jsonPath("$.items", empty()));
    }

    @Test
    void should_not_show_deleted_tweets() throws Exception {
        data.tweet(followed, "kept", NOON);
        data.delete(data.tweet(followed, "deleted", NOON.plusSeconds(1)));
        data.delete(data.tweet(me, "mine, deleted", NOON.plusSeconds(2)));

        timeline(me).andExpect(jsonPath("$.items[*].content", contains("kept")));
    }

    @Test
    void should_count_likes_and_tell_which_are_mine() throws Exception {
        UUID other = data.user("tl_other");
        UUID likedByBoth = data.tweet(followed, "liked by both", NOON.plusSeconds(2));
        UUID likedByOther = data.tweet(me, "liked by other", NOON.plusSeconds(1));
        data.tweet(me, "liked by nobody", NOON);
        data.like(me, likedByBoth);
        data.like(other, likedByBoth);
        data.like(other, likedByOther);

        timeline(me)
                .andExpect(jsonPath("$.items[*].likeCount", contains(2, 1, 0)))
                .andExpect(jsonPath("$.items[*].likedByMe", contains(true, false, false)))
                .andExpect(contract.matches());
    }

    @Test
    void should_be_empty_for_a_user_without_tweets_who_follows_nobody() throws Exception {
        data.tweet(followed, "not for a newcomer", NOON);

        timeline(data.user("tl_newcomer"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", empty()))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()))
                .andExpect(contract.matches());
    }

    @Test
    void should_drop_the_tweets_of_someone_i_stop_following() throws Exception {
        data.tweet(followed, "followed", NOON);
        timeline(me).andExpect(jsonPath("$.items[*].content", contains("followed")));

        data.unfollow(me, followed);

        timeline(me).andExpect(jsonPath("$.items", empty()));
    }

    @Test
    void should_be_empty_when_the_user_of_the_token_no_longer_exists() throws Exception {
        data.tweet(followed, "followed", NOON);

        timeline(UUID.randomUUID())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items", empty()))
                .andExpect(contract.matches());
    }

    @Test
    void should_return_the_same_when_read_twice() throws Exception {
        data.tweet(followed, "followed", NOON);
        data.tweet(me, "mine", NOON);

        String first = timeline(me).andReturn().getResponse().getContentAsString();
        String second = timeline(me).andReturn().getResponse().getContentAsString();

        assertThat(second).contains("followed", "mine").isEqualTo(first);
    }

    @Test
    void should_return_401_without_a_session() throws Exception {
        mockMvc.perform(get(TIMELINE)).andExpect(status().isUnauthorized()).andExpect(contract.matches());
    }

    private ResultActions timeline(UUID reader) throws Exception {
        return mockMvc.perform(get(TIMELINE).header(HttpHeaders.AUTHORIZATION, data.bearer(reader)));
    }
}
