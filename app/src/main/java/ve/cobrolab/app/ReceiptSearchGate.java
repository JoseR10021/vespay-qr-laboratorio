package ve.cobrolab.app;

/** All entry points to the SMS step use the same fail-closed receipt checks. */
final class ReceiptSearchGate {
    private ReceiptSearchGate(){}
    static boolean canAdvance(boolean busy,boolean blocked,boolean duplicate,boolean historyEnabled,String reference,String date){
        return !busy&&!blocked&&!duplicate&&BankEngine.searchReference(reference)!=null
            &&(!historyEnabled||date!=null&&!date.isEmpty());
    }
    static boolean canOpen(int step,boolean busy,boolean blocked,boolean duplicate,boolean historyEnabled,String reference,String date){
        return step==3&&canAdvance(busy,blocked,duplicate,historyEnabled,reference,date);
    }
    // Existing standalone search contract: no history involved.
    static boolean canOpen(int step,boolean busy,boolean blocked,String reference){
        return canOpen(step,busy,blocked,false,false,reference,null);
    }
}
