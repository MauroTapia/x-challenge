package com.xchallenge.social;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.xchallenge.shared.pagination.Cursor;
import com.xchallenge.shared.pagination.CursorCodec;
import com.xchallenge.social.SocialFixtures.Person;
import com.xchallenge.support.IntegrationTest;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;

/** US3: the followers and following lists. Most tests run on both, which mirror each other. */
@Import(SocialFixtures.class)
class FollowListIT extends IntegrationTest {

    private static final String FOLLOWERS = "followers";
    private static final String FOLLOWING = "following";
    private static final String LIST = "/api/v1/users/{username}/{list}";
    private static final Instant T0 = Instant.parse("2026-12-01T10:00:00.123456Z");

    @Autowired
    SocialFixtures social;

    private Person ada;

    @BeforeEach
    void createUser() {
        ada = social.user("soc_ada");
    }

    @AfterEach
    void deleteUsers() {
        social.deleteAll();
    }

    @ParameterizedTest
    @ValueSource(strings = {FOLLOWERS, FOLLOWING})
    void should_list_users_most_recent_follow_first(String list) throws Exception {
        Person bob = listed(list, "soc_bob", T0.plusSeconds(2));
        listed(list, "soc_cleo", T0.plusSeconds(1));
        listed(list, "soc_dan", T0.plusSeconds(3));
        Person stranger = social.user("soc_stranger");
        social.follow(stranger, bob, T0); // someone else's follow
        relate(opposite(list), stranger, T0); // the other direction

        Page page = page(list, null, null);

        assertThat(page.usernames()).containsExactly("soc_dan", "soc_bob", "soc_cleo");
        assertThat(page.nextCursor()).isNull();
        JsonNode second = page.items().get(1);
        assertThat(second.properties()).as("id, username and displayName only").hasSize(3);
        assertThat(second.get("id").asText()).isEqualTo(bob.id().toString());
        assertThat(second.get("displayName").asText()).isEqualTo("The soc_bob");
    }

    @ParameterizedTest
    @ValueSource(strings = {FOLLOWERS, FOLLOWING})
    void should_walk_every_page_without_duplicates_or_gaps_when_follows_change_between_pages(String list)
            throws Exception {
        List<String> expected = new ArrayList<>();
        Person lastSeen = null;
        for (int i = 1; i <= 5; i++) {
            Person person = listed(list, "soc_user" + i, T0.minusSeconds(i));
            expected.add(person.username());
            if (i == 2) {
                lastSeen = person; // last one of the first page
            }
        }

        Page first = page(list, 2, null);
        listed(list, "soc_newcomer", T0.plusSeconds(60));
        unrelate(list, lastSeen);
        Page second = page(list, 2, first.nextCursor());
        Page last = page(list, 2, second.nextCursor());

        assertThat(first.items()).hasSize(2);
        assertThat(second.items()).hasSize(2);
        List<String> seen = new ArrayList<>(first.usernames());
        seen.addAll(second.usernames());
        seen.addAll(last.usernames());
        assertThat(seen).isEqualTo(expected);
        assertThat(last.nextCursor()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {FOLLOWERS, FOLLOWING})
    void should_split_follows_of_the_same_instant_between_pages(String list) throws Exception {
        for (int i = 1; i <= 5; i++) {
            listed(list, "soc_same" + i, T0);
        }

        List<String> seen = new ArrayList<>();
        String cursor = null;
        do {
            Page page = page(list, 2, cursor);
            seen.addAll(page.usernames());
            cursor = page.nextCursor();
        } while (cursor != null && seen.size() <= 5);

        assertThat(seen).containsExactlyInAnyOrder("soc_same1", "soc_same2", "soc_same3", "soc_same4", "soc_same5");
    }

    @ParameterizedTest
    @ValueSource(strings = {FOLLOWERS, FOLLOWING})
    void should_return_20_users_per_page_by_default(String list) throws Exception {
        for (int i = 1; i <= 21; i++) {
            listed(list, "soc_many" + i, T0.plusSeconds(i));
        }

        Page page = page(list, null, null);

        assertThat(page.items()).hasSize(20);
        assertThat(page(list, null, page.nextCursor()).usernames()).containsExactly("soc_many1");
    }

    @ParameterizedTest
    @ValueSource(strings = {FOLLOWERS, FOLLOWING})
    void should_return_an_empty_page_when_there_is_nobody(String list) throws Exception {
        Page page = page(list, null, null);

        assertThat(page.items()).isEmpty();
        assertThat(page.nextCursor()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {FOLLOWERS, FOLLOWING})
    void should_find_the_user_whatever_the_case_and_serve_signed_in_viewers(String list) throws Exception {
        listed(list, "soc_bob", T0);

        mockMvc.perform(get(LIST, "SOC_Ada", list).header(HttpHeaders.AUTHORIZATION, ada.bearer()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].username").value("soc_bob"))
                .andExpect(contract.matches());
    }

    @ParameterizedTest
    @ValueSource(strings = {FOLLOWERS, FOLLOWING})
    void should_return_404_when_the_user_does_not_exist(String list) throws Exception {
        mockMvc.perform(get(LIST, "soc_nobody", list))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("User not found"))
                .andExpect(contract.matches());
    }

    @ParameterizedTest
    @ValueSource(strings = {FOLLOWERS, FOLLOWING})
    void should_return_400_when_limit_is_out_of_range_or_not_a_number(String list) throws Exception {
        for (String limit : List.of("0", "51", "ten")) {
            mockMvc.perform(get(LIST, "soc_ada", list).param("limit", limit))
                    .andExpect(status().isBadRequest())
                    .andExpect(contract.responseMatches());
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {FOLLOWERS, FOLLOWING})
    void should_return_400_when_the_cursor_was_tampered_with(String list) throws Exception {
        String impossibleDate = CursorCodec.encode(new Cursor(Instant.MAX, UUID.randomUUID()));

        for (String cursor : List.of("garbage", impossibleDate)) {
            mockMvc.perform(get(LIST, "soc_ada", list).param("cursor", cursor))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.detail").value("Invalid cursor"))
                    .andExpect(contract.matches());
        }
    }

    @Test
    void should_return_401_when_the_bearer_is_invalid() throws Exception {
        for (String list : List.of(FOLLOWERS, FOLLOWING)) {
            mockMvc.perform(get(LIST, "soc_ada", list).header(HttpHeaders.AUTHORIZATION, "Bearer garbage"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(contract.matches());
        }
    }

    /** A new user that shows up in Ada's {@code list}. */
    private Person listed(String list, String username, Instant at) {
        Person person = social.user(username);
        relate(list, person, at);
        return person;
    }

    private void relate(String list, Person person, Instant at) {
        if (list.equals(FOLLOWERS)) {
            social.follow(person, ada, at);
        } else {
            social.follow(ada, person, at);
        }
    }

    private void unrelate(String list, Person person) {
        if (list.equals(FOLLOWERS)) {
            social.unfollow(person, ada);
        } else {
            social.unfollow(ada, person);
        }
    }

    private static String opposite(String list) {
        return list.equals(FOLLOWERS) ? FOLLOWING : FOLLOWERS;
    }

    private record Page(List<JsonNode> items, String nextCursor) {

        List<String> usernames() {
            return items.stream().map(item -> item.get("username").asText()).toList();
        }
    }

    private Page page(String list, Integer limit, String cursor) throws Exception {
        var request = get(LIST, "soc_ada", list);
        if (limit != null) {
            request.param("limit", limit.toString());
        }
        if (cursor != null) {
            request.param("cursor", cursor);
        }
        String body = mockMvc.perform(request)
                .andExpect(status().isOk())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(contract.matches())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode json = objectMapper.readTree(body);
        List<JsonNode> items = new ArrayList<>();
        json.get("items").forEach(items::add);
        JsonNode next = json.get("nextCursor");
        return new Page(items, next.isNull() ? null : next.asText());
    }
}
