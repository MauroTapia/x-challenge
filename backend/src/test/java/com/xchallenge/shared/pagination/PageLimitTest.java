package com.xchallenge.shared.pagination;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.xchallenge.shared.error.BadRequestException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class PageLimitTest {

    @Test
    void should_default_to_20_when_absent() {
        assertThat(PageLimit.resolve(null)).isEqualTo(20);
    }

    @ParameterizedTest
    @ValueSource(ints = {1, 20, 50})
    void should_accept_limits_within_bounds(int limit) {
        assertThat(PageLimit.resolve(limit)).isEqualTo(limit);
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 0, 51})
    void should_reject_limits_out_of_bounds(int limit) {
        assertThatThrownBy(() -> PageLimit.resolve(limit)).isInstanceOf(BadRequestException.class);
    }
}
