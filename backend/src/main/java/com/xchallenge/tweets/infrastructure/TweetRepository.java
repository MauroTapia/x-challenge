package com.xchallenge.tweets.infrastructure;

import com.xchallenge.tweets.domain.Tweet;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

/** Tweets for writing, deleted ones included. Reads go through {@link TweetViewQueries}. */
public interface TweetRepository extends JpaRepository<Tweet, UUID> {}
