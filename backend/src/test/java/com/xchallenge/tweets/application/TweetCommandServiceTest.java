package com.xchallenge.tweets.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.xchallenge.shared.error.ForbiddenException;
import com.xchallenge.shared.error.NotFoundException;
import com.xchallenge.tweets.domain.Tweet;
import com.xchallenge.tweets.infrastructure.TweetRepository;
import com.xchallenge.users.application.UserAccountService;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Who may delete what (data-model.md, "State transitions"). */
class TweetCommandServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-16T10:00:00Z");
    private static final UUID TWEET_ID = UUID.randomUUID();
    private static final UUID AUTHOR = UUID.randomUUID();
    private static final UUID OTHER = UUID.randomUUID();

    private final TweetRepository tweets = mock(TweetRepository.class);
    private final TweetCommandService service =
            new TweetCommandService(tweets, mock(UserAccountService.class), Clock.fixed(NOW, ZoneOffset.UTC));
    private final Tweet tweet = Tweet.publish(AUTHOR, "hola", NOW.minusSeconds(3600));

    @BeforeEach
    void storeTweet() {
        when(tweets.findById(TWEET_ID)).thenReturn(Optional.of(tweet));
    }

    @Test
    void should_mark_the_tweet_deleted_when_its_author_deletes_it() {
        service.delete(AUTHOR, TWEET_ID);

        assertThat(tweet.getDeletedAt()).isEqualTo(NOW);
    }

    @Test
    void should_change_nothing_when_the_author_deletes_it_again() {
        Instant before = NOW.minusSeconds(60);
        tweet.delete(before);

        service.delete(AUTHOR, TWEET_ID);

        assertThat(tweet.getDeletedAt()).isEqualTo(before);
    }

    @Test
    void should_forbid_deleting_someone_elses_tweet() {
        assertThatThrownBy(() -> service.delete(OTHER, TWEET_ID)).isInstanceOf(ForbiddenException.class);

        assertThat(tweet.isDeleted()).isFalse();
    }

    @Test
    void should_hide_from_others_that_a_deleted_tweet_existed() {
        tweet.delete(NOW);

        assertThatThrownBy(() -> service.delete(OTHER, TWEET_ID))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Tweet not found");
    }

    @Test
    void should_not_find_a_tweet_that_never_existed() {
        assertThatThrownBy(() -> service.delete(AUTHOR, UUID.randomUUID()))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Tweet not found");
    }
}
