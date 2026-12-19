package ve.cobrolab.app;

/** Initial document location only; no permission or file-system access. */
final class ReceiptMediaLocation {
    private ReceiptMediaLocation(){}
    static String primaryDocumentId(int sdk, boolean business) {
        String app=business?"WhatsApp Business":"WhatsApp";
        String prefix=sdk>=30?"Android/media/"+(business?"com.whatsapp.w4b":"com.whatsapp")+"/":"";
        return "primary:"+prefix+app+"/Media/"+app+" Images";
    }
}
