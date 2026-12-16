package com.xchallenge.users.application;

import com.xchallenge.shared.pagination.Cursor;
import com.xchallenge.shared.pagination.CursorCodec;
import com.xchallenge.shared.pagination.CursorPage;
import com.xchallenge.shared.pagination.PageLimit;
import com.xchallenge.users.infrastructure.UserQueries;
import com.xchallenge.users.infrastructure.UserQueries.Match;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Search of users by username or display name. */
@Service
public class UserSearchService {

    private final UserQueries queries;

    public UserSearchService(UserQueries queries) {
        this.queries = queries;
    }

    /**
     * One page of the accounts whose username or display name contains {@code text}, newest account first (D1).
     *
     * @param cursor {@code nextCursor} of the previous page, null for the first one
     * @param limit page size, null for the default
     */
    @Transactional(readOnly = true)
    public CursorPage<UserAccount> search(String text, String cursor, Integer limit) {
        int size = PageLimit.resolve(limit);
        List<Match> matches = queries.search(text.trim(), CursorCodec.decode(cursor), size + 1);
        return CursorPage.of(
                matches,
                size,
                match -> new Cursor(match.createdAt(), match.id()),
                match -> new UserAccount(match.id(), match.username(), match.displayName()));
    }
}
