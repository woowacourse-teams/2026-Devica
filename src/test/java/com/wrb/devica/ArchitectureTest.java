package com.wrb.devica;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.belongToAnyOf;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import com.wrb.devica.common.BaseTimeEntity;
import com.wrb.devica.common.QBaseTimeEntity;
import com.wrb.devica.common.exception.BusinessErrorCode;
import com.wrb.devica.common.exception.BusinessException;
import com.wrb.devica.common.exception.ErrorCode;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

class ArchitectureTest {

    private static final String BASE = "com.wrb.devica";

    private static final Map<String, List<String>> ALLOWED_MODULES = Map.of(
        "category", List.of(),
        "purpose", List.of("category"),
        "product", List.of("category"),
        "board", List.of("category", "purpose"),
        "faq", List.of("category", "purpose"),
        "recommendation", List.of("category", "purpose", "product")
    );

    private static final List<String> RECOMMENDATION_DOMAIN = List.of("survey", "judgement", "spec", "definition");

    private static final JavaClasses CLASSES = new ClassFileImporter()
        .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
        .importPackages(BASE);

    @Test
    void 계층은_presentation_application_domain_infrastructure_방향으로만_참조한다() {
        layeredArchitecture()
            .consideringOnlyDependenciesInLayers()
            .layer("presentation").definedBy(BASE + "..presentation..")
            .layer("application").definedBy(BASE + "..application..")
            .layer("domain").definedBy(BASE + "..domain..")
            .layer("infrastructure").definedBy(BASE + "..infrastructure..")
            .whereLayer("presentation").mayNotBeAccessedByAnyLayer()
            .whereLayer("infrastructure").mayNotBeAccessedByAnyLayer()
            .whereLayer("application").mayOnlyBeAccessedByLayers("presentation", "infrastructure")
            .whereLayer("domain").mayOnlyBeAccessedByLayers("presentation", "application", "infrastructure")
            .ensureAllClassesAreContainedInArchitectureIgnoring(BASE, BASE + ".common..")
            .check(CLASSES);
    }

    @Test
    void 최상위_패키지는_common_과_허용_관계를_정한_도메인_모듈뿐이다() {
        String[] packages = Stream.concat(Stream.of(BASE, BASE + ".common.."),
                ALLOWED_MODULES.keySet().stream().map(module -> BASE + "." + module + ".."))
            .toArray(String[]::new);

        classes().should().resideInAnyPackage(packages)
            .check(CLASSES);
    }

    @ParameterizedTest
    @MethodSource("modules")
    void 도메인_모듈은_허용한_모듈만_참조한다(String module) {
        String[] forbidden = ALLOWED_MODULES.keySet().stream()
            .filter(other -> !other.equals(module) && !ALLOWED_MODULES.get(module).contains(other))
            .map(other -> BASE + "." + other + "..")
            .toArray(String[]::new);

        noClasses().that().resideInAPackage(BASE + "." + module + "..")
            .should().dependOnClassesThat().resideInAnyPackage(forbidden)
            .check(CLASSES);
    }

    static Stream<String> modules() {
        return ALLOWED_MODULES.keySet().stream();
    }

    @Test
    void common_은_도메인_모듈을_참조하지_않는다() {
        String[] modules = ALLOWED_MODULES.keySet().stream()
            .map(module -> BASE + "." + module + "..")
            .toArray(String[]::new);

        noClasses().that().resideInAPackage(BASE + ".common..")
            .should().dependOnClassesThat().resideInAnyPackage(modules)
            .check(CLASSES);
    }

    @Test
    void domain_계층은_common_중_엔티티_기반과_비즈니스_예외만_참조한다() {
        noClasses().that().resideInAPackage(BASE + "..domain..")
            .should().dependOnClassesThat(resideInAPackage(BASE + ".common..")
                .and(not(belongToAnyOf(BaseTimeEntity.class, QBaseTimeEntity.class, BusinessException.class,
                    ErrorCode.class, BusinessErrorCode.class))))
            .check(CLASSES);
    }

    @Test
    void 제품_추천_domain_은_survey_judgement_spec_definition_방향으로만_참조한다() {
        for (int i = 0; i < RECOMMENDATION_DOMAIN.size() - 1; i++) {
            String[] upper = RECOMMENDATION_DOMAIN.subList(i + 1, RECOMMENDATION_DOMAIN.size()).stream()
                .map(name -> BASE + ".recommendation.domain." + name + "..")
                .toArray(String[]::new);

            noClasses().that().resideInAPackage(BASE + ".recommendation.domain." + RECOMMENDATION_DOMAIN.get(i) + "..")
                .should().dependOnClassesThat().resideInAnyPackage(upper)
                .check(CLASSES);
        }
    }
}
