package app.brokoli5191.umweg

import java.io.File

/** The repository root, passed to unit tests by the build (build-logic, configureTestRootDir). */
internal val repoRoot: File by lazy {
    File(checkNotNull(System.getProperty("umweg.rootDir")) { "system property umweg.rootDir is not set" })
}

/** The modules with screens. */
internal val uiModules = listOf("app", "core/design", "feature/plan", "feature/navigate", "feature/settings")

/** The Kotlin sources of the app itself, not of its tests, in the [uiModules]. */
internal fun uiSources(): List<File> =
    uiModules.flatMap { module ->
        repoRoot.resolve("$module/src/main").walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
    }

/** Where [file] is, from the repository root, with a line number. */
internal fun where(file: File, line: Int): String = "${file.relativeTo(repoRoot).invariantSeparatorsPath}:$line"
