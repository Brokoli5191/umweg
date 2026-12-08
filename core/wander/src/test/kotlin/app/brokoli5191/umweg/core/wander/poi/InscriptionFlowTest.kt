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

    // The rules below were chosen against 673 real inscriptions; the texts are made up in the
    // shape of the real ones (the node numbers are those of the cases they stand for).

    @Test
    fun aDateAloneKeepsItsBreakBeforeACapital() {
        // A heading, its dates, then the text (node 8695312674): the dates are a row of their own.
        assertEquals(
            "Anna Roth 1757-1798\nHier stand die Druckerei der Familie",
            flowInscription("Anna Roth\n1757-1798\nHier stand die Druckerei\nder Familie"),
        )
        assertEquals("Hier wohnte 1870\nAnna Roth", flowInscription("Hier wohnte\n1870\nAnna Roth"))
        assertEquals("Hier wohnte 1870 – 1878\nAnna Roth", flowInscription("Hier wohnte\n1870 – 1878\nAnna Roth"))
        // Before a lowercase word, or after a line with letters, it flows as before.
        assertEquals("geboren 1897 in Wien", flowInscription("geboren\n1897\nin Wien"))
        assertEquals("Geboren 1897 Wien", flowInscription("Geboren 1897\nWien"))
        // Known to be wrong for the data (node 8645321928): a date between "wohnte" and a name is part of the sentence.
        assertEquals("In diesem Hause wohnte 1870-1878\nJohann Strauß", flowInscription("In diesem Hause wohnte\n1870-1878\nJohann Strauß"))
    }

    @Test
    fun aWordTheRowSplitIsJoinedWithoutASpace() {
        // Nodes 8695312674 and 9153304055.
        assertEquals("seine revolutionären Werke", flowInscription("seine revolutio-\nnären Werke"))
        assertEquals("in Sammelwohnungen gepfercht", flowInscription("in Sammel-\nwohnungen gepfercht"))
        assertEquals("in Sammelwohnungen gepfercht", flowInscription("in Sammel\u2010\nwohnungen gepfercht"))
        // Before a capital the hyphen is part of the word.
        assertEquals("der Balkan-Völker drucken", flowInscription("der Balkan-\nVölker drucken"))
        assertEquals("Hans-Peter Roth", flowInscription("Hans-\nPeter Roth"))
        // A hyphen after a digit, or before a digit, is a dash.
        assertEquals("1870- 1878", flowInscription("1870-\n1878"))
        assertEquals("Anna - 1878", flowInscription("Anna -\n1878"))
        // A direction change is still a break.
        assertEquals("Hallo Wel-\nשלום", flowInscription("Hallo Wel-\nשלום"))
    }

    @Test
    fun aLineWithTwoDirectionsTurnsAtItsLastLetter() {
        // Hebrew and German on one row (node 9276198109): the row ends in German, and the next is German.
        assertEquals("שלום עולם Hier stand eine Synagoge, zerstört", flowInscription("שלום עולם Hier stand\neine Synagoge,\nzerstört"))
        // A row that ends in Hebrew is followed by a break before German.
        assertEquals("Hier stand eine שלום עולם\nZerstört in der Nacht", flowInscription("Hier stand eine שלום עולם\nZerstört in der\nNacht"))
        // Digits after the last letter do not decide.
        assertEquals("שלום עולם 1938\nHier stand", flowInscription("שלום עולם 1938\nHier stand"))
    }

    @Test
    fun anAbbreviationDoesNotEndASentence() {
        // Node 9936999369: a title with a stop, then the name.
        assertEquals("Kaplan Dr. Heinrich Maier geb. 1908", flowInscription("Kaplan Dr.\nHeinrich Maier\ngeb. 1908"))
        assertEquals("Hier wohnte Anna M. Roth", flowInscription("Hier wohnte Anna M.\nRoth"))
        // A word of three letters, or one in lowercase, ends a sentence: "Ulm." and "es."
        assertEquals("Er lebte in Ulm.\nSie starb dort", flowInscription("Er lebte in Ulm.\nSie starb dort"))
        assertEquals("Er hat es.\nSie nicht", flowInscription("Er hat es.\nSie nicht"))
        assertEquals("Er lebte hier.\nSie starb dort", flowInscription("Er lebte hier.\nSie starb dort"))
        // The two-letter word has to stand alone: the end of "Name." is not an initial.
        assertEquals("Ein Hund.\nDann", flowInscription("Ein Hund.\nDann"))
        // A question or an exclamation mark after a capital is a sentence end.
        assertEquals("Wer ist Dr?\nNiemand", flowInscription("Wer ist Dr?\nNiemand"))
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
