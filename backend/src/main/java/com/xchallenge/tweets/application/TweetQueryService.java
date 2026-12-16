package com.xchallenge.tweets.application;

import com.xchallenge.shared.error.NotFoundException;
import com.xchallenge.shared.pagination.Cursor;
import com.xchallenge.shared.pagination.CursorCodec;
import com.xchallenge.shared.pagination.CursorPage;
import com.xchallenge.shared.pagination.PageLimit;
import com.xchallenge.tweets.infrastructure.TweetViewQueries;
import com.xchallenge.users.application.UserAccount;
import com.xchallenge.users.application.UserAccountService;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Reading tweets, as seen by a viewer who may be anonymous. */
@Service
@Transactional(readOnly = true)
public class TweetQueryService {

    private final TweetViewQueries views;
    private final UserAccountService accounts;

    public TweetQueryService(TweetViewQueries views, UserAccountService accounts) {
        this.views = views;
        this.accounts = accounts;
    }

    /** @throws NotFoundException if it never existed or is deleted */
    public TweetView get(UUID tweetId, Optional<UUID> viewer) {
        return views.findById(tweetId, viewer)
                .orElseThrow(() -> new NotFoundException(TweetCommandService.TWEET_NOT_FOUND));
    }

    /**
     * A page of the tweets of {@code username}, newest first. {@code cursor} and {@code limit} are as the client sent
     * them, null when absent.
     *
     * @throws com.xchallenge.shared.error.BadRequestException if the cursor or the limit are invalid
     * @throws NotFoundException if no user has this username, whatever its case
     */
    public CursorPage<TweetView> listByAuthor(String username, String cursor, Integer limit, Optional<UUID> viewer) {
        int size = PageLimit.resolve(limit);
        Optional<Cursor> after = CursorCodec.decode(cursor);
        UserAccount author =
                accounts.findAccountByUsername(username).orElseThrow(() -> new NotFoundException("User not found"));
        List<TweetView> rowsPlusOne = views.findByAuthor(author.id(), after, size + 1, viewer);
        return CursorPage.of(
                rowsPlusOne, size, tweet -> new Cursor(tweet.createdAt(), tweet.id()), Function.identity());
    }
}
