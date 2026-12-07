package app.brokoli5191.umweg.core.wander.poi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Test

/** An inscription flows (see [flowInscription]); the plaque's breaks stay where they mean something. */
class InscriptionFlowTest {
    // The tag of OpenStreetMap node 9233234967 as Overpass returned it: the plaque's rows as
    // newlines, most with a space before them.
    private val plaque = "כאן עמד בית כנסת שנבנה בשנת 1900 נהרס כליל הבדולה, מיז בחשון תרצ\"ט.\n" +
        "Hier stand eine um 1900 nach Plänen des \nArchitekten Jakob Gartner \nerbaute Synagoge, \n" +
        "zerstört in der \"Reichskristallnacht\" \nam 10.November 1938."

    @Test
    fun aPlaquesRowsFlowAsOneSentenceAfterTheLineInAnotherDirection() {
        assertEquals(
            "כאן עמד בית כנסת שנבנה בשנת 1900 נהרס כליל הבדולה, מיז בחשון תרצ\"ט.\n" +
                "Hier stand eine um 1900 nach Plänen des Architekten Jakob Gartner erbaute Synagoge, " +
                "zerstört in der \"Reichskristallnacht\" am 10.November 1938.",
            flowInscription(plaque),
        )
    }

    @Test
    fun theBreakBetweenTwoDirectionsStaysEvenWhereNoSentenceEnds() {
        // No full stop after the Hebrew line: the direction alone keeps the break.
        assertEquals("שלום עולם\nHallo Welt", flowInscription("שלום עולם \nHallo Welt"))
        assertEquals("Hallo Welt\nשלום עולם", flowInscription("Hallo Welt\nשלום עולם"))
        // Two Hebrew rows flow, as do digits between them.
        assertEquals("שלום עולם 1900 בית כנסת", flowInscription("שלום עולם\n1900\nבית כנסת"))
    }

    @Test
    fun aStumblingStonesLinesBecomeOneLine() {
        assertEquals("Hier wohnte Meta Wagner Jg. 1897 ermordet", flowInscription("Hier wohnte|Meta Wagner|Jg. 1897|ermordet"))
        assertEquals("Here lived Anna Roth born 1890", flowInscription("Here lived\nAnna Roth \n born 1890"))
    }

    @Test
    fun paragraphsStayAnEmptyLine() {
        assertEquals("Hier wohnte Anna\n\nErmordet 1942", flowInscription("|Hier wohnte | Anna || Ermordet|1942"))
        assertEquals("Hier wohnte Anna\n\nErmordet 1942", flowInscription("Hier wohnte\nAnna\n\n\nErmordet\n1942\n"))
        assertEquals("a b\n\nc d", flowInscription("a\nb\n \nc\nd"))
    }

    @Test
    fun aLineThatEndsASentenceKeepsItsBreak() {
        assertEquals("Er lebte hier.\nSie starb dort.", flowInscription("Er lebte hier.\nSie starb dort."))
        assertEquals("Wer war das?\nNiemand!\nWirklich…\nJa", flowInscription("Wer war das?|Niemand!|Wirklich…|Ja"))
        // A closing quote or bracket after the stop does not hide it.
        assertEquals("Er sagte „Nie.“\nDann ging er.", flowInscription("Er sagte „Nie.“\nDann ging er."))
        assertEquals("Er sagte \"Nie.\"\nDann (wirklich.)\nging er", flowInscription("Er sagte \"Nie.\" \nDann (wirklich.)\nging er"))
        // A comma or a colon does not end a sentence.
        assertEquals("Er lebte hier, sie dort: beide lange", flowInscription("Er lebte hier,\nsie dort:\nbeide lange"))
    }

    @Test
    fun windowsLineEndsAreLineEnds() {
        assertEquals("a b\n\nc", flowInscription("a\r\nb\r\n\r\nc"))
    }

    @Test
    fun onlyAnInscriptionFlows() {
        val extract = Text("Erster Absatz.\nZweiter\nAbsatz", "de")
        assertSame(extract, extract.flowed())
        assertEquals(Text("a b", "de", inscription = true), Text("a\nb", "de", inscription = true).flowed())
    }

    @Test
    fun anEmptyInscriptionStaysEmpty() {
        assertEquals("", flowInscription(" \n | \n"))
    }
}
