# Candidate verification

- Historical archive XML: 63 tests across 23 suites, no failures/errors/skips. Not a candidate run.
- Candidate: 53 Java source files parsed by JDK compiler API with Java 11 source settings, zero syntax errors. Parsing is not type checking.
- Candidate InputViewport independently compiled with `javac --release 11`; 11 assertions passed for identical dimensions, changes on each axis, flag change, null/invalid dimensions and defensive copying.
- Five additional JUnit test methods added (three viewport and two InputPipeline); full suite unexecuted in this environment.
- Gradle 8.10 wrapper download failed with UnknownHostException services.gradle.org. No current build, client FPS, Swing screenshot or actual RuneLite integration claimed.
- No new dependencies, no gameplay automation, no public publication.
