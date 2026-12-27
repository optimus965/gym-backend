package com.gymdesk.architecture;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import org.springframework.web.bind.annotation.RestController;

/**
 * Enforces the module/layer boundaries described in CLAUDE.md §3 against the actual
 * package structure (not an idealised one).
 *
 * <p>The feature slices are now free of cycles (see {@link #featureSlicesAreFreeOfCycles}).
 * The former {@code identity} ↔ {@code authorization} cycle was broken by the
 * {@code UserDirectory} SPI (identity implements it; authorization no longer depends on
 * identity), and {@code authorization} ↔ {@code organizations} by the {@code BranchDirectory}
 * SPI — so the dependency edges now run one way only.
 */
@AnalyzeClasses(packages = "com.gymdesk", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

    /**
     * No circular dependencies between feature slices (CLAUDE.md §3). Cross-module needs are
     * satisfied through one-directional SPIs (e.g. {@code UserDirectory}, {@code BranchDirectory},
     * {@code OrganizationQueries}) rather than mutual references.
     */
    @ArchTest
    static final ArchRule featureSlicesAreFreeOfCycles =
            slices().matching("com.gymdesk.(*)..").should().beFreeOfCycles();

    /** The domain layer owns policies/invariants and must stay independent of HTTP. */
    @ArchTest
    static final ArchRule domainIsIndependentOfWeb = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage("org.springframework.web..", "jakarta.servlet..");

    /** Domain must not depend on the API (controllers / request-response DTOs). */
    @ArchTest
    static final ArchRule domainDoesNotDependOnApi = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAPackage("..api..");

    /** JPA stays out of the web layer: no persistence annotations/types leak into api. */
    @ArchTest
    static final ArchRule apiIsFreeOfJpa = noClasses()
            .that().resideInAPackage("..api..")
            .should().dependOnClassesThat().resideInAnyPackage("jakarta.persistence..", "org.springframework.data..");

    /**
     * {@code shared} is narrowly owned cross-cutting infrastructure; it must never depend
     * on a feature module (prevents the shared package becoming a dumping ground).
     */
    @ArchTest
    static final ArchRule sharedDoesNotDependOnFeatures = noClasses()
            .that().resideInAPackage("com.gymdesk.shared..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.gymdesk.members..", "com.gymdesk.memberships..", "com.gymdesk.payments..",
                    "com.gymdesk.attendance..", "com.gymdesk.reports..", "com.gymdesk.organizations..",
                    "com.gymdesk.plans..", "com.gymdesk.authorization..", "com.gymdesk.identity..");

    /** Controllers are entry points: no production class may depend on a @RestController. */
    @ArchTest
    static final ArchRule controllersAreNotDependedUpon = noClasses()
            .should().dependOnClassesThat().areAnnotatedWith(RestController.class);
}
