package ve.cobrolab.app;
import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;
import static ve.cobrolab.app.BankEngine.Bank.*;
public class BankSourcesTest {
    @Test public void exactSendersOnly(){
        assertEquals(BDV,BankSources.bySender("tel:2662",BankSources.SENDERS));
        assertEquals(BANESCO,BankSources.bySender("823",BankSources.SENDERS));
        assertNull(BankSources.bySender("02662",BankSources.SENDERS));
        assertNull(BankSources.bySender("BDV",BankSources.SENDERS));
        assertNull(BankSources.bySender("tel:+582662",BankSources.SENDERS));
    }
    @Test public void packagesDoNotAcceptLookalikes(){
        assertEquals(BDV,BankSources.byPackage("com.bancodevenezuela.bdvdigital"));
        assertNull(BankSources.byPackage("com.bancodevenezuela.bdvdigital.fake"));
        assertNull(BankSources.byPackage("com.android.shell"));
        assertEquals(10,BankSources.PACKAGES.size());
    }
    @Test public void multipleExactCatalogIdsSupported(){
        Map<BankEngine.Bank,Set<String>> catalog=new EnumMap<>(BankEngine.Bank.class);
        // Fictitious second identifier; never added to production catalog.
        catalog.put(BDV,new HashSet<>(Arrays.asList("2662","12345")));
        assertEquals(BDV,BankSources.bySender("tel:2662",catalog));
        assertEquals(BDV,BankSources.bySender("12345",catalog));
        assertNull(BankSources.bySender("012345",catalog));
    }
    @Test public void ambiguousConfiguredSenderRejected(){
        Map<BankEngine.Bank,Set<String>> sources=new EnumMap<>(BankEngine.Bank.class);
        sources.put(BDV,new HashSet<>(Arrays.asList("2662","10001")));sources.put(BANESCO,Collections.singleton("2662"));
        assertNull(BankSources.bySender("2662",sources));
    }
}
