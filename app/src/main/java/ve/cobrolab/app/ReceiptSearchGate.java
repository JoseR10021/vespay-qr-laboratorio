package ve.cobrolab.app;

/** Search requires an explicit action on the visible SMS step. OCR never opens another app. */
final class ReceiptSearchGate {
    private ReceiptSearchGate(){}
    static boolean canOpen(int step,boolean busy,boolean blocked,String reference){
        return step==3&&!busy&&!blocked&&BankEngine.searchReference(reference)!=null;
    }
}
