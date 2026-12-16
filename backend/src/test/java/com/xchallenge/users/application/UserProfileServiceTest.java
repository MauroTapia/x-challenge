package com.xchallenge.users.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.xchallenge.shared.error.BadRequestException;
import com.xchallenge.shared.error.UnauthorizedException;
import com.xchallenge.users.domain.UserProfile;
import com.xchallenge.users.infrastructure.UserQueries;
import com.xchallenge.users.infrastructure.UserRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class UserProfileServiceTest {

    private static final UUID ADA = UUID.randomUUID();
    private static final UserProfile PROFILE =
            new UserProfile(ADA, "ada", "Ada", "bio", Instant.parse("2026-12-16T10:00:00Z"), 0, 0, 0, false);

    private final UserRepository users = mock(UserRepository.class);
    private final UserQueries queries = mock(UserQueries.class);
    private final UserProfileService service = new UserProfileService(users, queries);

    @Test
    void should_return_the_updated_profile() {
        when(queries.findProfileById(ADA)).thenReturn(Optional.of(PROFILE));

        assertThat(service.updateOwnProfile(Optional.of(ADA), "Ada", null)).isEqualTo(PROFILE);
        verify(users).updateProfile(ADA, "Ada", null);
    }

    @Test
    void should_reject_an_edit_without_fields_and_write_nothing() {
        assertThatThrownBy(() -> service.updateOwnProfile(Optional.of(ADA), null, null))
                .isInstanceOf(BadRequestException.class)
                .hasMessage("Send displayName, bio or both");
        verifyNoInteractions(users);
    }

    @Test
    void should_reject_a_viewer_without_identity() {
        assertThatThrownBy(() -> service.ownProfile(Optional.empty())).isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> service.updateOwnProfile(Optional.empty(), "Ada", null))
                .isInstanceOf(UnauthorizedException.class);
        verifyNoInteractions(users);
    }

    @Test
    void should_reject_a_viewer_whose_account_no_longer_exists() {
        when(queries.findProfileById(ADA)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.ownProfile(Optional.of(ADA))).isInstanceOf(UnauthorizedException.class);
        assertThatThrownBy(() -> service.updateOwnProfile(Optional.of(ADA), "Ada", null))
                .isInstanceOf(UnauthorizedException.class);
    }
}
