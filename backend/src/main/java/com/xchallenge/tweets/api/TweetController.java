package com.xchallenge.tweets.api;

import com.xchallenge.shared.error.UnauthorizedException;
import com.xchallenge.shared.pagination.CursorPage;
import com.xchallenge.shared.web.Viewer;
import com.xchallenge.tweets.application.TweetCommandService;
import com.xchallenge.tweets.application.TweetQueryService;
import com.xchallenge.tweets.application.TweetView;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The operations of the contract tag tweets. */
@RestController
@RequestMapping("/api/v1")
public class TweetController {

    private final TweetCommandService commands;
    private final TweetQueryService queries;

    public TweetController(TweetCommandService commands, TweetQueryService queries) {
        this.commands = commands;
        this.queries = queries;
    }

    /** 201 + {@code Location} of the new tweet (XII.1). */
    @PostMapping("/tweets")
    public ResponseEntity<TweetResponse> create(@Valid @RequestBody CreateTweetRequest request, Viewer viewer) {
        TweetResponse tweet = TweetResponse.of(commands.create(signedIn(viewer), request.content()));
        return ResponseEntity.created(URI.create("/api/v1/tweets/" + tweet.id()))
                .body(tweet);
    }

    @GetMapping("/tweets/{id}")
    public TweetResponse get(@PathVariable UUID id, Viewer viewer) {
        return TweetResponse.of(queries.get(id, viewer.userId()));
    }

    /** The user's tweets, newest first. */
    @GetMapping("/users/{username}/tweets")
    public CursorPage<TweetResponse> listByAuthor(
            @PathVariable String username,
            @RequestParam(required = false) String cursor,
            @RequestParam(required = false) Integer limit,
            Viewer viewer) {
        CursorPage<TweetView> page = queries.listByAuthor(username, cursor, limit, viewer.userId());
        return new CursorPage<>(page.items().stream().map(TweetResponse::of).toList(), page.nextCursor());
    }

    /** 204, also when its author repeats it (XII.3, XII.5). */
    @DeleteMapping("/tweets/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id, Viewer viewer) {
        commands.delete(signedIn(viewer), id);
        return ResponseEntity.noContent().build();
    }

    /** SecurityConfig already stops anonymous writes; if that ever changed, this still answers 401. */
    private static UUID signedIn(Viewer viewer) {
        return viewer.userId().orElseThrow(() -> new UnauthorizedException("Authentication required"));
    }
}
