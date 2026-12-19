package ve.cobrolab.app;

import org.junit.Test;
import java.util.Arrays;
import static org.junit.Assert.*;

public class ReceiptFramingTest {
    private static final int BLACK=0xff000000, PAPER=0xfffaf9f5,DARK_RECEIPT=0xff394150;
    private static ReceiptFraming.Frame frame(int w,int h,ReceiptFraming.Rows rows){return ReceiptFraming.find(w,h,rows);}
    @Test public void fitsScreenshotWithoutTallEmptyBars(){
        ReceiptFraming.Frame f=frame(450,1000,(y,p)->Arrays.fill(p,y<180||y>=820?BLACK:DARK_RECEIPT));
        assertEquals(172,f.top);assertEquals(828,f.bottom);
        assertTrue(f.height()<700);
    }
    @Test public void recognizesCenteredNavigationPillOnlyAtExtremeBottom(){
        ReceiptFraming.Frame f=frame(450,1000,(y,p)->{
            Arrays.fill(p,y<180||y>=820?BLACK:DARK_RECEIPT);
            if(y>=986&&y<=990)Arrays.fill(p,150,300,0xffaaaaaa);
        });
        assertEquals(172,f.top);assertEquals(828,f.bottom);
    }
    @Test public void noBarsNoCropIncludingDarkReceipt(){
        ReceiptFraming.Frame f=frame(400,1000,(y,p)->Arrays.fill(p,DARK_RECEIPT));
        assertEquals(0,f.top);assertEquals(1000,f.bottom);
        f=frame(400,1000,(y,p)->Arrays.fill(p,PAPER));assertEquals(0,f.top);assertEquals(1000,f.bottom);
    }
    @Test public void preservesVisibleTextOrColoredContentEvenAtBottom(){
        ReceiptFraming.Frame f=frame(400,1000,(y,p)->{
            Arrays.fill(p,y<150||y>=850?BLACK:PAPER);
            if(y==987){p[40]=PAPER;p[50]=PAPER;p[65]=PAPER;}
        });
        assertEquals(142,f.top);assertEquals(1000,f.bottom);
    }
    @Test public void smallBlackMarginDoesNotChangeComposition(){
        ReceiptFraming.Frame f=frame(400,1000,(y,p)->Arrays.fill(p,y<20||y>=980?BLACK:PAPER));
        assertEquals(0,f.top);assertEquals(1000,f.bottom);
    }
    @Test public void solidBlackOrTinyImageSafelyUsesFullOriginal(){
        ReceiptFraming.Frame f=frame(400,1000,(y,p)->Arrays.fill(p,BLACK));
        assertEquals(0,f.top);assertEquals(1000,f.bottom);
        f=frame(80,90,(y,p)->Arrays.fill(p,BLACK));assertEquals(0,f.top);assertEquals(90,f.bottom);
    }
}
