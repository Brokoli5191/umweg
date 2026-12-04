package app.brokoli5191.umweg.core.design

import java.io.File

/** The repository root, passed to unit tests by the build (build-logic, configureTestRootDir). */
internal val repoRoot: File by lazy {
    File(checkNotNull(System.getProperty("umweg.rootDir")) { "system property umweg.rootDir is not set" })
}
