package ve.cobrolab.app;

/** Percentage of all comparison criteria with an exact match; not a confidence or authenticity score. */
final class ReceiptSimilarity {
    final int matches,total,percent;
    private ReceiptSimilarity(int matches,int total){
        this.matches=matches;this.total=total;
        this.percent=total==0?0:(int)Math.round(100.0*matches/total);
    }
    static ReceiptSimilarity from(BankEngine.Comparison comparison){
        int exact=0;
        for(BankEngine.Check check:comparison.checks)if(check.status==BankEngine.Status.MATCH)exact++;
        return new ReceiptSimilarity(exact,comparison.checks.size());
    }
}
