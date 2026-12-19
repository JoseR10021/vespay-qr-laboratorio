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
}
