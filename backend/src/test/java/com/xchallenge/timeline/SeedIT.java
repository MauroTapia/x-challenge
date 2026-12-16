package com.xchallenge.timeline;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.fasterxml.jackson.databind.JsonNode;
import com.xchallenge.support.IntegrationTest;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

/** US3: runs {@code scripts/seed.sql}, the file the README command loads, against the migrated schema. */
class SeedIT extends IntegrationTest {

    private static final Path SEED = Path.of("../scripts/seed.sql");
    /** Every demo row has an id with this prefix. */
    private static final String DEMO = "5eed0000-%";
    /** As documented in the README. */
    private static final String EMAIL = "ana_dev@example.com";

    private static final String PASSWORD = "demo1234";

    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void deleteDemoData() {
        // cascades to tweets, follows and likes
        jdbc.update("delete from users where id::text like ? or email like '%@seed-it.test'", DEMO);
    }

    @Test
    void should_load_ten_or_more_users_who_all_tweet_follow_and_like_each_other() throws Exception {
        seed();

        List<Map<String, Object>> users = jdbc.queryForList("""
                select (select count(*) from tweets t where t.author_id = u.id) as tweets,
                       (select count(*) from follows f where f.follower_id = u.id) as following,
                       (select count(*) from follows f where f.followee_id = u.id) as followers,
                       (select count(*) from likes l where l.user_id = u.id) as likes_given,
                       (select count(*) from likes l join tweets t on t.id = l.tweet_id
                         where t.author_id = u.id and l.user_id <> u.id) as likes_received
                from users u where u.id::text like ?
                """, DEMO);

        assertThat(users).hasSizeGreaterThanOrEqualTo(10);
        assertThat(users)
                .allSatisfy(user -> assertThat(user.values())
                        .allSatisfy(count -> assertThat((Long) count).isPositive()));
    }

    @Test
    void should_change_nothing_when_it_runs_again() throws Exception {
        seed();
        List<String> once = snapshot();

        seed();

        assertThat(once).isNotEmpty();
        assertThat(snapshot()).isEqualTo(once);
    }

    @Test
    void should_show_more_than_one_page_of_timeline_to_the_user_in_the_readme() throws Exception {
        seed();

        String login = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", EMAIL, "password", PASSWORD))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        String token = objectMapper.readTree(login).get("accessToken").asText();
        String timeline = mockMvc.perform(get("/api/v1/timeline").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(contract.matches())
                .andReturn()
                .getResponse()
                .getContentAsString();

        JsonNode page = objectMapper.readTree(timeline);
        assertThat(page.get("items")).hasSize(20);
        assertThat(page.get("nextCursor").isNull()).isFalse();
    }

    @Test
    void should_leave_alone_someone_who_already_has_a_demo_username() throws Exception {
        jdbc.update("insert into users (username, email, password_hash, display_name)"
                + " values ('Ana_Dev', 'real@seed-it.test', 'x', 'Real Ana')");
        String query = "select u::text from users u where email = 'real@seed-it.test'";
        String before = jdbc.queryForObject(query, String.class);

        seed();

        assertThat(jdbc.queryForObject(query, String.class)).isEqualTo(before);
        assertThat(jdbc.queryForObject(
                        "select count(*) from tweets t join users u on u.id = t.author_id"
                                + " where u.email = 'real@seed-it.test'",
                        Long.class))
                .isZero();
        assertThat(jdbc.queryForObject("select count(*) from tweets where id::text like ?", Long.class, DEMO))
                .as("the other demo users still tweet")
                .isPositive();
    }

    @Test
    void should_not_bring_back_a_deleted_tweet() throws Exception {
        seed();
        jdbc.update("update tweets set deleted_at = now() where id = (select min(id::text)::uuid from tweets"
                + " where id::text like '5eed0000-%')");
        List<String> deleted = snapshot();

        seed();

        assertThat(snapshot()).isEqualTo(deleted);
    }

    private void seed() throws Exception {
        jdbc.execute(Files.readString(SEED));
    }

    /** Every row of the four tables, whole, in a stable order. */
    private List<String> snapshot() {
        return jdbc.queryForList("""
                select row_text from (
                    select 'user ' || u::text as row_text from users u
                    union all select 'tweet ' || t::text from tweets t
                    union all select 'follow ' || f::text from follows f
                    union all select 'like ' || l::text from likes l
                ) all_rows order by row_text
                """, String.class);
    }
}
