package ve.cobrolab.app;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import java.util.regex.*;

public final class BankEngine {
    private BankEngine() {}
    public enum Bank {
        BDV("0102","Banco de Venezuela","bdv","bdvapp","pagomovilbdv"),
        BVC("0104","Banco Venezolano de Crédito","venezolano de credito","bvc"),
        MERCANTIL("0105","Mercantil","banco mercantil","mercantilmovil"),
        PROVINCIAL("0108","Provincial","bbva provincial","banco provincial"),
        BANCARIBE("0114","Bancaribe","banco del caribe","bancaribemovil"),
        EXTERIOR("0115","Banco Exterior"),
        CARONI("0128","Banco Caroní","caroni"),
        BANESCO("0134","Banesco","banescomovil"),
        SOFITASA("0137","Sofitasa","banco sofitasa"),
        PLAZA("0138","Banco Plaza","bancoplaza"),
        BANGENTE("0146","Bangente","banco de la gente emprendedora"),
        BFC("0151","Banco Fondo Común","fondo comun","bfc"),
        CIEN("0156","100% Banco","100%banco"),
        DELSUR("0157","DelSur","del sur","banco del sur","banco delsur"),
        TESORO("0163","Banco del Tesoro","banco tesoro"),
        AGRICOLA("0166","Banco Agrícola de Venezuela","banco agricola","bav"),
        BANCRECER("0168","Bancrecer"),
        R4("0169","R4 Banco Microfinanciero","r4","mi banco","mibanco"),
        ACTIVO("0171","Banco Activo","bancoactivo"),
        BANCAMIGA("0172","Bancamiga"),
        BID("0173","Banco Internacional de Desarrollo"),
        BANPLUS("0174","Banplus"),
        BDT("0175","Banco Digital de los Trabajadores","bdt","banco bicentenario","bicentenario"),
        BANFANB("0177","BANFANB","banco de la fuerza armada nacional bolivariana"),
        N58("0178","N58 Banco Digital","n58"),
        BNC("0191","BNC","banco nacional de credito"),
        IMCP("0601","Instituto Municipal de Crédito Popular","imcp");
        public final String code,label;
        final List<String> aliases;
        Bank(String code,String label,String... extra){
            this.code=code;this.label=label;
            List<String> names=new ArrayList<>();names.add(normalized(label));names.addAll(Arrays.asList(extra));
            this.aliases=Collections.unmodifiableList(names);
        }
        public String displayName(){return code+" · "+label;}
    }
    public static final class Payment {
        public final Bank bank;
        public final long cents;
        public final String reference, date, time, payerPhone;
        public Payment(Bank bank, long cents, String reference, String date, String time) {
            this(bank,cents,reference,date,time,null);
        }
        public Payment(Bank bank,long cents,String reference,String date,String time,String payerPhone){
            this.bank=bank; this.cents=cents; this.reference=reference; this.date=date; this.time=time; this.payerPhone=payerPhone;
        }
        public String key() { return bank.name()+":"+date+":"+reference+":"+cents; }
        public String amount() { return String.format(Locale.US, "%d,%02d", cents/100, cents%100); }
    }

    static String normalized(String text) {
        if (text==null) return "";
        return Normalizer.normalize(text, Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT)
            .replace('\u00a0',' ').replaceAll("\\s+", " ").trim();
    }
    private static final String AMOUNT = "((?:[0-9]{1,3}(?:[.,][0-9]{3})+|[0-9]+)[.,][0-9]{2})(?![0-9]|[.,][0-9])";
    private static final Pattern MONEY = Pattern.compile("(?<![a-z])(?:bs\\.?|ves)\\s*"+AMOUNT);
    private static final Pattern MONEY_LABEL=Pattern.compile("(?<![a-z])(?:monto|importe|total)\\s*:?\\s*"+AMOUNT);
    private static final String REFERENCE_LABEL="(?:numero\\s+de\\s+referencia|referencia|ref\\.?|numero\\s+de\\s+operacion|nro\\.?\\s+de\\s+operacion)";
    private static final Pattern REF=Pattern.compile("(?<![a-z])"+REFERENCE_LABEL+"\\s*[:#-]?\\s*([0-9]{6,18})(?![0-9])");
    private static final Pattern OCR_REF_LABEL=Pattern.compile("(?<![a-z0-9])"+REFERENCE_LABEL+"(?![a-z0-9])\\s*[:#-]?\\s*");
    private static final Pattern OCR_REF_VALUE=Pattern.compile("^([0-9]{6,18})(?=$|\\s|[.,;])");
    private static final Pattern NEXT_FIELD=Pattern.compile("^(?:fecha|hora|monto|importe|total|banco|entidad|telefono|celular|movil|numero|nro|referencia|ref|concepto|identificacion|operacion|beneficiario)\\b");
    private static final Pattern DATE=Pattern.compile("(?<![0-9])([0-9]{1,2})[-/]([0-9]{1,2})[-/]([0-9]{4}|[0-9]{2})(?![0-9])");
    private static final Pattern TIME=Pattern.compile("(?<![0-9])([0-9]{1,2}):([0-9]{2})(?:\\s*([ap])\\.?m\\.?)?(?![0-9])");
    private static final Pattern UNSAFE=Pattern.compile("\\b(?:rechazad[oa]|rechazo|fallid[oa]|fallo|revers[oa]|reversad[oa]|anulad[oa]|cancelad[oa]|no\\s+procesad[oa]|pendiente|debitad[oa]|enviast[e]|enviaste|enviado|clave|otp|codigo\\s+de\\s+(?:seguridad|verificacion|autenticacion)|saldo\\s+disponible)\\b");
    static String unique(Pattern pattern, String text) {
        Matcher m=pattern.matcher(text); String value=null;
        while(m.find()) {
            String v=m.group(1); if(value!=null&&!value.equals(v)) return null; value=v;
        }
        return value;
    }
    static long cents(String s) {
        if (s==null) return -1;
        s=s.trim(); if (!s.matches(AMOUNT)) return -1;
        int split=Math.max(s.lastIndexOf(','),s.lastIndexOf('.'));
        if(split<1 || s.length()-split!=3) return -1;
        String whole=s.substring(0,split), dec=s.substring(split+1);
        char decimal=s.charAt(split);
        if(whole.indexOf(decimal)>=0) return -1;
        char group=decimal==','?'.':',';
        if(whole.indexOf(group)>=0 && !whole.matches("[0-9]{1,3}(?:"+Pattern.quote(""+group)+"[0-9]{3})+")) return -1;
        try {
            long v=Math.addExact(Math.multiplyExact(Long.parseLong(whole.replace(".","").replace(",","")),100),Long.parseLong(dec));
            return v>0&&v<=999999999999L?v:-1;
        } catch(RuntimeException e) {return -1;}
    }
    public static String date(String text) {
        Matcher m=DATE.matcher(text); String found=null;
        while(m.find()) {
            try {
                int year=Integer.parseInt(m.group(3));
                if(m.group(3).length()==2) year+=2000;
                String v=LocalDate.of(year,Integer.parseInt(m.group(2)),Integer.parseInt(m.group(1))).toString();
                if(found!=null&&!found.equals(v)) return null; found=v;
            } catch(RuntimeException e) {return null;}
        }
        return found;
    }
    static String time(String text) {
        // Exclude the reference and currency fields; time remains optional.
        Matcher m=TIME.matcher(text); String found=null;
        while(m.find()) {
            int h=Integer.parseInt(m.group(1)), min=Integer.parseInt(m.group(2)); String ampm=m.group(3);
            try {
                if(ampm!=null) { if(h<1||h>12)return null; h=h%12+(ampm.equals("p")?12:0); }
                String v=LocalTime.of(h,min).toString();
                if(found!=null&&!found.equals(v))return null; found=v;
            }catch(RuntimeException e){return null;}
        }
        return found;
    }
    public static Payment parseIncoming(Bank bank,String raw) {
        String t=normalized(raw);
        if(t.length()>800||UNSAFE.matcher(t).find())return null;
        boolean incoming=false;
        switch(bank){
            case BDV: incoming=t.contains("recibiste un pagomovilbdv")||t.contains("recibiste un pago movilbdv"); break;
            case BANESCO: incoming=t.contains("banesco registro")&&t.contains("pago recibido")&&t.contains("pago movil"); break;
            case MERCANTIL: incoming=t.contains("mercantil")&&t.contains("ha recibido un tpago"); break;
            case BANCARIBE:
                // Experimental: official service name, not a verified live SMS template.
                incoming=t.contains("bancaribe")&&(t.contains("mi pago")||t.contains("mipago")||t.contains("pago movil"))
                    &&(t.contains("pago recibido")||t.contains("ha recibido")||t.contains("recibiste")||t.contains("recibio"));
                break;
            default:
                incoming=genericIncoming(bank,t);
                break;
        }
        if(!incoming&&!genericIncoming(bank,t)) return null;
        String money=unique(MONEY,t);
        if(money==null&&MONEY.matcher(t).find())return null;
        String labelledMoney=unique(MONEY_LABEL,t);
        if(labelledMoney==null&&MONEY_LABEL.matcher(t).find())return null;
        if(money!=null&&labelledMoney!=null&&cents(money)!=cents(labelledMoney))return null;
        long c=cents(money==null?labelledMoney:money); String r=unique(REF,t),d=date(t), tm=time(t);
        if(c<=0||r==null||d==null||tm==null)return null;
        if((bank==Bank.BDV||bank==Bank.BANESCO||bank==Bank.MERCANTIL)&&IncomingSmsFilter.kind(raw)==IncomingSmsFilter.Kind.MOBILE&&r.length()!=12)return null;
        if(normalizePhone(r)!=null)return null;
        return new Payment(bank,c,r,d,tm,smsPayerPhone(bank,t));
    }
    /** Identify another bank only when its incoming-payment format is unambiguous. */
    static Bank otherIncomingBank(Bank configured,String raw){
        if(configured==null||raw==null||raw.length()>800||parseIncoming(configured,raw)!=null)return null;
        Bank detected=null;
        for(Bank candidate:Bank.values()){
            if(candidate==configured||parseIncoming(candidate,raw)==null)continue;
            if(detected!=null)return null;
            detected=candidate;
        }
        return detected;
    }
    // Conservative fallback for newly catalogued banks. Do not assign bank
    // identity from the merchant's selection or a payer-bank mention.
    private static boolean genericIncoming(Bank bank,String t){
        for(String alias:bank.aliases){
            String header="^"+Pattern.quote(alias)+"(?: banco universal| banco microfinanciero)?(?:\\s*[:.-]\\s*|\\s+informa[:,]?\\s+|\\s+)";
            String positive=IncomingSmsFilter.POSITIVE_HEADER;
            if(Pattern.compile(header+positive).matcher(t).find())return true;
        }
        return false;
    }
    public static Payment parseReceipt(Bank bank,String raw) {
        String t=normalized(raw);
        if(t.length()>5000||Pattern.compile("\\b(?:rechazad[oa]|fallid[oa]|reversad[oa]|anulad[oa]|cancelad[oa]|pendiente|clave|otp|codigo de seguridad)\\b").matcher(t).find())return null;
        String money=unique(MONEY,t);
        if(money==null) {
            if(MONEY.matcher(t).find())return null; // ambiguous currencies
            money=unique(MONEY_LABEL,t);
        }
        long c=cents(money); String r=receiptReference(raw), d=date(t);
        return (c>0&&r!=null&&d!=null)?new Payment(bank,c,r,d,time(t)):null;
    }
    public static boolean matches(Payment receipt, Payment sms) {
        return receipt!=null&&sms!=null&&receipt.bank==sms.bank&&receipt.cents==sms.cents
            &&receipt.date.equals(sms.date)&&receipt.reference.equals(sms.reference);
    }
    public static Payment entered(Bank bank,String amount,String ref,String date) {
        long c=cents(amount.trim());
        String d=date(date.trim());
        if(d==null) {
            try{d=LocalDate.parse(date.trim()).toString();}catch(RuntimeException ignored){}
        }
        if(c<=0||d==null||!ref.trim().matches("[0-9]{6,18}"))return null;
        return new Payment(bank,c,ref.trim(),d,null);
    }

    // The configured receiving bank is NOT assigned to a receipt. OCR must establish it independently.
    public static final class Receipt {
        public final long cents;
        public final String reference,date,time,receiver,origin,payerPhone;
        Receipt(long c,String r,String d,String t,String receiver,String origin,String phone){
            cents=c;reference=r;date=d;time=t;this.receiver=receiver;this.origin=origin;payerPhone=phone;
        }
        public String amount(){return cents>0?String.format(Locale.US,"%d,%02d",cents/100,cents%100):"";}
        public boolean basic(){return cents>0&&reference!=null&&date!=null;}
    }
    public enum Status { MATCH, PARTIAL, DIFFERENT, NOT_COMPARABLE }
    public static final class Check {
        public final String label,receipt,sms;
        public final Status status;
        Check(String label,String receipt,String sms){
            this(label,receipt,sms,receipt==null||sms==null?Status.NOT_COMPARABLE:receipt.equals(sms)?Status.MATCH:Status.DIFFERENT);
        }
        Check(String label,String receipt,String sms,Status status){
            this.label=label;this.receipt=receipt;this.sms=sms;this.status=status;
        }
    }
    public static final class Comparison {
        public final List<Check> checks;
        Comparison(List<Check> checks){this.checks=Collections.unmodifiableList(checks);}
        public boolean different(){for(Check c:checks)if(c.status==Status.DIFFERENT)return true;return false;}
        public boolean basicMatches(){for(int i=1;i<=3;i++)if(checks.get(i).status!=Status.MATCH)return false;return true;}
        public boolean allMatch(){for(Check c:checks)if(c.status!=Status.MATCH)return false;return true;}
    }
    // Recognize names only. A logo without readable text or an ambiguous bank remains unknown.
    private static boolean bankAliasMatches(String text,String alias){
        // "Del Sur" can be part of an unrelated bank's name. Accept it only
        // as a standalone name/header; "Banco del Sur" has its own alias.
        if(alias.equals("del sur"))return text.matches("^del sur(?: banco universal(?:[ .,].*)?)?$");
        return Pattern.compile("(?<![a-z0-9])"+Pattern.quote(alias)+"(?![a-z0-9])").matcher(text).find();
    }
    static String bankName(String raw){
        String t=normalized(raw), found=null;
        for(Bank bank:Bank.values())for(String alias:bank.aliases){
            if(bankAliasMatches(t,alias)){
                if(found!=null&&!found.equals(bank.label))return null;
                found=bank.label;break;
            }
        }
        return found;
    }
    static String receiptBankName(String raw){
        String known=bankName(raw);if(known!=null)return known;
        String t=normalized(raw);
        // If a labelled field is a plausible bank name outside our catalog, show the transcription.
        // Do not infer identity or compare it as a different bank until recognized.
        if(t.length()<=100&&t.matches("(?:banco|banca)\\s+[a-z][a-z .,-]{2,}")&&!t.contains(" / ")
                &&!Pattern.compile("\\b(?:destino|receptor|beneficiario|emisor|origen|pagador|monto|referencia|fecha|hora|telefono|celular|clave|otp)\\b").matcher(t).find()){
            // Avoid preserving ambiguous rows naming more than one known bank.
            for(Bank bank:Bank.values())for(String alias:bank.aliases)if(bankAliasMatches(t,alias))return null;
            return t.toUpperCase(Locale.ROOT);
        }
        return null;
    }
    private static final String RECEIVER_LABEL="(?:banco|entidad)(?:\\s+(?:del?|de\\s+la))?\\s+(?:destino|receptor|receptora|beneficiario|beneficiaria)";
    private static final String ORIGIN_LABEL="(?:banco|entidad)(?:\\s+(?:del?|de\\s+la))?\\s+(?:origen|emisor|emisora|pagador|ordenante)";
    private static final String PAYER_LABEL="(?:telefono|celular|movil|numero(?:\\s+de)?\\s+(?:telefono|celular|movil))(?:\\s+(?:del?|de\\s+la))?\\s+(?:pagador|emisor|origen|ordenante)";
    private static final String PHONE_VALUE="((?:\\+?58|0058|0)[\\s.-]*4[0-9*]{2}[\\s.-]*[0-9*]{3}[\\s.-]*[0-9*]{4})(?![0-9*])";
    static String normalizePhone(String raw){
        if(raw==null||!raw.trim().matches("[+0-9 .-]+"))return null;
        String p=raw.replaceAll("[^0-9]","");
        if(p.startsWith("0058"))p="0"+p.substring(4);else if(p.startsWith("58"))p="0"+p.substring(2);
        return p.matches("04[0-9]{9}")?p:null;
    }
    static String normalizePayerPhone(String raw){
        String full=normalizePhone(raw);if(full!=null)return full;
        if(raw==null||!raw.trim().matches("[+0-9* .-]+"))return null;
        String p=raw.replaceAll("[^0-9*]","");
        if(p.startsWith("0058"))p="0"+p.substring(4);else if(p.startsWith("58"))p="0"+p.substring(2);
        return p.matches("04[0-9*]{9}")&&p.indexOf('*')>=0?p:null;
    }
    static String smsPayerPhone(Bank bank,String t){
        String prefix=bank==Bank.BDV?"\\bdel\\s+":bank==Bank.MERCANTIL?"\\bdesde\\s+el\\s+celular\\s+":"\\b(?:"+PAYER_LABEL+"|desde\\s+el\\s+celular)\\s*[:=-]?\\s*";
        return normalizePayerPhone(unique(Pattern.compile(prefix+PHONE_VALUE),t));
    }
    static String smsOriginBank(String raw){
        return labelledBank(raw,ORIGIN_LABEL);
    }
    static String smsIdentitySuffix(String raw){
        String text=normalized(raw);
        String id=unique(Pattern.compile("\\b(?:cedula|ci|c\\.i\\.)\\s*[:=-]?\\s*(?:[vejgp]\\s*[-.]?\\s*)?([0-9]{5,10})(?![0-9])"),text);
        return id==null?null:"••••"+id.substring(id.length()-4);
    }
    /**
     * Read a reference only next to its label or on the immediately following
     * value line. Do not flatten the whole document for this field: a displaced
     * phone number can otherwise be mistaken for a reference.
     */
    static String receiptReference(String raw){
        if(raw==null)return null;
        String[] lines=raw.split("\\R");
        String found=null;
        for(int i=0;i<lines.length;i++){
            String line=normalized(lines[i]);
            Matcher label=OCR_REF_LABEL.matcher(line);
            while(label.find()){
                String tail=line.substring(label.end()).trim();
                String candidate;
                if(tail.isEmpty()){
                    int j=i+1;
                    while(j<lines.length&&normalized(lines[j]).isEmpty()&&j<=i+2)j++;
                    if(j>=lines.length||j>i+2)return null;
                    candidate=normalized(lines[j]);
                    if(!candidate.matches("[0-9]{6,18}"))return null;
                }else{
                    Matcher value=OCR_REF_VALUE.matcher(tail);
                    if(!value.find())return null;
                    candidate=value.group(1);
                    String rest=tail.substring(value.end()).trim();
                    if(rest.matches("^[.,;].*"))rest=rest.substring(1).trim();
                    if(!rest.isEmpty()&&!NEXT_FIELD.matcher(rest).find())return null;
                }
                // A Venezuelan mobile phone has a valid reference-length digit
                // sequence. In OCR this is ambiguous, not evidence of a reference.
                // Keep it unidentified rather than launching a search for a phone.
                if(normalizePhone(candidate)!=null)return null;
                if(found!=null&&!found.equals(candidate))return null;
                found=candidate;
            }
        }
        return found;
    }
    // OCR role fields must be explicitly labelled; next-line values are supported.
    private static String labelled(String raw,String role,java.util.function.Function<String,String> parser){
        String[] lines=raw.split("\\R"); String found=null;boolean seen=false;
        Pattern p=Pattern.compile("^\\s*"+role+"\\s*[:=-]?\\s*(.*)$");
        for(int i=0;i<lines.length;i++){
            Matcher m=p.matcher(normalized(lines[i]));if(!m.matches())continue;
            String v=m.group(1).trim();if(v.isEmpty()){for(int j=i+1;j<lines.length&&j<=i+3;j++){v=normalized(lines[j]);if(!v.isEmpty())break;}}
            String val=parser.apply(v);if(val==null)return null;
            if(seen&&!found.equals(val))return null;found=val;seen=true;
        }
        return found;
    }
    // A bank name can wrap onto the next line, including in two-column receipts.
    private static String labelledBank(String raw,String role){
        String[] lines=raw.split("\\R");
        Pattern p=Pattern.compile("^\\s*"+role+"\\s*[:=-]?\\s*(.*)$");
        String found=null;boolean seen=false;
        for(int i=0;i<lines.length;i++){
            Matcher m=p.matcher(normalized(lines[i]));if(!m.matches())continue;
            String value=m.group(1).trim();int last=i;
            if(value.isEmpty()){
                for(int j=i+1;j<lines.length&&j<=i+3;j++){value=normalized(lines[j]);if(!value.isEmpty()){last=j;break;}}
            }
            String known=bankName(value);
            if(known==null){
                // Only join an adjacent textual continuation, not another labelled field or number.
                for(int j=last+1;j<lines.length&&j<=last+2;j++){
                    String next=normalized(lines[j]);if(next.isEmpty())continue;
                    if(next.matches("[a-z][a-z .,-]{1,70}")&&!Pattern.compile("\\b(?:banco|banca|entidad|destino|receptor|beneficiario|emisor|origen|monto|importe|referencia|fecha|hora|telefono|celular|concepto|identificacion|operacion|clave|otp)\\b").matcher(next).find()){
                        String joined=value+" "+next;
                        if(bankName(joined)!=null||value.matches(".*\\b(?:de|del|la|los|las)$"))value=joined;
                    }
                    break;
                }
            }
            String val=receiptBankName(value);
            if(val==null||value.matches(".*\\b(?:de|del|la|los|las)$"))return null;
            if(seen&&!found.equals(val))return null;found=val;seen=true;
        }
        return found;
    }
    static String receiptOrigin(String raw){
        String labelledOrigin=labelledBank(raw,ORIGIN_LABEL);
        if(labelledOrigin!=null)return labelledOrigin;
        if(Pattern.compile("\\b"+ORIGIN_LABEL+"\\b").matcher(normalized(raw)).find())return null;
        // A bank name at the top is an indicative app header, not a destination claim.
        String[] lines=raw.split("\\R");int seen=0;String found=null;
        for(int i=0;i<lines.length;i++){
            String t=normalized(lines[i]);if(t.isEmpty())continue;if(++seen>16)break;
            if(Pattern.compile("\\b(?:destino|receptor|beneficiario|beneficiaria|origen|emisor|ordenante|pagador)\\b").matcher(t).find())break;
            // Stop at the transaction body, not at an arbitrary bank name in the details.
            if(Pattern.compile("\\b(?:monto|importe|referencia|fecha|hora|telefono|celular|pago enviado|pago realizado|comprobante)\\b").matcher(t).find())break;
            String name=headerBankName(t);if(name==null)continue;
            if(found!=null&&!found.equals(name))return null;found=name;
        }
        return found;
    }
    private static String headerBankName(String line){
        for(Bank bank:Bank.values())for(String alias:bank.aliases){
            if(line.matches(Pattern.quote(alias)+"(?: banco universal(?: s[ .]*a[ .]*c[ .]*a[ .]*)?)?"))return bank.label;
        }
        // Uncatalogued bank names are informational only, and only if explicitly named Banco/Banca.
        return receiptBankName(line.matches("(?:banco|banca)\\s+.*")?line:"");
    }
    static String receiptTime(String raw){
        // Ignore an isolated phone status-bar clock. Require a transaction label or a clock on a dated line.
        String t=normalized(raw);
        Pattern explicitTime=Pattern.compile("\\b(?:hora(?:\\s+(?:de\\s+(?:la\\s+)?operacion|del\\s+pago))?|fecha\\s+y\\s+hora)\\s*[:=-]?\\s*(?:[0-9]{1,2}[-/][0-9]{1,2}[-/][0-9]{2,4}\\s*)?([0-9]{1,2}:[0-9]{2}(?:\\s*[ap]\\.?m\\.?)?)");
        String labelledTime=unique(explicitTime,t);
        if(explicitTime.matcher(t).find())return labelledTime==null?null:time(labelledTime);
        String found=null;
        for(String line:raw.split("\\R")){
            String n=normalized(line);if(date(n)==null)continue;String value=time(n);if(value==null)continue;
            if(found!=null&&!found.equals(value))return null;found=value;
        }
        return found;
    }
    public static Receipt parseReceiptDetails(String raw){
        if(raw==null)return null;
        String t=normalized(raw);
        if(t.length()>5000||Pattern.compile("\\b(?:rechazad[oa]|fallid[oa]|reversad[oa]|anulad[oa]|cancelad[oa]|pendiente|clave|otp|codigo de seguridad)\\b").matcher(t).find())return null;
        String money=unique(MONEY,t);if(money==null&&!MONEY.matcher(t).find())money=unique(MONEY_LABEL,t);
        String r=receiptReference(raw),d=date(t);
        if(d==null&&!DATE.matcher(t).find()){String iso=unique(Pattern.compile("(?<![0-9])([0-9]{4}-[0-9]{2}-[0-9]{2})(?![0-9])"),t);try{if(iso!=null)d=LocalDate.parse(iso).toString();}catch(RuntimeException ignored){}}
        return new Receipt(cents(money),r,d,receiptTime(raw),labelledBank(raw,RECEIVER_LABEL),receiptOrigin(raw),labelled(raw,PAYER_LABEL,BankEngine::normalizePayerPhone));
    }
    static Receipt parseReceiptLayout(String raw,List<ReceiptLayout.Line> lines){
        // Keep the rejection checks on the complete OCR transcription, independent of geometry.
        if(parseReceiptDetails(raw)==null)return null;
        return parseReceiptDetails(ReceiptLayout.readingOrder(raw,lines));
    }
    public static Receipt enteredDetails(String amount,String ref,String date,String time,String receiver,String origin,String phone){
        String d=BankEngine.date(date.trim());if(d==null){try{d=LocalDate.parse(date.trim()).toString();}catch(RuntimeException ignored){}}
        String tm=time.trim().matches("(?i)[0-9]{1,2}:[0-9]{2}(?:\\s*[ap]\\.?m\\.?)?")?BankEngine.time(normalized(time)):null;
        return new Receipt(cents(amount.trim()),ref.trim().matches("[0-9]{6,18}")?ref.trim():null,d,tm,receiptBankName(receiver),receiptBankName(origin),normalizePayerPhone(phone));
    }
    static Check bankCheck(String receiptBank,Bank smsBank){
        String canonical=bankName(receiptBank);
        return canonical==null?new Check("Banco receptor",receiptBank,smsBank.label,Status.NOT_COMPARABLE):new Check("Banco receptor",canonical,smsBank.label);
    }
    static Check phoneCheck(String a,String b){
        if(a==null||b==null)return new Check("Teléfono del pagador",a,b,Status.NOT_COMPARABLE);
        if(a.indexOf('*')<0&&b.indexOf('*')<0)return new Check("Teléfono del pagador",a,b);
        int overlapping=0;
        for(int i=0;i<11;i++){
            char x=a.charAt(i),y=b.charAt(i);
            if(x=='*'||y=='*')continue;
            if(x!=y)return new Check("Teléfono del pagador",a,b,Status.DIFFERENT);
            if(i>=2)overlapping++;
        }
        // The common prefix 04 is not meaningful. Compare at least four other visible digits
        // to report a partial match; never treat masked digits as a full match.
        return new Check("Teléfono del pagador",a,b,overlapping>=4?Status.PARTIAL:Status.NOT_COMPARABLE);
    }
    public static Comparison compareDetails(Receipt r,Payment s){
        if(r==null||s==null)throw new IllegalArgumentException("Sources required");
        return new Comparison(Arrays.asList(
            bankCheck(r.receiver,s.bank),
            new Check("Monto (Bs.)",r.cents>0?r.amount():null,s.amount()),
            new Check("Referencia completa",r.reference,s.reference),
            new Check("Fecha",r.date,s.date),
            new Check("Hora",r.time,s.time),
            phoneCheck(r.payerPhone,s.payerPhone)
        ));
    }
    /** Exact reference only; never construct a search out of the entire receipt or credentials. */
    public static String searchReference(String raw){
        if(raw==null)return null;String q=raw.trim();return q.matches("[0-9]{6,18}")?q:null;
    }
}
