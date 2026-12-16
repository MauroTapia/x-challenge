package com.xchallenge.architecture;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/**
 * A module may read the tables of another with SQL, but only the owner writes them (docs/orca-lanes.md, "Lecturas entre
 * módulos"). {@link ArchitectureTest} already keeps SQL inside {@code infrastructure}; it sees classes, not the text of
 * a query, so this one reads the sources.
 *
 * <p>It catches plain mistakes, not someone hiding a table name in a variable.
 */
class TableOwnershipTest {

    /** Who writes each table. A new table needs an owner here, in the same commit as its migration. */
    private static final Map<String, Set<String>> TABLES = Map.of(
            "auth", Set.of("refresh_tokens"),
            "users", Set.of("users"),
            "tweets", Set.of("tweets"),
            "social", Set.of("follows", "likes"),
            "timeline", Set.of());

    private static final Path SOURCES = Path.of("src/main/java/com/xchallenge");
    private static final Path MIGRATIONS = Path.of("src/main/resources/db/migration");

    private static final Pattern WRITE = Pattern.compile(
            "\\b(?:insert\\s+into|update|delete\\s+from|truncate(?:\\s+table)?|merge\\s+into)\\s+(?:only\\s+)?"
                    + "(?:public\\.)?(\\w+)",
            Pattern.CASE_INSENSITIVE);
    private static final Pattern MAPPED = Pattern.compile("@Table\\s*\\([^)]*?name\\s*=\\s*\"(\\w+)\"");
    private static final Pattern CREATED =
            Pattern.compile("create\\s+table\\s+(?:if\\s+not\\s+exists\\s+)?(\\w+)", Pattern.CASE_INSENSITIVE);

    @Test
    void should_let_only_the_owner_write_or_map_a_table() {
        List<String> violations = new ArrayList<>();
        for (String module : TABLES.keySet()) {
            for (Path file : filesUnder(SOURCES.resolve(module), ".java")) {
                for (String table : foreignWrites(module, read(file))) {
                    violations.add(file + " writes " + table);
                }
            }
        }

        assertThat(violations)
                .as("read other modules' tables with SELECT; write through the owner's application service")
                .isEmpty();
    }

    @Test
    void should_know_the_owner_of_every_table_in_the_migrations() {
        Set<String> created = new TreeSet<>();
        for (Path file : filesUnder(MIGRATIONS, ".sql")) {
            created.addAll(allMatches(CREATED, read(file)));
        }

        assertThat(created).isNotEmpty().isEqualTo(new TreeSet<>(allTables()));
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "jdbc.update(\"insert into likes (user_id) values (?)\")",
                "jdbc.update(\"UPDATE likes SET user_id = ?\")",
                "jdbc.update(\"delete from likes where user_id = ?\")",
                "jdbc.update(\"delete from public.likes\")",
                "jdbc.execute(\"truncate table likes\")",
                "jdbc.update(\"insert into \"\n        + \"likes (user_id) values (?)\")",
                "jdbc.update(\"\"\"\n    delete\n    from likes\n    \"\"\")",
                "@Entity\n@Table(name = \"likes\")\nclass Like {}",
            })
    void should_catch_a_write_to_a_table_of_another_module(String source) {
        assertThat(foreignWrites("tweets", source)).containsExactly("likes");
        assertThat(foreignWrites("social", source)).as("its owner may").isEmpty();
    }

    @ParameterizedTest
    @ValueSource(
            strings = {
                "jdbc.query(\"select count(*) from likes where tweet_id = ?\")",
                "jdbc.query(\"select t.id from tweets t left join likes l on l.tweet_id = t.id\")",
                "// the social module does: delete from likes",
                "/** Never {@code insert into likes} here. */",
                "@Query(\"update Tweet t set t.deletedAt = :now\")",
            })
    void should_allow_reading_it_and_talking_about_it(String source) {
        assertThat(foreignWrites("tweets", source)).isEmpty();
    }

    /** Tables of other modules that {@code source}, a file of {@code module}, writes or maps to an entity. */
    private static Set<String> foreignWrites(String module, String source) {
        String code = source.replaceAll("(?s)/\\*.*?\\*/", "")
                .replaceAll("(?m)//.*$", "")
                .replaceAll("\"\\s*\\+\\s*\"", ""); // a query split in several literals
        Set<String> tables = new TreeSet<>();
        tables.addAll(allMatches(WRITE, code));
        tables.addAll(allMatches(MAPPED, code));
        tables.retainAll(allTables());
        tables.removeAll(TABLES.get(module));
        return tables;
    }

    private static Set<String> allTables() {
        Set<String> tables = new TreeSet<>();
        TABLES.values().forEach(tables::addAll);
        return tables;
    }

    private static Set<String> allMatches(Pattern pattern, String text) {
        Set<String> found = new TreeSet<>();
        Matcher matcher = pattern.matcher(text);
        while (matcher.find()) {
            found.add(matcher.group(1).toLowerCase());
        }
        return found;
    }

    private static List<Path> filesUnder(Path directory, String extension) {
        try (Stream<Path> files = Files.walk(directory)) {
            return files.filter(file -> file.toString().endsWith(extension)).toList();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String read(Path file) {
        try {
            return Files.readString(file);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
