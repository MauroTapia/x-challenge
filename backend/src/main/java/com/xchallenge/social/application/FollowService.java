package com.xchallenge.social.application;

import com.xchallenge.shared.error.BadRequestException;
import com.xchallenge.shared.error.NotFoundException;
import com.xchallenge.shared.pagination.Cursor;
import com.xchallenge.shared.pagination.CursorCodec;
import com.xchallenge.shared.pagination.CursorPage;
import com.xchallenge.shared.pagination.PageLimit;
import com.xchallenge.social.domain.FollowId;
import com.xchallenge.social.infrastructure.FollowRepository;
import com.xchallenge.social.infrastructure.FollowedUserRow;
import com.xchallenge.users.application.UserAccount;
import com.xchallenge.users.application.UserAccountService;
import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Follow and unfollow, both idempotent (rule VII), and the two lists, paginated by cursor (rule VI). */
@Service
public class FollowService {

    private final FollowRepository follows;
    private final UserAccountService users;
    private final Clock clock;

    public FollowService(FollowRepository follows, UserAccountService users, Clock clock) {
        this.follows = follows;
        this.users = users;
        this.clock = clock;
    }

    /**
     * @throws NotFoundException if no account has that username
     * @throws BadRequestException if it is the follower's own (D3)
     */
    @Transactional
    public void follow(UUID followerId, String username) {
        UUID followeeId = findUser(username).id();
        if (followeeId.equals(followerId)) {
            throw new BadRequestException("You cannot follow yourself");
        }
        follows.insertIfAbsent(followerId, followeeId, clock.instant());
    }

    /** @throws NotFoundException if no account has that username */
    @Transactional
    public void unfollow(UUID followerId, String username) {
        follows.deleteIfPresent(new FollowId(followerId, findUser(username).id()));
    }

    /**
     * Who follows the user, most recent follow first.
     *
     * @throws NotFoundException if no account has that username
     * @throws BadRequestException if the limit or the cursor is invalid
     */
    @Transactional(readOnly = true)
    public CursorPage<UserAccount> followers(String username, String cursor, Integer limit) {
        int size = PageLimit.resolve(limit);
        Optional<Cursor> after = CursorCodec.decode(cursor);
        UUID userId = findUser(username).id();
        return page(
                after.map(c -> follows.findFollowersAfter(userId, c.createdAt(), c.id(), size + 1))
                        .orElseGet(() -> follows.findFollowers(userId, size + 1)),
                size);
    }

    /**
     * Whom the user follows, most recent follow first.
     *
     * @throws NotFoundException if no account has that username
     * @throws BadRequestException if the limit or the cursor is invalid
     */
    @Transactional(readOnly = true)
    public CursorPage<UserAccount> following(String username, String cursor, Integer limit) {
        int size = PageLimit.resolve(limit);
        Optional<Cursor> after = CursorCodec.decode(cursor);
        UUID userId = findUser(username).id();
        return page(
                after.map(c -> follows.findFollowingAfter(userId, c.createdAt(), c.id(), size + 1))
                        .orElseGet(() -> follows.findFollowing(userId, size + 1)),
                size);
    }

    private static CursorPage<UserAccount> page(List<FollowedUserRow> rowsPlusOne, int size) {
        return CursorPage.of(
                rowsPlusOne,
                size,
                row -> new Cursor(row.getFollowedAt(), row.getId()),
                row -> new UserAccount(row.getId(), row.getUsername(), row.getDisplayName()));
    }

    private UserAccount findUser(String username) {
        return users.findAccountByUsername(username).orElseThrow(() -> new NotFoundException("User not found"));
    }
}
