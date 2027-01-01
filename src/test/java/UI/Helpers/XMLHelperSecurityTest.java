package UI.Helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class XMLHelperSecurityTest {

    @TempDir
    Path dir;

    /** A message containing an external entity must not make the tool read local files (XXE). */
    @Test
    void externalEntitiesInMessagesAreNotResolved() throws Exception {
        Path secret = dir.resolve("secret.txt");
        Files.writeString(secret, "TOP-SECRET-CONTENT");
        String message = "<?xml version=\"1.0\"?>"
                + "<!DOCTYPE order [<!ENTITY leak SYSTEM \"" + secret.toUri() + "\">]>"
                + "<order><note>&leak;</note></order>";
        String formatted = XMLHelper.XMLStringFormat(message);
        assertFalse(formatted.contains("TOP-SECRET-CONTENT"), "The external entity was resolved: " + formatted);
    }

    @Test
    void ordinaryXmlIsStillRecognizedAndFormatted() {
        String message = "<order id=\"1\"><amount>12.50</amount></order>";
        assertTrue(XMLHelper.IsXML(message));
        String formatted = XMLHelper.XMLStringFormat(message);
        assertTrue(formatted.contains("<amount>12.50</amount>"));
        assertTrue(formatted.contains("\n"), "pretty printed");
        assertFalse(XMLHelper.IsXML("plain text message"));
    }

    /** Messages that are not XML are ordinary: nothing is written on the console. */
    @Test
    void contentThatIsNotXmlIsRefusedSilently() {
        PrintStream console = System.err;
        ByteArrayOutputStream written = new ByteArrayOutputStream();
        System.setErr(new PrintStream(written, true));
        try {
            for (String content : new String[]{null, "", "  ", "plain text", "{\"a\":1}", "<a><b></a>", "<"}) {
                assertFalse(XMLHelper.IsXML(content), "Taken as XML: " + content);
            }
            assertTrue(XMLHelper.IsXML("<a/>"));
        } finally {
            System.setErr(console);
        }
        assertEquals("", written.toString());
    }
}
