package com.xchallenge.auth;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

/** Test helper for the /auth endpoints. Users it creates use {@link #DOMAIN}; delete them after each test. */
final class AuthApi {

    static final String DOMAIN = "@auth-it.test";
    static final String PASSWORD = "correct horse battery";

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;

    AuthApi(MockMvc mockMvc, ObjectMapper objectMapper) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
    }

    /** A signed-in session: user id, access token and refresh cookie value. */
    record Session(UUID userId, String accessToken, String refreshToken) {}

    Session register(String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of(
                                "email", name + DOMAIN,
                                "password", PASSWORD,
                                "username", name,
                                "displayName", name))))
                .andReturn();
        return session(result);
    }

    ResultActions login(String email, String password) throws Exception {
        return mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))));
    }

    ResultActions logout(String refreshToken) throws Exception {
        var request = post("/api/v1/auth/logout");
        if (refreshToken != null) {
            request.cookie(new Cookie("refresh_token", refreshToken));
        }
        return mockMvc.perform(request);
    }

    ResultActions refresh(String refreshToken) throws Exception {
        var request = post("/api/v1/auth/refresh");
        if (refreshToken != null) {
            request.cookie(new Cookie("refresh_token", refreshToken));
        }
        return mockMvc.perform(request);
    }

    Session session(MvcResult result) throws Exception {
        if (result.getResponse().getStatus() >= 300) {
            throw new IllegalStateException(
                    "auth call failed: " + result.getResponse().getContentAsString());
        }
        JsonNode body = objectMapper.readTree(result.getResponse().getContentAsString());
        return new Session(
                UUID.fromString(body.at("/user/id").asText()),
                body.at("/accessToken").asText(),
                result.getResponse().getCookie("refresh_token").getValue());
    }
}
