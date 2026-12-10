# FotoLapor Selected Dependency License Audit

**Scope:** the resolved Android app debug runtime, unit-test runtime, and Android-test runtime dependency graphs in the current POC. This records declared artifact-license evidence; it is not legal advice, release clearance, or an audit of Gradle build plugins or unselected engine candidates.

## Reproducible graph evidence

Gradle dependency reports were generated from the repository with the project wrapper:

- `gradlew.bat :app:dependencies --configuration debugRuntimeClasspath --no-daemon` — exit 0; raw output: `test-results/gate-2/template-review-20261106/runtime-dependency-tree.txt`.
- `gradlew.bat :app:dependencies --configuration debugUnitTestRuntimeClasspath --no-daemon` — exit 0.
- `gradlew.bat :app:dependencies --configuration debugAndroidTestRuntimeClasspath --no-daemon` — exit 0.
- The two test configurations are retained in `test-results/gate-2/template-review-20261106/test-dependency-trees.txt`.

The resolved reports contain 105 unique versioned coordinates in `debugRuntimeClasspath`, 108 in `debugUnitTestRuntimeClasspath`, and 113 in `debugAndroidTestRuntimeClasspath`. Counts are graph coordinates, not a claim that every coordinate is a packaged JAR; Gradle platform/BOM metadata and constraint components are present in the reports. Cached artifact POM license declarations were checked against these resolved graphs.

| Configuration | Coordinates | POM license declarations | POM metadata exceptions | Findings |
|---|---:|---:|---|---|
| `debugRuntimeClasspath` | 105 | 104 | `com.google.guava:listenablefuture:1.0` | All declared POM license entries in this graph are Apache License 2.0. The exception's artifact metadata identifies Apache 2.0; the Guava upstream repository also carries Apache 2.0. |
| `debugUnitTestRuntimeClasspath` | 108 | 106 | `listenablefuture:1.0`; `org.hamcrest:hamcrest-core:1.3` | In addition to the runtime findings, JUnit 4.13.2 declares EPL 1.0; XPP3 1.1.4c declares scoped licenses (below). Hamcrest 1.3's upstream license is BSD. |
| `debugAndroidTestRuntimeClasspath` | 113 | 109 | `listenablefuture:1.0`; `hamcrest-core:1.3`; `hamcrest-integration:1.3`; `hamcrest-library:1.3` | The three Hamcrest 1.3 artifacts carry the same BSD license text in their JARs/upstream release; test-only graph. |

## Scoped and missing metadata

- `com.google.guava:listenablefuture:1.0`: its Maven POM has no `<licenses>` element. Sonatype Central's artifact record states Apache Software License 2.0, and Google's Guava upstream repository `LICENSE` is Apache License 2.0. Sources: [Central artifact record](https://central.sonatype.com/artifact/com.google.guava/listenablefuture/1.0), [Guava upstream LICENSE](https://raw.githubusercontent.com/google/guava/master/LICENSE).
- `org.hamcrest` 1.3: the relevant POMs omit license metadata. The `hamcrest-core`, `hamcrest-integration`, and `hamcrest-library` JARs were checked for their embedded `LICENSE.txt`; the text matches the upstream 1.3 release [BSD license](https://raw.githubusercontent.com/hamcrest/JavaHamcrest/hamcrest-java-1.3/LICENSE.txt). These are test graph dependencies.
- `junit:junit:4.13.2`: its published Maven POM explicitly declares Eclipse Public License 1.0, URL `https://www.eclipse.org/legal/epl-v10.html`; it is test-only. Source: [JUnit 4.13.2 POM](https://repo.maven.apache.org/maven2/junit/junit/4.13.2/junit-4.13.2.pom).
- `xpp3:xpp3:1.1.4c`: its POM explicitly scopes Indiana University Extreme! Lab Software License 1.1.1 to XPP3 classes, Public Domain to XmlPull API classes in `org.xmlpull.v1`, and Apache Software License 1.1 to `javax.xml.namespace.QName`. It is test-only. Source: [XPP3 1.1.4c POM](https://repo.maven.apache.org/maven2/xpp3/xpp3/1.1.4c/xpp3-1.1.4c.pom).

## Engine candidate boundary

Apache POI, poi-tl, and docx4j are not dependencies in the selected app or test configurations above. Their isolated compatibility probes are not part of the application dependency graph and are not covered by this report. Before adopting any candidate, audit its complete resolved transitive graph, redistribution notices, Android packaging, and license obligations for the exact selected version.

## Result and limitations

No POM-declared license other than Apache 2.0 was observed in the selected app runtime graph; the single missing Guava POM entry was cross-checked as Apache 2.0 using the sources above. The test graphs include EPL 1.0, BSD, Indiana University Extreme! Lab 1.1.1, Public Domain, and Apache 1.1 components as scoped above. This is not a binary-wide license scanner, does not establish complete NOTICE/copyright compliance, and does not constitute legal approval for publication. Re-run against release runtime and any changed dependency graph before release.
