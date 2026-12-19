package ve.cobrolab.app;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

public class ReceiptMediaLocationTest {
    @Test public void normalModern(){
        assertEquals("primary:Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images",ReceiptMediaLocation.primaryDocumentId(35,false));
    }
    @Test public void normalLegacy(){
        assertEquals("primary:WhatsApp/Media/WhatsApp Images",ReceiptMediaLocation.primaryDocumentId(29,false));
    }
    @Test public void businessModern(){
        assertEquals("primary:Android/media/com.whatsapp.w4b/WhatsApp Business/Media/WhatsApp Business Images",ReceiptMediaLocation.primaryDocumentId(30,true));
    }
    @Test public void businessLegacy(){
        assertEquals("primary:WhatsApp Business/Media/WhatsApp Business Images",ReceiptMediaLocation.primaryDocumentId(26,true));
    }
}
