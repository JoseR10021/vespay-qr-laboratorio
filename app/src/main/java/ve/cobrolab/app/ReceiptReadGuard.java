package ve.cobrolab.app;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Permanent local anti-replay policy, independent of the optional comparison reports. */
final class ReceiptReadGuard {
    enum Decision { NEW_READ, DUPLICATE, INCOMPLETE, STORAGE_ERROR }
    static final String UNKNOWN_SCOPE="unknown";
    interface Records {
        Set<String> scopes(String operationHash);
        boolean hasLegacy(String priorHash);
        void insert(String operationHash,String bankScope);
    }
    private ReceiptReadGuard(){}
    static String operationHash(BankEngine.Receipt receipt){
        if(receipt==null||BankEngine.searchReference(receipt.reference)==null||receipt.date==null)return null;
        try{if(!LocalDate.parse(receipt.date).toString().equals(receipt.date))return null;}catch(RuntimeException invalid){return null;}
        return digest("receipt-v1|"+receipt.date+"|"+receipt.reference);
    }
    static String scope(BankEngine.Receipt receipt){
        // Never allow the currently chosen bank to alter the anti-replay identity.
        String canonical=BankEngine.bankName(receipt.receiver);
        if(canonical!=null)for(BankEngine.Bank bank:BankEngine.Bank.values())if(bank.label.equals(canonical))return digest("bank-v1|"+bank.name());
        return UNKNOWN_SCOPE;
    }
    static List<String> legacyKeys(BankEngine.Receipt receipt){
        List<String> keys=new ArrayList<>();
        // Older versions could index under the selected bank instead of the OCR bank.
        // Conservatively check all banks for those old (already compared) records only.
        for(BankEngine.Bank bank:BankEngine.Bank.values())keys.add(ReceiptHistoryKey.key(bank,receipt.date,receipt.reference));
        return keys;
    }
    static Decision inspect(BankEngine.Receipt receipt,Records records){
        String id=operationHash(receipt);
        if(id==null)return Decision.INCOMPLETE;
        try{
            String bank=scope(receipt);
            Set<String> existing=records.scopes(id);
            if(existing.contains(bank)||existing.contains(UNKNOWN_SCOPE)||UNKNOWN_SCOPE.equals(bank)&&!existing.isEmpty())return Decision.DUPLICATE;
            for(String old:legacyKeys(receipt))if(records.hasLegacy(old))return Decision.DUPLICATE;
            // Partial OCR may detect a duplicate, but never consumes a fresh operation.
            if(!receipt.basic())return Decision.INCOMPLETE;
            records.insert(id,bank);
            return Decision.NEW_READ;
        }catch(RuntimeException failure){return Decision.STORAGE_ERROR;}
    }
    private static String digest(String value){
        try{
            byte[] bytes=MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder result=new StringBuilder();for(byte b:bytes)result.append(String.format(Locale.ROOT,"%02x",b&255));return result.toString();
        }catch(java.security.NoSuchAlgorithmException e){throw new IllegalStateException("SHA-256 unavailable",e);}
    }
}
