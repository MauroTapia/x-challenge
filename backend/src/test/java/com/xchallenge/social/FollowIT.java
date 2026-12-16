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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

/** US1: follow and unfollow a user. */
@Import(SocialFixtures.class)
class FollowIT extends IntegrationTest {

    private static final String FOLLOW = "/api/v1/users/{username}/follow";
    private static final Instant LONG_AGO = Instant.parse("2026-01-01T10:00:00Z");

    @Autowired
    SocialFixtures social;

    private Person ada;
    private Person grace;

    @BeforeEach
    void createUsers() {
        ada = social.user("soc_ada");
        grace = social.user("soc_grace");
    }

    @AfterEach
    void deleteUsers() {
        social.deleteAll();
    }

    @Test
    void should_follow_a_user_and_answer_204_without_body() throws Exception {
        expectNoContent(follow(ada, "soc_grace"));

        assertThat(social.follows(ada, grace)).isEqualTo(1);
        assertThat(social.follows(grace, ada)).as("a follow has a direction").isZero();
    }

    @Test
    void should_keep_one_follow_with_its_original_date_when_following_again() throws Exception {
        social.follow(ada, grace, LONG_AGO);

        expectNoContent(follow(ada, "soc_grace"));
        expectNoContent(follow(ada, "soc_grace"));

        assertThat(social.follows(ada, grace)).isEqualTo(1);
        assertThat(social.followedAt(ada, grace)).isEqualTo(LONG_AGO);
    }

    @Test
    void should_unfollow_and_answer_the_same_when_there_is_nothing_to_unfollow() throws Exception {
        social.follow(ada, grace, LONG_AGO);
        social.follow(grace, ada, LONG_AGO);

        expectNoContent(unfollow(ada, "soc_grace"));
        expectNoContent(unfollow(ada, "soc_grace"));

        assertThat(social.follows(ada, grace)).isZero();
        assertThat(social.follows(grace, ada)).as("her own follow stays").isEqualTo(1);
    }

    @Test
    void should_find_the_user_whatever_the_case_of_the_username() throws Exception {
        expectNoContent(follow(ada, "SOC_Grace"));
        assertThat(social.follows(ada, grace)).isEqualTo(1);

        expectNoContent(unfollow(ada, "SOC_Grace"));
        assertThat(social.follows(ada, grace)).isZero();
    }

    @Test
    void should_return_400_when_following_yourself_in_any_case() throws Exception {
        for (String self : List.of("soc_ada", "SOC_ADA")) {
            follow(ada, self)
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("You cannot follow yourself"))
                    .andExpect(jsonPath("$.requestId").exists())
                    .andExpect(contract.matches());
        }

        assertThat(social.followsBy(ada)).isZero();
    }

    @Test
    void should_return_204_when_unfollowing_yourself() throws Exception {
        expectNoContent(unfollow(ada, "soc_ada"));
    }

    @Test
    void should_return_404_when_the_user_does_not_exist() throws Exception {
        for (ResultActions response : List.of(follow(ada, "soc_nobody"), unfollow(ada, "soc_nobody"))) {
            response.andExpect(status().isNotFound())
                    .andExpect(jsonPath("$.detail").value("User not found"))
                    .andExpect(contract.matches());
        }
    }

    @Test
    void should_return_401_and_change_nothing_without_a_session() throws Exception {
        social.follow(ada, grace, LONG_AGO);

        mockMvc.perform(post(FOLLOW, "soc_ada"))
                .andExpect(status().isUnauthorized())
                .andExpect(contract.matches());
        mockMvc.perform(delete(FOLLOW, "soc_grace"))
                .andExpect(status().isUnauthorized())
                .andExpect(contract.matches());

        assertThat(social.follows(ada, grace)).isEqualTo(1);
        assertThat(social.followsBy(grace)).isZero();
    }

    @Test
    void should_store_one_follow_when_the_same_follow_arrives_at_once() throws Exception {
        List<Integer> statuses = Simultaneously.run(
                8, () -> follow(ada, "soc_grace").andReturn().getResponse().getStatus());

        assertThat(statuses).hasSize(8).containsOnly(204);
        assertThat(social.follows(ada, grace)).isEqualTo(1);
    }

    private ResultActions follow(Person viewer, String username) throws Exception {
        return mockMvc.perform(post(FOLLOW, username).header(HttpHeaders.AUTHORIZATION, viewer.bearer()));
    }

    private ResultActions unfollow(Person viewer, String username) throws Exception {
        return mockMvc.perform(delete(FOLLOW, username).header(HttpHeaders.AUTHORIZATION, viewer.bearer()));
    }

    private static void expectNoContent(ResultActions response) throws Exception {
        response.andExpect(status().isNoContent())
                .andExpect(content().string(""))
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(contract.matches());
    }
}
