package com.xchallenge.auth.application;

import static org.assertj.core.api.Assertions.assertThat;

import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class RefreshTokenGeneratorTest {

    private final RefreshTokenGenerator generator = new RefreshTokenGenerator();

    @Test
    void should_generate_32_random_bytes_as_43_base64url_chars_without_padding() {
        String token = generator.newToken();

        assertThat(token).hasSize(43).matches("^[A-Za-z0-9_-]{43}$");
        assertThat(Base64.getUrlDecoder().decode(token)).hasSize(32);
    }

    @Test
    void should_encode_the_bytes_drawn_from_the_random_source() {
        SecureRandom allOnes = new SecureRandom() {
            @Override
            public void nextBytes(byte[] bytes) {
                Arrays.fill(bytes, (byte) 0xFF);
            }
        };

        assertThat(new RefreshTokenGenerator(allOnes).newToken()).isEqualTo("_".repeat(42) + "8");
    }

    @Test
    void should_not_repeat_tokens() {
        Set<String> tokens = new HashSet<>();
        for (int i = 0; i < 1000; i++) {
            tokens.add(generator.newToken());
        }

        assertThat(tokens).hasSize(1000);
    }

    @Test
    void should_hash_with_sha256_as_64_lowercase_hex_chars() {
        assertThat(generator.hash("abc")).isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
        assertThat(generator.hash(generator.newToken())).matches("^[0-9a-f]{64}$");
    }

    @Test
    void should_hash_the_same_token_to_the_same_value() {
        String token = generator.newToken();

        assertThat(generator.hash(token)).isEqualTo(generator.hash(token));
    }
}
