package ve.cobrolab.app;
import org.junit.Test;
import static org.junit.Assert.*;

public class ReceiptSearchGateTest {
    @Test public void searchExactlyOnceForReceipt(){
        ReceiptSearchGate g=new ReceiptSearchGate();g.queue(5);
        assertTrue(g.consume(5,3,true,false,false,false));
        assertFalse(g.consume(5,3,true,false,false,false));
    }
    @Test public void waitsUntilForegroundAndOcrDone(){
        ReceiptSearchGate g=new ReceiptSearchGate();g.queue(5);
        assertFalse(g.consume(5,3,false,false,false,false));
        assertTrue(g.queued());
        assertFalse(g.consume(5,3,true,true,false,false));
        assertTrue(g.consume(5,3,true,false,false,false));
    }
    @Test public void staleReceiptCannotTriggerSearch(){
        ReceiptSearchGate g=new ReceiptSearchGate();g.queue(5);
        assertFalse(g.consume(6,3,true,false,false,false));assertFalse(g.queued());
    }
    @Test public void noSearchIfUserLeftStep(){
        ReceiptSearchGate g=new ReceiptSearchGate();g.queue(5);
        assertFalse(g.consume(5,2,true,false,false,false));assertFalse(g.queued());
    }
    @Test public void noSearchIfMessageAlreadyChosenOrReceiptBlocked(){
        ReceiptSearchGate g=new ReceiptSearchGate();g.queue(5);
        assertFalse(g.consume(5,3,true,false,false,true));assertFalse(g.queued());
        g.queue(5);assertFalse(g.consume(5,3,true,false,true,false));assertFalse(g.queued());
    }
    @Test public void explicitCancelDisarms(){
        ReceiptSearchGate g=new ReceiptSearchGate();g.queue(1);g.cancel();
        assertFalse(g.consume(1,3,true,false,false,false));
    }
}
