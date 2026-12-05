package com.maxgarfinkel.recipes.architecture;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.core.domain.properties.CanBeAnnotated.Predicates.annotatedWith;
import static com.tngtech.archunit.core.domain.properties.CanBeAnnotated.Predicates.metaAnnotatedWith;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTag;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.dependencies.SliceAssignment;
import com.tngtech.archunit.library.dependencies.SliceIdentifier;
import com.tngtech.archunit.library.freeze.FreezingArchRule;
import com.tngtech.archunit.library.freeze.ViolationLineMatcher;
import jakarta.persistence.Entity;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.repository.Repository;
import org.springframework.stereotype.Component;
import org.springframework.stereotype.Controller;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.RestController;

/**
 * The backend's intended structure (CLAUDE.md, "Architecture"), checked against the main classes. Runs under
 * {@code ./gradlew architectureTest} ({@code make check}), not {@code ./gradlew test}.
 *
 * <p>Rules wrapped in {@link FreezingArchRule#freeze} had violations when they were added (H7). Those violations are
 * recorded in {@code src/test/resources/archunit_store}; only new ones fail. Every other rule is a hard gate. Don't
 * freeze a new rule or add to the store: fix the violations instead.
 */
@ArchTag("architecture")
@AnalyzeClasses(packages = ArchitectureTest.BASE, importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    static final String BASE = "com.maxgarfinkel.recipes";

    private static final DescribedPredicate<? super JavaClass> CONTROLLERS = metaAnnotatedWith(Controller.class)
            .or(metaAnnotatedWith(ControllerAdvice.class))
            .as("controllers");

    private static final DescribedPredicate<? super JavaClass> SERVICES =
            annotatedWith(Service.class).or(annotatedWith(Component.class)).as("services and components");

    private static final DescribedPredicate<? super JavaClass> REPOSITORIES =
            assignableTo(Repository.class).as("Spring Data repositories");

    // ---- Layering ----------------------------------------------------------------------------------------------

    @ArchTest
    static final ArchRule layers = layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .layer("Controller")
            .definedBy(CONTROLLERS)
            .layer("Service")
            .definedBy(SERVICES)
            .layer("Repository")
            .definedBy(REPOSITORIES)
            .whereLayer("Controller")
            .mayNotBeAccessedByAnyLayer()
            .whereLayer("Service")
            .mayOnlyBeAccessedByLayers("Controller")
            .whereLayer("Repository")
            .mayOnlyBeAccessedByLayers("Service")
            .because("requests flow Controller -> Service -> Repository; controllers never reach a repository");

    @ArchTest
    static final ArchRule controllers_do_not_use_entities = noClasses()
            .that(CONTROLLERS)
            .should()
            .dependOnClassesThat()
            .areAnnotatedWith(Entity.class)
            .because("DTOs are the API contract: entities stay out of controller signatures and bodies");

    @ArchTest
    static final ArchRule services_and_repositories_do_not_use_http = noClasses()
            .that()
            .areAnnotatedWith(Service.class)
            .or()
            .areAssignableTo(Repository.class)
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                    "org.springframework.web.bind..",
                    "org.springframework.web.multipart..",
                    "org.springframework.web.servlet..",
                    "org.springframework.http..",
                    "jakarta.servlet..")
            .because("HTTP details stay in the controller layer");

    // ---- Package dependencies ----------------------------------------------------------------------------------

    @ArchTest
    static final ArchRule no_package_cycles = FreezingArchRule.freeze(slices().assignedFrom(new EachPackage())
                    .should()
                    .beFreeOfCycles()
                    .as("Packages (the root package included) should be free of cycles"))
            .associateViolationLinesVia(new SameCycle());

    // ---- Naming ------------------------------------------------------------------------------------------------

    @ArchTest
    static final ArchRule rest_controllers_are_named_controller =
            classes().that().areAnnotatedWith(RestController.class).should().haveSimpleNameEndingWith("Controller");

    @ArchTest
    static final ArchRule controller_named_classes_are_rest_controllers =
            classes().that().haveSimpleNameEndingWith("Controller").should().beAnnotatedWith(RestController.class);

    @ArchTest
    static final ArchRule services_are_named_service =
            classes().that().areAnnotatedWith(Service.class).should().haveSimpleNameEndingWith("Service");

    @ArchTest
    static final ArchRule service_named_classes_are_services =
            classes().that().haveSimpleNameEndingWith("Service").should().beAnnotatedWith(Service.class);

    @ArchTest
    static final ArchRule repositories_are_named_repository = classes()
            .that()
            .areAssignableTo(Repository.class)
            .should()
            .haveSimpleNameEndingWith("Repository")
            .andShould()
            .beInterfaces();

    @ArchTest
    static final ArchRule repository_named_classes_are_repositories =
            classes().that().haveSimpleNameEndingWith("Repository").should().beAssignableTo(Repository.class);

    @ArchTest
    static final ArchRule configurations_are_named_config =
            classes().that().areAnnotatedWith(Configuration.class).should().haveSimpleNameEndingWith("Config");

    @ArchTest
    static final ArchRule exceptions_are_named_exception = FreezingArchRule.freeze(classes()
            .that()
            .areAssignableTo(Throwable.class)
            .should()
            .haveSimpleNameEndingWith("Exception")
            .as("Exceptions should have names ending with 'Exception'"));

    /**
     * One slice per package under {@link #BASE}, the root package included ({@code (root)}), so a cycle between a
     * feature package and the shared root classes counts too.
     */
    static final class EachPackage implements SliceAssignment {

        @Override
        public SliceIdentifier getIdentifierOf(JavaClass javaClass) {
            String pkg = javaClass.getPackageName();
            if (pkg.equals(BASE)) {
                return SliceIdentifier.of("(root)");
            }
            if (pkg.startsWith(BASE + ".")) {
                return SliceIdentifier.of(pkg.substring(BASE.length() + 1));
            }
            return SliceIdentifier.ignore();
        }

        @Override
        public String getDescription() {
            return "each package under " + BASE + ", the root package included";
        }
    }

    /**
     * Matches a cycle by its path of slices only ("Cycle detected: Slice a -> Slice b -> Slice a"), not by the
     * dependencies listed under it. So a frozen cycle stays known while dependencies inside it are added or removed;
     * a cycle through a new path of packages is a new violation.
     */
    static final class SameCycle implements ViolationLineMatcher {

        private static final String DETAILS = "\\n\\s+1\\. Dependencies of ";

        @Override
        public boolean matches(String lineFromFirstViolation, String lineFromSecondViolation) {
            return cyclePath(lineFromFirstViolation).equals(cyclePath(lineFromSecondViolation));
        }

        private static String cyclePath(String violation) {
            return violation.split(DETAILS, 2)[0].replaceAll("\\s+", " ").trim();
        }
    }
}
