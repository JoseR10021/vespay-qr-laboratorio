package ve.cobrolab.app;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import static org.junit.Assert.*;
import static ve.cobrolab.app.BankEngine.*;

public class ReceiptSimilarityTest {
    private ReceiptSimilarity score(Status... statuses){
        List<Check> checks=new ArrayList<>();
        for(Status s:statuses)checks.add(new Check("Criterio","a","b",s));
        return ReceiptSimilarity.from(new Comparison(checks));
    }
    @Test public void allSixMatch(){
        ReceiptSimilarity s=score(Status.MATCH,Status.MATCH,Status.MATCH,Status.MATCH,Status.MATCH,Status.MATCH);
        assertEquals(100,s.percent);assertEquals(6,s.matches);assertEquals(6,s.total);
    }
    @Test public void fiveOutOfSixCannotShowOneHundred(){
        ReceiptSimilarity s=score(Status.MATCH,Status.MATCH,Status.MATCH,Status.MATCH,Status.MATCH,Status.NOT_COMPARABLE);
        assertEquals(83,s.percent);assertEquals(5,s.matches);
    }
    @Test public void partialDoesNotCountAsFull(){
        ReceiptSimilarity s=score(Status.MATCH,Status.MATCH,Status.MATCH,Status.MATCH,Status.PARTIAL,Status.DIFFERENT);
        assertEquals(67,s.percent);assertEquals(4,s.matches);
    }
    @Test public void missingCriteriaDoNotInflateSimilarity(){
        ReceiptSimilarity s=score(Status.NOT_COMPARABLE,Status.NOT_COMPARABLE,Status.NOT_COMPARABLE,Status.NOT_COMPARABLE,Status.NOT_COMPARABLE,Status.NOT_COMPARABLE);
        assertEquals(0,s.percent);assertEquals(0,s.matches);
    }
    @Test public void differentReferenceCannotBeFullMatch(){
        ReceiptSimilarity s=score(Status.MATCH,Status.MATCH,Status.DIFFERENT,Status.MATCH,Status.MATCH,Status.MATCH);
        assertEquals(83,s.percent);
    }
}
