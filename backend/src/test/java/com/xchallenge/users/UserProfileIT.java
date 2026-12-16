package com.xchallenge.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xchallenge.users.domain.User;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;

/** US1: GET /users/{username}. */
class UserProfileIT extends UsersIntegrationTest {

    private static final String PROFILE = "/api/v1/users/{username}";

    private User ada;
    private User grace;
    private User linus;

    @BeforeEach
    void createUsers() {
        ada = user("Ada_L", "Ada Lovelace");
        grace = user("grace", "Grace Hopper");
        linus = user("linus", "Linus");
    }

    @Test
    void should_show_a_profile_with_its_counts_to_a_visitor() throws Exception {
        follow(grace, ada);
        follow(linus, ada);
        follow(ada, grace);
        tweet(ada);
        tweet(ada);
        tweet(ada);
        tweet(grace);

        mockMvc.perform(get(PROFILE, "Ada_L"))
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.id").value(ada.getId().toString()))
                .andExpect(jsonPath("$.username").value("Ada_L"))
                .andExpect(jsonPath("$.displayName").value("Ada Lovelace"))
                .andExpect(jsonPath("$.bio").value(""))
                .andExpect(jsonPath("$.createdAt").value(JOINED.toString()))
                .andExpect(jsonPath("$.followersCount").value(2))
                .andExpect(jsonPath("$.followingCount").value(1))
                .andExpect(jsonPath("$.tweetsCount").value(3))
                .andExpect(jsonPath("$.followedByMe").value(false))
                .andExpect(jsonPath("$.length()").value(9)); // nothing else: no email, no password hash
    }

    @Test
    void should_say_followed_by_me_when_the_viewer_follows_the_user() throws Exception {
        follow(grace, ada);

        mockMvc.perform(get(PROFILE, "Ada_L").header(HttpHeaders.AUTHORIZATION, bearer(grace)))
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andExpect(jsonPath("$.followedByMe").value(true));
    }

    @Test
    void should_not_say_followed_by_me_when_only_the_user_follows_the_viewer() throws Exception {
        follow(ada, grace);
        follow(linus, ada);

        mockMvc.perform(get(PROFILE, "Ada_L").header(HttpHeaders.AUTHORIZATION, bearer(grace)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.followersCount").value(1))
                .andExpect(jsonPath("$.followedByMe").value(false));
    }

    @Test
    void should_not_count_deleted_tweets() throws Exception {
        tweet(ada);
        tweet(ada);
        UUID deleted = tweet(ada);
        jdbc.update("update tweets set deleted_at = now() where id = ?", deleted);

        mockMvc.perform(get(PROFILE, "Ada_L"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tweetsCount").value(2));
    }

    @Test
    void should_find_the_profile_whatever_the_case_and_show_the_username_as_typed() throws Exception {
        mockMvc.perform(get(PROFILE, "aDA_l"))
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andExpect(jsonPath("$.username").value("Ada_L"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"nobody", "x", "AdaXL", "not a username", "a_username_longer_than_fifteen", "ada$l"})
    void should_return_404_for_an_unknown_or_impossible_username(String username) throws Exception {
        mockMvc.perform(get(PROFILE, username))
                .andExpect(status().isNotFound())
                .andExpect(contract.responseMatches())
                .andExpect(jsonPath("$.detail").value("User not found"));
    }

    @Test
    void should_return_401_for_an_invalid_credential() throws Exception {
        mockMvc.perform(get(PROFILE, "Ada_L").header(HttpHeaders.AUTHORIZATION, "Bearer expired"))
                .andExpect(status().isUnauthorized())
                .andExpect(contract.matches());
    }

    @Test
    void should_answer_the_same_when_asked_twice() throws Exception {
        String first = body();

        assertThat(body()).isEqualTo(first);
    }

    @Test
    void should_resolve_the_location_returned_by_register() throws Exception {
        String location = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                        {"email":"new@users-it.test","password":"correct horse","username":"New_User","displayName":"New"}"""))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getHeader(HttpHeaders.LOCATION);

        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andExpect(jsonPath("$.username").value("New_User"));
    }

    private String body() throws Exception {
        return mockMvc.perform(get(PROFILE, "Ada_L"))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }
}
