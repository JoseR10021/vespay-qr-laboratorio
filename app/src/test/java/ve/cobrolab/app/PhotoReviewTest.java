package ve.cobrolab.app;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class PhotoReviewTest {
    @Test public void cameraMissingAmountDatePrompts(){
        BankEngine.Receipt r=new BankEngine.Receipt(-1,"00123456",null,"10:15","Banesco","Mercantil",null);
        assertTrue(PhotoReview.prompt(true,r));
        assertEquals(Arrays.asList("monto","fecha"),PhotoReview.missingEssentials(r));
    }
    @Test public void optionalFieldsDoNotForceRecapture(){
        BankEngine.Receipt r=new BankEngine.Receipt(1234,"00123456","2026-12-01",null,null,null,null);
        assertFalse(PhotoReview.prompt(true,r));
        assertTrue(PhotoReview.missingEssentials(r).isEmpty());
    }
    @Test public void galleryDoesNotPromptToRecapture(){
        assertFalse(PhotoReview.prompt(false,null));
    }
    @Test public void noReadablePhotoPrompts(){
        assertTrue(PhotoReview.prompt(true,null));
        assertEquals(Arrays.asList("monto","referencia","fecha"),PhotoReview.missingEssentials(null));
    }
}
