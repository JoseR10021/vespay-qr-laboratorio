package ve.cobrolab.app;

import java.util.*;
import static ve.cobrolab.app.BankEngine.Bank.*;

/** Exact, auditable source allowlist. No inference from display names or body keywords. */
final class BankSources {
    static final Map<BankEngine.Bank,String> PACKAGES;
    static final Map<BankEngine.Bank,Set<String>> SENDERS;
    static final Set<String> SMS_PACKAGES=Collections.unmodifiableSet(new HashSet<>(Arrays.asList("com.google.android.apps.messaging","com.samsung.android.messaging","com.android.mms","com.android.messaging")));
    static {
        EnumMap<BankEngine.Bank,String> p=new EnumMap<>(BankEngine.Bank.class);
        p.put(BDV,"com.bancodevenezuela.bdvdigital");p.put(BANESCO,"com.banesco.samfbancamovilunificada");
        p.put(MERCANTIL,"com.mercantilbanco.mercantilmovil");p.put(PROVINCIAL,"com.totaltexto.bancamovil");
        p.put(BANCAMIGA,"com.bancamiga");p.put(BNC,"bnc.bncnet.mobile2");p.put(TESORO,"com.tesoro.tmovil");
        p.put(BDT,"com.bcodigital.bcoapp");p.put(BANPLUS,"com.asociadosgerenciales.banpluspay");p.put(BANCARIBE,"bancaribe.miconexion");
        PACKAGES=Collections.unmodifiableMap(p);
        // These three IDs were checked against the project's existing bank samples.
        // Each bank supports a set, not a single user-entered number. Add only validated inbound IDs.
        EnumMap<BankEngine.Bank,Set<String>> n=new EnumMap<>(BankEngine.Bank.class);
        n.put(BDV,ids("2662"));n.put(BANESCO,ids("823"));n.put(MERCANTIL,ids("500"));SENDERS=Collections.unmodifiableMap(n);
    }
    private static Set<String> ids(String... values){return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(values)));}
    static String normalizeSender(String value){
        if(value==null)return null;
        String s=value.trim().replace(" ","").replace("-","");
        if(s.startsWith("tel:"))s=s.substring(4);
        return s.matches("\\+?[0-9]{2,18}|[A-Za-z][A-Za-z0-9]{2,19}")?s.toUpperCase(Locale.ROOT):null;
    }
    static BankEngine.Bank bySender(String sender,Map<BankEngine.Bank,Set<String>> configured){
        String n=normalizeSender(sender);if(n==null)return null;
        BankEngine.Bank found=null;
        for(Map.Entry<BankEngine.Bank,Set<String>> e:configured.entrySet()){
            if(e.getValue()==null)continue;
            boolean matches=false;
            for(String allowed:e.getValue())if(n.equals(normalizeSender(allowed))){matches=true;break;}
            if(matches){if(found!=null)return null;found=e.getKey();}
        }
        return found;
    }
    static BankEngine.Bank byPackage(String pkg){for(Map.Entry<BankEngine.Bank,String> e:PACKAGES.entrySet())if(e.getValue().equals(pkg))return e.getKey();return null;}
}
