package com.fitness.procoach;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;

class ModulithArchitectureTest {

	private static final String BASE_PACKAGE = "com.fitness.procoach";

	private static final JavaClasses PRODUCTION_CLASSES = new ClassFileImporter()
			.withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
			.importPackages(BASE_PACKAGE);

	@Test
	void verifiesModuleBoundariesAndGeneratesDocumentation() {
		ApplicationModules modules = ApplicationModules.of(BASE_PACKAGE);
		modules.verify();

		assertThat(modules.stream().map(m -> m.getBasePackage().getLocalName()))
				.contains("security", "audit");

		new Documenter(modules)
				.writeModulesAsPlantUml()
				.writeIndividualModulesAsPlantUml();
	}

	@Test
	void domainPackagesMustNotDependOnSpringOrJpa() {
		noClasses()
				.that().resideInAPackage("..domain..")
				.and().haveSimpleNameNotEndingWith("package-info")
				.should().dependOnClassesThat()
				.resideInAnyPackage("org.springframework..", "jakarta.persistence..")
				.because("pacotes */domain devem ser puros e livres de Spring/JPA")
				.check(PRODUCTION_CLASSES);
	}

	@Test
	void modulesMustBeFreeOfCycles() {
		slices()
				.matching(BASE_PACKAGE + ".(*)..")
				.should().beFreeOfCycles()
				.because("módulos do monólito modular não podem formar ciclos")
				.check(PRODUCTION_CLASSES);
	}
}
