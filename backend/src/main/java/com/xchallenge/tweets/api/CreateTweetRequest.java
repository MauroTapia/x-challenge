package com.xchallenge.tweets.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

/**
 * Body of {@code POST /tweets}. The content is trimmed on the way in (D5). Its length is checked with a pattern and not
 * with {@code @Size} because a regex counts Unicode characters, as the contract and PostgreSQL do, and {@code @Size}
 * counts an emoji as two (D4).
 */
public record CreateTweetRequest(
        @NotBlank
        @Pattern(regexp = "[\\s\\S]{0,280}", message = "must be at most 280 characters")
        @Pattern(regexp = "[^\\x00\\p{Cs}]*", message = "contains characters that cannot be stored")
        String content) {

    public CreateTweetRequest {
        content = content == null ? null : content.strip();
    }
}
