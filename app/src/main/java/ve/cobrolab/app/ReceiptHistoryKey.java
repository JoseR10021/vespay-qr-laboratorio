package ve.cobrolab.app;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;

/** Identifies the operation, not the image file (which can come from camera, gallery or sharing). */
final class ReceiptHistoryKey {
    private ReceiptHistoryKey(){}
    static String key(BankEngine.Bank bank,String date,String ref){
        if(bank==null||date==null||BankEngine.searchReference(ref)==null)return null;
        try{
            byte[] bytes=MessageDigest.getInstance("SHA-256").digest((bank.name()+"|"+date+"|"+ref).getBytes(StandardCharsets.UTF_8));
            StringBuilder result=new StringBuilder();for(byte v:bytes)result.append(String.format(Locale.ROOT,"%02x",v & 255));return result.toString();
        }catch(java.security.NoSuchAlgorithmException e){return null;}
    }
    static BankEngine.Bank receivingBank(BankEngine.Bank selection,BankEngine.Receipt r){
        if(r==null)return selection;
        String canonical=BankEngine.bankName(r.receiver);
        if(canonical!=null)for(BankEngine.Bank b:BankEngine.Bank.values())if(b.label.equals(canonical))return b;
        return selection;
    }
    static String operationKey(BankEngine.Bank selection,BankEngine.Receipt r){
        return r==null?null:key(receivingBank(selection,r),r.date,r.reference);
    }
    /** Preserve old entries: they used only the configured receiving bank. */
    static boolean matches(String oldId,String actualId,BankEngine.Bank selection,BankEngine.Receipt r){
        String current=operationKey(selection,r);
        if(current==null)return false;
        if(actualId!=null&&!actualId.isEmpty())return current.equals(actualId);
        String legacy=key(selection,r.date,r.reference);
        return current.equals(oldId)||legacy!=null&&legacy.equals(oldId);
    }
}
