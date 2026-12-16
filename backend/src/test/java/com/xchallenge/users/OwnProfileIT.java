package com.xchallenge.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.xchallenge.users.domain.User;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.ResultActions;

/** US2: GET and PATCH /users/me. */
class OwnProfileIT extends UsersIntegrationTest {

    private static final String ME = "/api/v1/users/me";

    private User ada;
    private User grace;

    @BeforeEach
    void createUsers() {
        ada = user("Ada_L", "Ada Lovelace");
        grace = user("grace", "Grace Hopper");
    }

    @Test
    void should_show_my_profile_with_the_same_data_as_the_public_one() throws Exception {
        follow(grace, ada);
        follow(ada, grace);
        tweet(ada);

        String mine = getMe(bearer(ada))
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.id").value(ada.getId().toString()))
                .andExpect(jsonPath("$.followersCount").value(1))
                .andExpect(jsonPath("$.followingCount").value(1))
                .andExpect(jsonPath("$.tweetsCount").value(1))
                .andExpect(jsonPath("$.followedByMe").value(false))
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(publicProfile("Ada_L")).isEqualTo(mine);
        getMe(bearer(ada)).andExpect(status().isOk());
        assertThat(getMe(bearer(ada)).andReturn().getResponse().getContentAsString())
                .isEqualTo(mine);
    }

    @Test
    void should_change_only_the_bio_when_only_the_bio_is_sent() throws Exception {
        patchMe(bearer(ada), "{\"bio\":\"First programmer\"}")
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.bio").value("First programmer"))
                .andExpect(jsonPath("$.displayName").value("Ada Lovelace"));
    }

    @Test
    void should_change_only_the_name_when_only_the_name_is_sent() throws Exception {
        patchMe(bearer(ada), "{\"bio\":\"First programmer\"}").andExpect(status().isOk());

        patchMe(bearer(ada), "{\"displayName\":\"  Countess \"}")
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andExpect(jsonPath("$.displayName").value("Countess"))
                .andExpect(jsonPath("$.bio").value("First programmer"));
    }

    @Test
    void should_change_both_and_show_it_to_everybody_with_the_same_result_twice() throws Exception {
        String edit = "{\"displayName\":\"Countess 🦀\",\"bio\":\"Math\\nand poetry\"}";

        String first = patchMe(bearer(ada), edit)
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andExpect(jsonPath("$.displayName").value("Countess 🦀"))
                .andExpect(jsonPath("$.bio").value("Math\nand poetry"))
                .andReturn()
                .getResponse()
                .getContentAsString();
        String second = patchMe(bearer(ada), edit)
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();

        assertThat(second).isEqualTo(first);
        assertThat(publicProfile("Ada_L")).isEqualTo(first);
    }

    @Test
    void should_clear_the_bio_with_an_empty_one() throws Exception {
        patchMe(bearer(ada), "{\"bio\":\"First programmer\"}").andExpect(status().isOk());

        patchMe(bearer(ada), "{\"bio\":\"\"}")
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andExpect(jsonPath("$.bio").value(""));
    }

    @ParameterizedTest
    @CsvSource(
            delimiter = ';',
            value = {
                "displayName; {\"displayName\":\"   \",\"bio\":\"changed\"}",
                "displayName; {\"displayName\":\"123456789012345678901234567890123456789012345678901\"}",
                "bio; {\"displayName\":\"changed\",\"bio\":\"nul \\u0000\"}",
            })
    void should_reject_an_invalid_field_naming_it_and_change_nothing(String field, String body) throws Exception {
        String before = publicProfile("Ada_L");

        patchMe(bearer(ada), body)
                .andExpect(status().isBadRequest())
                .andExpect(contract.responseMatches())
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value(field));

        assertThat(publicProfile("Ada_L")).isEqualTo(before);
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"bio\":null}", "{\"email\":\"new@example.com\"}", "", "[]", "{\"bio\":"})
    void should_reject_a_body_without_a_field_to_change(String body) throws Exception {
        patchMe(bearer(ada), body).andExpect(status().isBadRequest()).andExpect(contract.responseMatches());
    }

    // There is no 403 here: the edited account is always the one of the token (D10)
    @Test
    void should_never_change_another_user_even_if_the_body_names_one() throws Exception {
        String before = publicProfile("grace");

        patchMe(
                        bearer(ada),
                        "{\"id\":\"" + grace.getId()
                                + "\",\"username\":\"grace\",\"email\":\"x@example.com\",\"bio\":\"mine\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.username").value("Ada_L"))
                .andExpect(jsonPath("$.bio").value("mine"));

        assertThat(publicProfile("grace")).isEqualTo(before);
        User stored = users.findById(ada.getId()).orElseThrow();
        assertThat(stored.getEmail()).isEqualTo(ada.getEmail());
        assertThat(stored.getPasswordHash()).isEqualTo(ada.getPasswordHash());
    }

    @Test
    void should_return_401_without_a_session() throws Exception {
        mockMvc.perform(get(ME)).andExpect(status().isUnauthorized()).andExpect(contract.matches());
        mockMvc.perform(patch(ME).contentType(MediaType.APPLICATION_JSON).content("{\"bio\":\"x\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(contract.matches());
    }

    @Test
    void should_return_401_when_the_account_no_longer_exists() throws Exception {
        String ghost = bearer(UUID.randomUUID());

        getMe(ghost).andExpect(status().isUnauthorized()).andExpect(contract.matches());
        patchMe(ghost, "{\"bio\":\"x\"}").andExpect(status().isUnauthorized()).andExpect(contract.matches());
    }

    private ResultActions getMe(String bearer) throws Exception {
        return mockMvc.perform(get(ME).header(HttpHeaders.AUTHORIZATION, bearer));
    }

    private ResultActions patchMe(String bearer, String body) throws Exception {
        return mockMvc.perform(patch(ME)
                .header(HttpHeaders.AUTHORIZATION, bearer)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body));
    }

    private String publicProfile(String username) throws Exception {
        return mockMvc.perform(get("/api/v1/users/{username}", username))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
    }
}
