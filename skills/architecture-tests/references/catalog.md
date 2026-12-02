# Rule catalog

Each rule group is one file in `../rules/`, depends only on its tool (`presets` also on the groups it combines), and is tested in
github.com/barbulescu/archtests against passing and failing fixtures.

**ArchUnit** reads compiled bytecode: its rules cover Java **and** Kotlin.
**Konsist** reads Kotlin source: use it for Kotlin-only concepts (`val`/`var`, imports, file layout).
**detekt** is static analysis on Kotlin source: its fragments give feedback in the IDE and before the tests run.

**Every rule takes a root package** (e.g. `com.acme.shop`) and checks only that package and its sub-packages.
All other package parameters are **relative to the root**: `"web"` means `com.acme.shop.web` and everything below
it, `"domain.model"` means `com.acme.shop.domain.model..`, and `""` means the root package itself. Code outside
the root (generated code, a vendored library, another module's packages on the classpath) is never reported.

## Overview

| Id | Tool | File | Catches | Recommend when |
|---|---|---|---|---|
| `presets` | ArchUnit | `java/PresetRules.java` | everything the rules it combines catch, in one test | a new or small project whose packages follow the conventional names; needs the files of the groups it combines |
| `baseline` | ArchUnit | `java/BaselineRules.java` | nothing itself: records a rule's existing violations so only new ones fail | a rule has violations the user wants to fix later (step 6) |
| `layers` | ArchUnit | `java/LayeredArchitectureRules.java` | web, application, domain and infrastructure packages depending in the wrong direction | packages named like web/application/domain/infrastructure exist |
| `hexagonal` | ArchUnit | `java/HexagonalArchitectureRules.java` | domain depending outwards, adapters depending on each other | `adapter(s)`/`port(s)` packages, or `domain.model` + `domain.service` |
| `cycles` | ArchUnit | `java/CycleRules.java` | dependency cycles between the top-level packages | always (two or more top-level packages) |
| `coding` | ArchUnit | `java/CodingRules.java` | `System.out`, java.util.logging, generic exceptions, Joda-Time, field injection | always; pick the individual methods that fit (see below) |
| `naming` | ArchUnit | `java/NamingRules.java` | a class whose suffix promises a role living in the wrong package | a suffix convention (`Controller`, `Repository`, …) is used consistently |
| `test-presence` | ArchUnit | `java/TestPresenceRules.java` | a class of a kind that must be tested having no `<Name>Test` | a class kind that should always have its own test (`UseCase`, `Service`) |
| `spring` | ArchUnit | `java/SpringRules.java` | controllers using repositories, `@Transactional` outside services | Spring is a dependency |
| `kotlin-immutability` | Konsist | `kotlin/ImmutabilityRules.kt.txt` | `var` and mutable collection properties in e.g. the domain | Kotlin domain/model package with data classes |
| `kotlin-framework-free` | Konsist | `kotlin/FrameworkFreeRules.kt.txt` | framework imports in e.g. the domain | Kotlin domain package in a project that uses a framework |
| `kotlin-file-layout` | Konsist | `kotlin/FileLayoutRules.kt.txt` | a file with one class not named after it | Kotlin project (optional, a convention rule) |
| `detekt-domain-imports` | detekt | `detekt/domain-imports.yml` | domain files importing frameworks or outer layers | Kotlin + Gradle, and detekt used or welcome |

## Details

### `presets`

```java
PresetRules.layeredApplication("com.acme.shop")         // layers (default names), cycles, no System.out, no JUL
PresetRules.springLayeredApplication("com.acme.shop")   // + no field injection, controllers without repositories,
                                                        //   @Transactional only in application
PresetRules.hexagonalApplication("com.acme.shop", Map.of("rest", "adapter.rest"))       // hexagonal instead of layers
PresetRules.springHexagonalApplication("com.acme.shop", Map.of("rest", "adapter.rest"))
```

One rule combining the rules most projects of that kind start with, checked by one test method. The javadoc of
each method lists the calls it combines. Recommend it instead of the separate rules when the project uses the
conventional package names (`web`/`application`/`domain`/`infrastructure`, or `domain.model`/`domain.service`/
`application`/adapters) and the user wants a quick start; recommend the separate rules when parameters differ,
when only some of the rules fit, or when existing violations should get separate baselines.
Copy `LayeredArchitectureRules`/`HexagonalArchitectureRules`, `CycleRules`, `CodingRules` and `SpringRules` with it:
it calls them.

### `baseline`

```java
BaselineRules.frozen(CycleRules.noCyclesBetweenTopLevelPackages("com.acme.shop")).check(PRODUCTION);
```

ArchUnit's `FreezingArchRule`, configured so it needs no `archunit.properties`: the first run records the rule's
violations in `archunit_store/` (commit it) and passes, later runs fail only on new violations, and fixed ones
leave the store. Settings in `archunit.properties` or `-Darchunit.freeze...` still win. The store is keyed by the
rule text: a changed text starts a new record. Re-recording on purpose is `-Darchunit.freeze.refreeze=true`, which
Gradle passes to the tests only when the build forwards it (see `build-setup.md`).

### `layers`

```java
LayeredArchitectureRules.webApplicationDomainInfrastructure("com.acme.shop")   // web, application, domain, infrastructure
LayeredArchitectureRules.webApplicationDomainInfrastructure("com.acme.shop", "api", "usecase", "model", "persistence")
```

Web may use application and domain; application may use domain; infrastructure implements domain ports; nothing
uses web or infrastructure. A class outside every layer (the main class, a Spring `@Configuration` in the base
package) is the composition root and may use everything. For a different layering, start from
`LayeredArchitectureRules.layers()` and add `.layer(...).definedBy("com.acme.shop.x..")`/`.whereLayer(...)` calls
in the test; layers defined below the root package limit the rule to it.
Parameters: the root package and the four layer sub-packages, which default to the conventional names. The rule text (with `because`) is stable: frozen baselines depend on it.

### `hexagonal`

```java
HexagonalArchitectureRules.hexagonal("com.acme.shop",   // domain.model, domain.service, application
        Map.of("rest", "adapter.rest", "persistence", "adapter.persistence"))
HexagonalArchitectureRules.hexagonal("com.acme.shop", "core.model", "core.service", "app", Map.of(...))
```

Parameters: the root package; domain model, domain service and application sub-packages, which default to
`domain.model`, `domain.service` and `application`; one entry per adapter. Empty layers are allowed.
Do not select together with `layers` for the same packages.

### `cycles`

```java
CycleRules.noCyclesBetweenTopLevelPackages("com.acme.shop")
```

Parameter: the root package. Each direct sub-package (with everything below it) is a slice.

### `coding`

| Method | Recommend |
|---|---|
| `noStandardStreams()` | always, except CLI tools that print on purpose |
| `noJavaUtilLogging()` | when the project uses SLF4J/Log4j/Logback |
| `noGenericExceptions()` | optional: noisy in older code bases, a good candidate for a baseline |
| `noJodaTime()` | only if Joda-Time is (or was) a dependency |
| `noFieldInjection()` | when a DI framework (Spring, Jakarta, Micronaut) is used |

Each method takes the root package, e.g. `CodingRules.noStandardStreams("com.acme.shop")`. One test method per
selected method.

### `naming`

```java
NamingRules.classesWithSuffixResideIn("com.acme.shop", "Controller", "web")
```

Parameters: root package, suffix and sub-package. One test method per convention. Fails when no class has the suffix (catches typos).

### `test-presence`

```java
TestPresenceRules.classesHaveATestClass("com.acme.shop", "application", "UseCase", PRODUCTION_AND_TESTS)
```

Checks that `FooUseCase` has a class named `FooUseCaseTest` (any package), not what that test does.
Must be checked against classes imported **including** tests (`PRODUCTION_AND_TESTS` in the template).
Fails when nothing matches (catches a wrong package or suffix).

### `spring`

```java
SpringRules.controllersDoNotAccessRepositories("com.acme.shop")
SpringRules.transactionalOnlyIn("com.acme.shop", "service")
```

Annotations are matched by name; no Spring dependency is needed to compile. Passes when nothing matches.
For field injection use `coding`'s `noFieldInjection()`.

### `kotlin-immutability`

```kotlin
ImmutabilityRules.assertImmutable(production, "com.acme.shop", "domain")
```

No `var`, no `Mutable*`/`ArrayList`/`HashMap`-style types, no `mutableListOf()`-style initialisers, in top-level,
constructor, class, object and interface properties of the package. Local variables are fine.
Existing offenders: `@Suppress("konsist.kotlin-immutability")`. Every Konsist rule has such an id (`RULE_ID`), also
shown in its failure message; pass `testName` to tell several uses of a rule apart.

### `kotlin-framework-free`

```kotlin
FrameworkFreeRules.assertNoImports(production, "com.acme.shop", "domain")                   // common frameworks
FrameworkFreeRules.assertNoImports(production, "com.acme.shop", "domain", listOf("org.springframework."))
```

Reported per import with file and line.

### `kotlin-file-layout`

```kotlin
FileLayoutRules.assertSingleDeclarationFilesAreNamedAfterIt(production, "com.acme.shop")
```

Kotlin coding convention. Files with several top-level classes are ignored.

### `detekt-domain-imports`

A `ForbiddenImport` configuration limited to the domain package below the root package. Merge into `detekt.yml`
(see `build-setup.md`) and replace the example root `com.acme.shop` in both lines marked `EDIT`; detekt reports
nothing for a line left unchanged, so check that no `acme` remains: as a directory path in
`includes` (detekt matches file paths; Kotlin projects may omit the root package from their directories, so use the
real source path) and as a package in `forbiddenPatterns`. detekt has one `ForbiddenImport` configuration per project, so merge with an existing one.
Gradle only: detekt has no official Maven plugin. Overlaps with `layers` and `kotlin-framework-free` on purpose:
detekt reports in the IDE and pre-commit, the tests are the safety net in CI.
