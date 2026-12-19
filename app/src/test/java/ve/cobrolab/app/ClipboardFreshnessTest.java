package ve.cobrolab.app;
import org.junit.Test;
import static org.junit.Assert.*;
public class ClipboardFreshnessTest {
    @Test public void copiedBeforeNewComparisonIsRejected(){assertFalse(ClipboardFreshness.fresh(100,200,300));}
    @Test public void newCopyIsAccepted(){assertTrue(ClipboardFreshness.fresh(201,200,300));}
    @Test public void missingSameInstantAndFutureTimestampsAreRejected(){
        assertFalse(ClipboardFreshness.fresh(0,200,300));assertFalse(ClipboardFreshness.fresh(200,200,300));
        assertFalse(ClipboardFreshness.fresh(400,200,300));
    }
    @Test public void onlyReferenceIsNotTheSms(){
        assertTrue(ClipboardFreshness.referenceOnly(" 00123456 ","00123456"));
        assertFalse(ClipboardFreshness.referenceOnly("Ref: 00123456","00123456"));
    }
}
