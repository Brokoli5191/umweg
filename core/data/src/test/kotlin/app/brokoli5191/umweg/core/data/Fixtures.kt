package app.brokoli5191.umweg.core.data

/** A recorded response from src/test/resources/fixtures. */
internal fun fixture(path: String): String =
    checkNotNull(object {}.javaClass.classLoader?.getResource("fixtures/$path")) { "no fixture $path" }.readText()
