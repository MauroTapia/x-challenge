package com.xchallenge.users.infrastructure;

import com.xchallenge.users.domain.User;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Users. Lookups compare {@code lower(...)} so they hit the {@code users_email_lower_uk} and
 * {@code users_username_lower_uk} unique indexes (a derived {@code IgnoreCase} query would use {@code upper}).
 */
public interface UserRepository extends JpaRepository<User, UUID> {

    @Query("select count(u) > 0 from User u where lower(u.email) = lower(:email)")
    boolean existsByEmailIgnoreCase(@Param("email") String email);

    @Query("select count(u) > 0 from User u where lower(u.username) = lower(:username)")
    boolean existsByUsernameIgnoreCase(@Param("username") String username);

    @Query("select u from User u where lower(u.email) = lower(:email)")
    Optional<User> findByEmailIgnoreCase(@Param("email") String email);

    @Query("select u from User u where lower(u.username) = lower(:username)")
    Optional<User> findByUsernameIgnoreCase(@Param("username") String username);

    /**
     * Changes the fields that are not null, in one statement: two edits of different fields at the same time do not undo
     * each other (002-profile-search, research R3). Does nothing when the account does not exist.
     */
    @Modifying(clearAutomatically = true)
    @Query("update User u set u.displayName = coalesce(:displayName, u.displayName), u.bio = coalesce(:bio, u.bio)"
            + " where u.id = :id")
    void updateProfile(@Param("id") UUID id, @Param("displayName") String displayName, @Param("bio") String bio);
}
