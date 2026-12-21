package ve.cobrolab.app;

/** No route may open SMS without an admitted receipt from the current OCR request. */
final class ReceiptSearchGate {
    private ReceiptSearchGate(){}
    static boolean canAdvance(boolean busy,boolean blocked,ReceiptReadGuard.Decision read,int admittedSequence,int currentSequence,BankEngine.Receipt receipt){
        return !busy&&!blocked&&read==ReceiptReadGuard.Decision.NEW_READ
            &&admittedSequence>=0&&admittedSequence==currentSequence&&receipt!=null&&receipt.basic()
            &&ReceiptReadGuard.operationHash(receipt)!=null;
    }
    static boolean canOpen(int step,boolean busy,boolean blocked,ReceiptReadGuard.Decision read,int admittedSequence,int currentSequence,BankEngine.Receipt receipt){
        return step==3&&canAdvance(busy,blocked,read,admittedSequence,currentSequence,receipt);
    }
}
