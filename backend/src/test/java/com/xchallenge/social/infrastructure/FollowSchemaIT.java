package com.xchallenge.social.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.xchallenge.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/** The keyset indexes of the two follow lists (rule VI, D7). */
class FollowSchemaIT extends IntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void should_index_both_lists_in_their_keyset_order() {
        List<String> indexes =
                jdbc.queryForList("select indexdef from pg_indexes where tablename = 'follows'", String.class);

        assertThat(indexes)
                .as("primary key and one index per list, nothing redundant")
                .hasSize(3)
                .anyMatch(index -> index.endsWith("(followee_id, created_at DESC, follower_id DESC)"))
                .anyMatch(index -> index.endsWith("(follower_id, created_at DESC, followee_id DESC)"));
    }
}
