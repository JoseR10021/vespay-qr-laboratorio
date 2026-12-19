package ve.cobrolab.app;

/** A clipboard item is usable only if the user copied it after this transaction/search began. */
final class ClipboardFreshness {
    private ClipboardFreshness(){}
    static boolean fresh(long copiedAt,long startedAt,long now){
        return copiedAt>0&&startedAt>0&&copiedAt>startedAt&&copiedAt<=now;
    }
    static boolean referenceOnly(CharSequence text,String reference){
        return text!=null&&reference!=null&&text.toString().trim().equals(reference);
    }
    // A keyboard clipboard entry has no trustworthy system-copy timestamp.
    // Accept only a deliberate single-block selection bound to this receipt.
    static boolean sameReceipt(BankEngine.Receipt receipt,BankEngine.Payment sms,BankEngine.Bank selected){
        return receipt!=null&&sms!=null&&sms.bank==selected&&receipt.reference!=null
            &&receipt.date!=null&&receipt.reference.equals(sms.reference)&&receipt.date.equals(sms.date);
    }
    static boolean wholeBlock(int existingLength,int insertedLength){
        return existingLength==0&&insertedLength>=20&&insertedLength<=800;
    }
}
