package com.xchallenge.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;
import static com.tngtech.archunit.library.GeneralCodingRules.NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import jakarta.persistence.Entity;
import java.util.List;
import org.springframework.data.repository.Repository;
import org.springframework.web.bind.annotation.RestController;

/**
 * Golden rule III (modular monolith by feature) as executable checks. If one of these fails, fix the design,
 * do not relax the rule.
 */
@AnalyzeClasses(packages = "com.xchallenge", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    static final String ROOT = "com.xchallenge";
    static final List<String> MODULES = List.of("auth", "users", "tweets", "social", "timeline");

    @ArchTest
    static final ArchRule shared_depends_on_no_feature_module = noClasses()
            .that().resideInAPackage(ROOT + ".shared..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    MODULES.stream().map(m -> ROOT + "." + m + "..").toArray(String[]::new))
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
                    .that().resideInAPackage(ROOT + "." + module + "..")
                    .should().dependOnClassesThat().resideInAnyPackage(otherModulesInternals)
                    .because("modules call each other only through the other module's application package")
                    .check(classes);
        }
    }

    @ArchTest
    static final ArchRule controllers_do_not_touch_repositories = noClasses()
            .that().resideInAPackage("..api..")
            .should().dependOnClassesThat().resideInAPackage("..infrastructure..")
            .because("controllers go through application services");

    @ArchTest
    static final ArchRule domain_is_independent_of_api_and_application = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage("..api..", "..application..");

    @ArchTest
    static final ArchRule rest_controllers_live_in_api = classes()
            .that().areAnnotatedWith(RestController.class)
            .should().resideInAPackage("..api..");

    @ArchTest
    static final ArchRule entities_live_in_domain = classes()
            .that().areAnnotatedWith(Entity.class)
            .should().resideInAPackage("..domain..");

    @ArchTest
    static final ArchRule repositories_live_in_infrastructure = classes()
            .that().areAssignableTo(Repository.class)
            .should().resideInAPackage("..infrastructure..");

    @ArchTest
    static final ArchRule no_field_injection = NO_CLASSES_SHOULD_USE_FIELD_INJECTION;

    @ArchTest
    static final ArchRule no_java_util_logging = NO_CLASSES_SHOULD_USE_JAVA_UTIL_LOGGING;

    @ArchTest
    static final ArchRule no_system_out = NO_CLASSES_SHOULD_ACCESS_STANDARD_STREAMS;
}
