package com.xchallenge.users;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.xchallenge.shared.pagination.Cursor;
import com.xchallenge.shared.pagination.CursorCodec;
import com.xchallenge.users.domain.User;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.ResultActions;

/** US3: GET /users?q=. */
class UserSearchIT extends UsersIntegrationTest {

    private static final String USERS = "/api/v1/users";

    @Test
    void should_find_users_by_username_or_display_name_ignoring_case() throws Exception {
        User ada = user("ada_l", "Countess");
        User grace = user("grace", "Grace Adams", JOINED.plusSeconds(1));
        user("linus", "Linus", JOINED.plusSeconds(2));

        search("ADA")
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.items[*].username").value(contains("grace", "ada_l")))
                .andExpect(jsonPath("$.items[0].id").value(grace.getId().toString()))
                .andExpect(jsonPath("$.items[0].displayName").value("Grace Adams"))
                .andExpect(jsonPath("$.items[0].length()").value(3)) // no email, no password hash
                .andExpect(jsonPath("$.items[1].id").value(ada.getId().toString()))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));
    }

    @Test
    void should_return_an_empty_page_without_matches() throws Exception {
        user("ada", "Ada");

        search("zzz")
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andExpect(jsonPath("$.items").value(empty()))
                .andExpect(jsonPath("$.nextCursor").value(nullValue()));
    }

    @Test
    void should_never_match_by_email() throws Exception {
        user("ada", "Ada"); // ada@users-it.test

        search("users-it")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items").value(empty()));
    }

    @Test
    void should_walk_all_the_pages_newest_first_without_repeating_or_skipping() throws Exception {
        for (int i = 1; i <= 5; i++) {
            user("fan" + i, "Fan", JOINED.plusSeconds(i));
        }

        JsonNode first = page("fan", null);
        JsonNode second = page("fan", first.get("nextCursor").asText());
        JsonNode third = page("fan", second.get("nextCursor").asText());

        assertThat(usernames(first)).containsExactly("fan5", "fan4");
        assertThat(usernames(second)).containsExactly("fan3", "fan2");
        assertThat(usernames(third)).containsExactly("fan1");
        assertThat(third.get("nextCursor").isNull()).isTrue();
        assertThat(page("fan", first.get("nextCursor").asText())).isEqualTo(second); // idempotent
    }

    @Test
    void should_not_repeat_or_skip_anybody_when_users_sign_up_between_pages() throws Exception {
        for (int i = 1; i <= 4; i++) {
            user("fan" + i, "Fan", JOINED.plusSeconds(i));
        }
        JsonNode first = page("fan", null);
        user("fan_new", "Fan", JOINED.plusSeconds(60));

        JsonNode second = page("fan", first.get("nextCursor").asText());

        assertThat(usernames(first)).containsExactly("fan4", "fan3");
        assertThat(usernames(second)).containsExactly("fan2", "fan1");
    }

    @Test
    void should_not_repeat_or_skip_users_created_at_the_same_instant() throws Exception {
        List<String> expected = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            expected.add(user("twin" + i, "Twin").getUsername());
        }

        List<String> found = new ArrayList<>();
        JsonNode page = page("twin", null);
        found.addAll(usernames(page));
        while (!page.get("nextCursor").isNull()) {
            page = page("twin", page.get("nextCursor").asText());
            found.addAll(usernames(page));
        }

        assertThat(found).containsExactlyInAnyOrderElementsOf(expected);
    }

    @Test
    void should_return_20_users_by_default() throws Exception {
        for (int i = 0; i < 21; i++) {
            user("fan" + i, "Fan", JOINED.plusSeconds(i));
        }

        search("fan")
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andExpect(jsonPath("$.items.length()").value(20))
                .andExpect(jsonPath("$.nextCursor").isString());
    }

    @Test
    void should_match_wildcard_characters_literally() throws Exception {
        user("a_b", "Under");
        user("axb", "Other");
        user("sale", "100% off");
        user("slash", "back\\slash");

        search("a_b").andExpect(jsonPath("$.items[*].username").value(contains("a_b")));
        search("%").andExpect(jsonPath("$.items[*].username").value(contains("sale")));
        search("k\\s").andExpect(jsonPath("$.items[*].username").value(contains("slash")));
    }

    @Test
    void should_ignore_spaces_around_the_text_but_not_inside() throws Exception {
        user("ada", "Ada Lovelace");
        user("adal", "Adalovelace");

        search(" ada love ")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[*].username").value(contains("ada")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "nul \0", "123456789012345678901234567890123456789012345678901"})
    void should_reject_an_invalid_text_naming_the_field(String q) throws Exception {
        search(q)
                .andExpect(status().isBadRequest())
                .andExpect(contract.responseMatches())
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("q"));
    }

    @Test
    void should_count_the_length_of_the_text_in_characters() throws Exception {
        search("🦀".repeat(50)).andExpect(status().isOk()).andExpect(contract.matches());
    }

    @Test
    void should_reject_a_missing_text() throws Exception {
        mockMvc.perform(get(USERS)).andExpect(status().isBadRequest()).andExpect(contract.responseMatches());
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "51", "-1", "many"})
    void should_reject_a_page_size_out_of_range(String limit) throws Exception {
        mockMvc.perform(get(USERS).param("q", "ada").param("limit", limit))
                .andExpect(status().isBadRequest())
                .andExpect(contract.responseMatches());
    }

    @Test
    void should_reject_an_altered_cursor() throws Exception {
        String absurdDate =
                CursorCodec.encode(new Cursor(Instant.ofEpochSecond(31_556_889_864_403_199L), UUID.randomUUID()));

        for (String cursor : List.of("garbage", absurdDate)) {
            mockMvc.perform(get(USERS).param("q", "ada").param("cursor", cursor))
                    .andExpect(status().isBadRequest())
                    .andExpect(contract.responseMatches())
                    .andExpect(jsonPath("$.detail").value("Invalid cursor"));
        }
    }

    @Test
    void should_accept_a_valid_credential_and_reject_an_invalid_one() throws Exception {
        User ada = user("ada", "Ada");

        mockMvc.perform(get(USERS).param("q", "ada").header(HttpHeaders.AUTHORIZATION, bearer(ada)))
                .andExpect(status().isOk())
                .andExpect(contract.matches());
        mockMvc.perform(get(USERS).param("q", "ada").header(HttpHeaders.AUTHORIZATION, "Bearer expired"))
                .andExpect(status().isUnauthorized())
                .andExpect(contract.matches());
    }

    @Test
    void should_have_an_index_for_the_order_of_the_pages() {
        assertThat(jdbc.queryForList("select indexdef from pg_indexes where tablename = 'users'", String.class))
                .anyMatch(index -> index.endsWith("(created_at DESC, id DESC)"));
    }

    private ResultActions search(String q) throws Exception {
        return mockMvc.perform(get(USERS).param("q", q));
    }

    private JsonNode page(String q, String cursor) throws Exception {
        var request = get(USERS).param("q", q).param("limit", "2");
        if (cursor != null) {
            request.param("cursor", cursor);
        }
        String body = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andReturn()
                .getResponse()
                .getContentAsString();
        return objectMapper.readTree(body);
    }

    private static List<String> usernames(JsonNode page) {
        List<String> usernames = new ArrayList<>();
        page.get("items").forEach(item -> usernames.add(item.get("username").asText()));
        return usernames;
    }
}
