package com.helixcart.architecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;

/**
 * Automated enforcement of HelixCart modular-monolith and clean-architecture
 * boundaries defined in {@code .rules/module-boundary-rules.md}.
 */
@AnalyzeClasses(packages = "com.helixcart", importOptions = ImportOption.DoNotIncludeTests.class)
class ModuleArchitectureTest {

    @ArchTest
    static final ArchRule domain_must_not_depend_on_frameworks = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "org.springframework..",
                    "jakarta.persistence..",
                    "jakarta.servlet..",
                    "org.hibernate..",
                    "io.swagger..");

    @ArchTest
    static final ArchRule domain_must_not_depend_on_outer_layers = noClasses()
            .that().resideInAPackage("..domain..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..application..",
                    "..infrastructure..",
                    "..api..");

    @ArchTest
    static final ArchRule application_must_not_depend_on_infrastructure_or_api = noClasses()
            .that().resideInAPackage("..application..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "..infrastructure..",
                    "..api..");

    @ArchTest
    static final ArchRule api_must_not_depend_on_infrastructure = noClasses()
            .that().resideInAPackage("..api..")
            .should().dependOnClassesThat().resideInAnyPackage("..infrastructure..");

    @ArchTest
    static final ArchRule catalog_must_not_depend_on_other_domain_modules = noClasses()
            .that().resideInAPackage("com.helixcart.catalog..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.helixcart.inventory..",
                    "com.helixcart.order..",
                    "com.helixcart.auth..");

    @ArchTest
    static final ArchRule auth_must_not_depend_on_other_domain_modules = noClasses()
            .that().resideInAPackage("com.helixcart.auth..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.helixcart.catalog..",
                    "com.helixcart.inventory..",
                    "com.helixcart.order..");

    @ArchTest
    static final ArchRule inventory_must_not_access_catalog_internals_or_order = noClasses()
            .that().resideInAPackage("com.helixcart.inventory..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.helixcart.catalog.infrastructure..",
                    "com.helixcart.catalog.api..",
                    "com.helixcart.order..");

    @ArchTest
    static final ArchRule order_must_not_access_other_module_internals = noClasses()
            .that().resideInAPackage("com.helixcart.order..")
            .should().dependOnClassesThat().resideInAnyPackage(
                    "com.helixcart.catalog.infrastructure..",
                    "com.helixcart.catalog.api..",
                    "com.helixcart.inventory.infrastructure..",
                    "com.helixcart.inventory.api..",
                    "com.helixcart.auth.infrastructure..",
                    "com.helixcart.auth.api..");
}
