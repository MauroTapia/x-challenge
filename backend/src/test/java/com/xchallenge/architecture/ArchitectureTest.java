package com.xchallenge.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noMethods;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaConstructor;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchCondition;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.lang.ConditionEvents;
import com.tngtech.archunit.lang.SimpleConditionEvent;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityManager;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZonedDateTime;
import java.util.List;
import org.springframework.data.repository.Repository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

/**
 * Golden rules III, V.2, X and XIII.6 of the constitution as executable checks. If one of these fails, fix the
 * design, do not relax the rule.
 */
@AnalyzeClasses(packages = "com.xchallenge", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    static final String ROOT = "com.xchallenge";
    static final List<String> MODULES = List.of("auth", "users", "tweets", "social", "timeline");

    @ArchTest
    static final ArchRule shared_depends_on_no_feature_module = noClasses()
            .that()
            .resideInAPackage(ROOT + ".shared..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(MODULES.stream().map(m -> ROOT + "." + m + "..").toArray(String[]::new))
            .because("shared holds cross-cutting code only");

    @ArchTest
    static void modules_talk_to_each_other_only_through_application(JavaClasses classes) {
        for (String module : MODULES) {
            String[] otherModulesInternals = MODULES.stream()
                    .filter(other -> !other.equals(module))
                    .flatMap(other -> java.util.stream.Stream.of(
                            ROOT + "." + other + ".api..",
                            ROOT + "." + other + ".domain..",
                            ROOT + "." + other + ".infrastructure.."))
                    .toArray(String[]::new);
            noClasses()
                    .that()
                    .resideInAPackage(ROOT + "." + module + "..")
                    .should()
                    .dependOnClassesThat()
                    .resideInAnyPackage(otherModulesInternals)
                    .because("modules call each other only through the other module's application package")
                    .check(classes);
        }
    }

    @ArchTest
    static final ArchRule controllers_do_not_touch_repositories = noClasses()
            .that()
            .resideInAPackage("..api..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..infrastructure..")
            .because("controllers go through application services");

    @ArchTest
    static final ArchRule domain_depends_on_no_other_layer = noClasses()
            .that()
            .resideInAPackage("..domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..api..", "..application..", "..infrastructure..")
            .because("rule X.1: domain is the innermost layer");

    @ArchTest
    static final ArchRule raw_data_access_only_in_infrastructure = noClasses()
            .that()
            .resideOutsideOfPackage("..infrastructure..")
            .should()
            .dependOnClassesThat()
            .belongToAnyOf(EntityManager.class, JdbcTemplate.class, NamedParameterJdbcTemplate.class, JdbcClient.class)
            .because("rule X.1: SQL and EntityManager access live in infrastructure, behind Spring Data repositories");

    @ArchTest
    static final ArchRule rest_controllers_live_in_api =
            classes().that().areAnnotatedWith(RestController.class).should().resideInAPackage("..api..");

    @ArchTest
    static final ArchRule entities_live_in_domain =
            classes().that().areAnnotatedWith(Entity.class).should().resideInAPackage("..domain..");

    @ArchTest
    static final ArchRule repositories_live_in_infrastructure =
            classes().that().areAssignableTo(Repository.class).should().resideInAPackage("..infrastructure..");

    @ArchTest
    static final ArchRule no_field_injection = NO_CLASSES_SHOULD_USE_FIELD_INJECTION;

    @ArchTest
    static final ArchRule no_java_util_logging = NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;

    @ArchTest
    static final ArchRule no_system_out = NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;

    // --- Q4 (001-auth): other modules learn who is looking through shared.web.Viewer -------------------------

    @ArchTest
    static final ArchRule spring_security_only_in_auth = noClasses()
            .that()
            .resideOutsideOfPackage(ROOT + ".auth..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("org.springframework.security..")
            .because("Q4: modules receive a shared.web.Viewer; only auth knows Spring Security");

    // --- Rule V.2: errors are mapped in one place ---------------------------------------------------------

    @ArchTest
    static final ArchRule controller_advice_only_in_shared_error = noClasses()
            .that()
            .resideOutsideOfPackage(ROOT + ".shared.error..")
            .should()
            .beMetaAnnotatedWith(ControllerAdvice.class)
            .because("rule V.2: GlobalExceptionHandler is the single place where exceptions become Problem Details");

    @ArchTest
    static final ArchRule exception_handlers_only_in_shared_error = noMethods()
            .that()
            .areDeclaredInClassesThat()
            .resideOutsideOfPackage(ROOT + ".shared.error..")
            .should()
            .beAnnotatedWith(ExceptionHandler.class)
            .because("rule V.2: GlobalExceptionHandler is the single place where exceptions become Problem Details");

    @ArchTest
    static final ArchRule no_response_status_exception = noClasses()
            .that()
            .resideOutsideOfPackage(ROOT + ".shared.error..")
            .should()
            .dependOnClassesThat()
            .areAssignableTo(ResponseStatusException.class)
            .because("rule V.3: throw the typed exceptions from shared.error instead");

    // --- Rule X: SOLID applied ------------------------------------------------------------------------------

    @ArchTest
    static final ArchRule services_take_at_most_five_dependencies = classes()
            .that()
            .areAnnotatedWith(Service.class)
            .should(haveAtMostConstructorParameters(5))
            .because("rule X.2: more than five collaborators means the service does more than one job");

    @ArchTest
    static final ArchRule transactional_classes_only_in_application = noClasses()
            .that()
            .resideOutsideOfPackage("..application..")
            .should()
            .beAnnotatedWith(Transactional.class)
            .because("rule X.3: transactions start in application services");

    @ArchTest
    static final ArchRule transactional_methods_only_in_application = noMethods()
            .that()
            .areDeclaredInClassesThat()
            .resideOutsideOfPackage("..application..")
            .should()
            .beAnnotatedWith(Transactional.class)
            .because("rule X.3: transactions start in application services");

    @ArchTest
    static final ArchRule only_spring_transactional = noClasses()
            .should()
            .dependOnClassesThat()
            .haveFullyQualifiedName("jakarta.transaction.Transactional")
            .because("rule X.3: use Spring's @Transactional so readOnly and propagation are available");

    @ArchTest
    static final ArchRule time_comes_from_an_injected_clock = noClasses()
            .should()
            .callMethod(Instant.class, "now")
            .orShould()
            .callMethod(LocalDateTime.class, "now")
            .orShould()
            .callMethod(LocalDate.class, "now")
            .orShould()
            .callMethod(OffsetDateTime.class, "now")
            .orShould()
            .callMethod(ZonedDateTime.class, "now")
            .orShould()
            .callMethod(System.class, "currentTimeMillis")
            .because("rule X.4: inject java.time.Clock so tests control time (Instant.now(clock) is fine)");

    @ArchTest
    static final ArchRule api_dtos_are_records = classes()
            .that()
            .haveNameMatching(".*\\.api\\..*(Request|Response)")
            .should()
            .beAssignableTo(Record.class)
            .because("rule X.5: request and response DTOs are immutable records");

    // --- Rule XIII.6: no retries in the backend request path ------------------------------------------------

    @ArchTest
    static final ArchRule no_retry_libraries = noClasses()
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("org.springframework.retry..", "io.github.resilience4j..")
            .because("rule XIII.6: a failed call returns its error; the backend does not retry in the request path");

    private static ArchCondition<JavaClass> haveAtMostConstructorParameters(int max) {
        return new ArchCondition<>("have at most " + max + " constructor parameters") {
            @Override
            public void check(JavaClass javaClass, ConditionEvents events) {
                for (JavaConstructor constructor : javaClass.getConstructors()) {
                    int count = constructor.getRawParameterTypes().size();
                    if (count > max) {
                        events.add(SimpleConditionEvent.violated(
                                constructor,
                                String.format(
                                        "%s takes %d constructor parameters (max %d)",
                                        javaClass.getName(), count, max)));
                    }
                }
            }
        };
    }
}
