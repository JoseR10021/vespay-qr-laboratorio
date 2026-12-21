package ve.cobrolab.app;

import java.util.*;
import java.util.regex.Pattern;
import static ve.cobrolab.app.BankEngine.Bank.*;

/** Versioned bank profiles; shared amount/reference/date regexes stay in BankEngine. */
final class BankParserCatalog {
    static final class Template {
        final String version; final Pattern legacyHeader; final int legacyReferenceLength;
        Template(String version,String regex,int length){
            this.version=version;this.legacyHeader=regex==null?null:Pattern.compile(regex);this.legacyReferenceLength=length;
        }
        boolean legacyMatches(String normalized){return legacyHeader!=null&&legacyHeader.matcher(normalized).find();}
    }
    private static final Map<BankEngine.Bank,Template> TEMPLATES;
    static {
        EnumMap<BankEngine.Bank,Template> m=new EnumMap<>(BankEngine.Bank.class);
        // Each bank owns a profile. Generic templates require the bank's own header aliases.
        for(BankEngine.Bank b:BankEngine.Bank.values())m.put(b,new Template(b.name()+"-generic-v1",null,0));
        m.put(BDV,new Template("BDV-v2","recibiste un pago ?movilbdv",12));
        m.put(BANESCO,new Template("BANESCO-v2","^(?=.*banesco registro)(?=.*pago recibido)(?=.*pago movil)",12));
        m.put(MERCANTIL,new Template("MERCANTIL-v2","^(?=.*mercantil)(?=.*ha recibido un tpago)",12));
        m.put(BANCARIBE,new Template("BANCARIBE-experimental-v1","^(?=.*bancaribe)(?=.*(?:mi pago|mipago|pago movil))(?=.*(?:pago recibido|ha recibido|recibiste|recibio))",0));
        TEMPLATES=Collections.unmodifiableMap(m);
    }
    static Template forBank(BankEngine.Bank bank){return TEMPLATES.get(bank);}
}
