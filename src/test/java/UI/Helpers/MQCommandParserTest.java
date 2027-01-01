package UI.Helpers;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import UI.Models.MQOuput.MQOuputModel;
import UI.Models.MQOuput.MQOutputQueueModel;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MQCommandParserTest {

    @Test
    void readsTheFormatOfDmpmqcfg() {
        MQOuputModel model = MQCommandParser.Parse("""
                *******
                * Queue manager name: QM1 
                *******
                ALTER QMGR +
                   DESCR(' ')
                DEFINE QLOCAL('APP.IN') +
                   DESCR('Orders (new), it''s ok') +
                *  ALTDATE(2026-11-12) +
                   MAXDEPTH(5000) +
                   NOTRIGGER +
                   HARDENBO +
                   REPLACE
                DEFINE QREMOTE('TO.B') RNAME('X') RQMNAME('QMB') XMITQ('QMB') REPLACE
                DEFINE CHANNEL('A.B') CHLTYPE(SDR) +
                   CONNAME('host(1414),other(1415)') +
                   REPLACE
                SET CHLAUTH('*') TYPE(BLOCKUSER) USERLIST('*MQADMIN')
                DEFINE LISTENER('L1') TRPTYPE(TCP) PORT(1414)
                """);
        assertEquals(2, model.queueModelList.size());
        MQOutputQueueModel queue = model.queueModelList.get(0);
        assertEquals("QM1", queue.QMGR);
        assertEquals("APP.IN", queue.NAME);
        assertEquals("LOCAL", queue.TYPE);
        assertEquals("Orders (new), it's ok", queue.DESCR);
        assertEquals("2026-11-12", queue.ALTDATE);
        assertEquals("5000", queue.MAXDEPTH);
        assertEquals("NOTRIGGER", queue.TRIGGER);
        assertEquals("HARDENBO", queue.HARDENBO);
        assertEquals("REMOTE", model.queueModelList.get(1).TYPE);
        assertEquals("QMB", model.queueModelList.get(1).RQMNAME);
        assertEquals("SDR", model.channelModelList.get(0).TYPE);
        assertEquals("host(1414),other(1415)", model.channelModelList.get(0).CONNAME);
        assertEquals(1, model.ListenerModelList.size());
    }

    @Test
    void readsContinuedText() {
        MQOuputModel model = MQCommandParser.Parse("def ql(a) descr('one +\n     two -\n  three')\n");
        assertEquals("a", model.queueModelList.get(0).NAME);
        assertEquals("one two   three", model.queueModelList.get(0).DESCR);
    }

    @Test
    void writesQuotedValuesAndReportsErrors(@TempDir Path folder) throws Exception {
        Path input = folder.resolve("qm.mqsc");
        Files.writeString(input, "* Definitions of queue manager QM1\nDEFINE QLOCAL('A') DESCR('x, \"y\"')\n");
        File output = folder.resolve("out.csv").toFile();
        MQCommandParser.ProcessFiles(new File[]{input.toFile()}, output.getPath(), null);
        String csv = Files.readString(output.toPath());
        assertTrue(csv.startsWith("QMGR,NAME,TYPE,DESCR,"), csv);
        assertTrue(csv.contains("QM1,A,LOCAL,\"x, \"\"y\"\"\","), csv);

        File other = folder.resolve("other.csv").toFile();
        assertThrows(IOException.class, () -> MQCommandParser.ProcessFiles(
                new File[]{input.toFile(), folder.resolve("missing").toFile()}, other.getPath(), null));
        assertFalse(other.exists());
    }
}
