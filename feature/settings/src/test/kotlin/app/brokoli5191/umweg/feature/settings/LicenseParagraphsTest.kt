package app.brokoli5191.umweg.feature.settings

import app.brokoli5191.umweg.feature.settings.LicenseParagraph.Body
import app.brokoli5191.umweg.feature.settings.LicenseParagraph.Heading
import app.brokoli5191.umweg.feature.settings.LicenseParagraph.Rule
import org.junit.Assert.assertEquals
import org.junit.Test

class LicenseParagraphsTest {
    @Test
    fun linesWrappedAtEightyColumnsJoinAndBlankLinesPartParagraphs() {
        val text = "Redistribution and use in source and binary forms, with or without\r\n" +
            "modification, are permitted.\r\n" +
            "  \r\n" +
            "    THIS SOFTWARE IS PROVIDED\n" +
            "    \"AS IS\".\n"
        assertEquals(
            listOf(
                Body("Redistribution and use in source and binary forms, with or without modification, are permitted."),
                Body("THIS SOFTWARE IS PROVIDED \"AS IS\"."),
            ),
            licenseParagraphs(text),
        )
    }

    @Test
    fun listItemsKeepALineOfTheirOwn() {
        val text = """
            met:
            * Redistributions of source code must retain the above copyright
              notice.
            * Redistributions in binary form must reproduce the above
              copyright notice.
            (a) You must give any other recipients a copy;
            2. Grant of Copyright License.
        """.trimIndent()
        assertEquals(
            listOf(
                Body(
                    "met:\n" +
                        "* Redistributions of source code must retain the above copyright notice.\n" +
                        "* Redistributions in binary form must reproduce the above copyright notice.\n" +
                        "(a) You must give any other recipients a copy;\n" +
                        "2. Grant of Copyright License.",
                ),
            ),
            licenseParagraphs(text),
        )
    }

    @Test
    fun markdownHeadingsRulesAndLinksAreReadAndCodeFencesLeftOut() {
        val text = """
            ### [kdbush.hpp](https://github.com/mourner/kdbush.hpp) by Vladimir Agafonkin

            ```
            Copyright (c) 2016, Vladimir Agafonkin
            ```

            ---

            License: [The Apache Software License, Version 2.0](http://www.apache.org/licenses/LICENSE-2.0.txt)
            ## Kotlin ##
        """.trimIndent()
        assertEquals(
            listOf(
                Heading("kdbush.hpp by Vladimir Agafonkin"),
                Body("Copyright (c) 2016, Vladimir Agafonkin"),
                Rule,
                Body("License: The Apache Software License, Version 2.0"),
                Heading("Kotlin"),
            ),
            licenseParagraphs(text),
        )
    }

    @Test
    fun aTextOfWhiteSpaceHasNoParagraphs() {
        assertEquals(emptyList<LicenseParagraph>(), licenseParagraphs(" \n\n\t\n"))
    }
}
