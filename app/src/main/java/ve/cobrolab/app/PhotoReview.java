package ve.cobrolab.app;

import java.util.ArrayList;
import java.util.List;

/** A retake is recommended only when a captured image cannot supply the essential fields. */
final class PhotoReview {
    private PhotoReview(){}
    static List<String> missingEssentials(BankEngine.Receipt r){
        List<String> missing=new ArrayList<>();
        if(r==null||r.cents<=0)missing.add("monto");
        if(r==null||r.reference==null)missing.add("referencia");
        if(r==null||r.date==null)missing.add("fecha");
        return missing;
    }
    static boolean prompt(boolean camera,BankEngine.Receipt r){
        return camera&&!missingEssentials(r).isEmpty();
    }
}
