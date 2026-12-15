package com.xchallenge.shared.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ViewerTest {

    @Test
    void should_be_anonymous_without_a_user_id() {
        Viewer viewer = Viewer.anonymous();

        assertThat(viewer.isAnonymous()).isTrue();
        assertThat(viewer.userId()).isEmpty();
    }

    @Test
    void should_carry_the_user_id_of_an_authenticated_viewer() {
        UUID id = UUID.randomUUID();

        Viewer viewer = Viewer.of(id);

        assertThat(viewer.isAnonymous()).isFalse();
        assertThat(viewer.userId()).contains(id);
    }

    @Test
    void should_reject_a_null_optional() {
        assertThatNullPointerException().isThrownBy(() -> new Viewer(null));
    }

    @Test
    void should_treat_an_empty_optional_as_anonymous() {
        assertThat(new Viewer(Optional.empty())).isEqualTo(Viewer.anonymous());
    }
}
