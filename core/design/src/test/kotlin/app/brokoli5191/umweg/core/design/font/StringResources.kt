package app.brokoli5191.umweg.core.design.font

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element

/** One shipped `values[-qualifier]/strings.xml`; [qualifier] is the folder suffix, e.g. "" or "-de-rAT". */
internal class StringResourceFile(val file: File, val relativePath: String, val qualifier: String) {
    /** Resource name to the text as shown on screen (escapes resolved, format arguments removed). */
    val strings: Map<String, String> by lazy { parse(file) }

    /** The language part of the qualifier ("-de-rAT" → "-de", "-b+sr+Latn" → "-sr"), or "". */
    val languageQualifier: String
        get() = qualifier.removePrefix("-").removePrefix("b+").split('-', '+').first()
            .let { if (it.isEmpty()) "" else "-$it" }

    private fun parse(file: File): Map<String, String> {
        val doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val result = linkedMapOf<String, String>()
        val root = doc.documentElement
        val children = root.childNodes
        for (i in 0 until children.length) {
            val element = children.item(i) as? Element ?: continue
            val name = element.getAttribute("name")
            when (element.tagName) {
                "string" -> result[name] = displayText(element.textContent)
                "plurals", "string-array" -> {
                    val items = element.getElementsByTagName("item")
                    for (j in 0 until items.length) {
                        val item = items.item(j) as Element
                        val key = item.getAttribute("quantity").ifEmpty { j.toString() }
                        result["$name[$key]"] = displayText(item.textContent)
                    }
                }
            }
        }
        return result
    }

    companion object {
        private val FORMAT_ARGUMENT = Regex("""%(\d+\$)?[-#+ 0,(<]*\d*(\.\d+)?[a-zA-Z]""")

        /** Every `values[-qualifier]/strings.xml` under a module's `src/main/res`. */
        fun findAll(root: File): List<StringResourceFile> =
            root.walkTopDown()
                .onEnter { it.name != "build" && !it.name.startsWith(".") }
                .filter { it.name == "strings.xml" && it.parentFile?.name?.startsWith("values") == true }
                .filter { it.parentFile?.parentFile?.invariantSeparatorsPath?.endsWith("src/main/res") == true }
                .map {
                    StringResourceFile(
                        file = it,
                        relativePath = it.relativeTo(root).invariantSeparatorsPath,
                        qualifier = it.parentFile!!.name.removePrefix("values"),
                    )
                }
                .sortedBy { it.relativePath }
                .toList()

        /** Resolves Android string escapes, drops quoting and format arguments. */
        fun displayText(raw: String): String {
            val out = StringBuilder()
            var i = 0
            while (i < raw.length) {
                val c = raw[i]
                when {
                    c == '\\' && i + 1 < raw.length -> {
                        val next = raw[i + 1]
                        when (next) {
                            'n' -> out.append('\n')
                            't' -> out.append('\t')
                            'u' -> {
                                out.append(raw.substring(i + 2, i + 6).toInt(16).toChar())
                                i += 4
                            }
                            else -> out.append(next)
                        }
                        i += 2
                    }
                    c == '"' -> i++ // quoting, not shown
                    else -> {
                        out.append(c)
                        i++
                    }
                }
            }
            return FORMAT_ARGUMENT.replace(out.toString().replace("%%", "\u0000"), "").replace('\u0000', '%')
        }
    }
}
