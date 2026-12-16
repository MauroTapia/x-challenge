package com.xchallenge.social.application;

import com.xchallenge.shared.error.BadRequestException;
import com.xchallenge.shared.error.NotFoundException;
import com.xchallenge.social.domain.FollowId;
import com.xchallenge.social.infrastructure.FollowRepository;
import com.xchallenge.users.application.UserAccount;
import com.xchallenge.users.application.UserAccountService;
import java.time.Clock;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Follow and unfollow. Both are idempotent (rule VII). */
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

    private UserAccount findUser(String username) {
        return users.findAccountByUsername(username).orElseThrow(() -> new NotFoundException("User not found"));
    }
}
