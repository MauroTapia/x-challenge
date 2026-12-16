package com.xchallenge.tweets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** US1: POST /tweets. */
@ExtendWith(OutputCaptureExtension.class)
class CreateTweetIT extends TweetIntegrationTest {

    private UUID ada;

    @BeforeEach
    void createAuthor() {
        ada = given.user("Ada_L");
    }

    @Test
    void should_create_a_tweet_and_serve_the_same_one_at_its_location() throws Exception {
        MvcResult created = publish(ada, "  Hola\nmundo  ")
                .andExpect(status().isCreated())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.content").value("Hola\nmundo"))
                .andExpect(jsonPath("$.author.id").value(ada.toString()))
                .andExpect(jsonPath("$.author.username").value("Ada_L"))
                .andExpect(jsonPath("$.author.displayName").value("ADA_L"))
                .andExpect(jsonPath("$.likeCount").value(0))
                .andExpect(jsonPath("$.likedByMe").value(false))
                .andExpect(contract.matches())
                .andReturn();

        String body = created.getResponse().getContentAsString();
        String location = created.getResponse().getHeader(HttpHeaders.LOCATION);
        assertThat(location)
                .isEqualTo("/api/v1/tweets/"
                        + objectMapper.readTree(body).get("id").asText());
        mockMvc.perform(get(location))
                .andExpect(status().isOk())
                .andExpect(content().json(body, true));
    }

    @Test
    void should_accept_280_emoji() throws Exception {
        publish(ada, "😀".repeat(280)).andExpect(status().isCreated()).andExpect(contract.responseMatches());
    }

    static Stream<String> invalidBodies() {
        return Stream.of(
                "{}",
                "{\"content\":null}",
                "{\"content\":\"  \\n \"}",
                "{\"content\":\"" + "a".repeat(281) + "\"}",
                "{\"content\":\"nul \\u0000 inside\"}",
                "{\"content\":\"lone \\ud83d surrogate\"}");
    }

    @ParameterizedTest
    @MethodSource("invalidBodies")
    void should_return_400_on_content_and_store_nothing(String body) throws Exception {
        mockMvc.perform(post(TWEETS)
                        .header(HttpHeaders.AUTHORIZATION, given.bearer(ada))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(header().exists("X-Request-Id"))
                .andExpect(jsonPath("$.errors.length()").value(1))
                .andExpect(jsonPath("$.errors[0].field").value("content"))
                .andExpect(contract.responseMatches());

        assertThat(given.countTweets(ada)).isZero();
    }

    @Test
    void should_return_401_when_publishing_without_a_session() throws Exception {
        mockMvc.perform(post(TWEETS).contentType(MediaType.APPLICATION_JSON).content("{\"content\":\"hola\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(contract.matches());
    }

    @Test
    void should_return_401_when_the_account_of_the_token_does_not_exist() throws Exception {
        publish(UUID.randomUUID(), "hola").andExpect(status().isUnauthorized()).andExpect(contract.matches());
    }

    @Test
    void should_ignore_a_parent_id() throws Exception {
        mockMvc.perform(post(TWEETS)
                        .header(HttpHeaders.AUTHORIZATION, given.bearer(ada))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"content\":\"hola\",\"parentId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.parentId").doesNotExist())
                .andExpect(contract.responseMatches());
    }

    @Test
    void should_log_the_ids_and_never_the_text(CapturedOutput output) throws Exception {
        MvcResult created = publish(ada, "very private thought").andReturn();

        String id = objectMapper
                .readTree(created.getResponse().getContentAsString())
                .get("id")
                .asText();
        assertThat(ownLogLines(output))
                .singleElement()
                .asString()
                .endsWith("tweet created tweetId=" + id + " userId=" + ada);
    }

    private ResultActions publish(UUID user, String text) throws Exception {
        return mockMvc.perform(post(TWEETS)
                .header(HttpHeaders.AUTHORIZATION, given.bearer(user))
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("content", text))));
    }
}
