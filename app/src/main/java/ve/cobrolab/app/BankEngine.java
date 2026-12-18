package ve.cobrolab.app;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.*;
import java.util.regex.*;

public final class BankEngine {
    private BankEngine() {}
    public enum Bank {
        BDV("Banco de Venezuela", "2661,2662"),
        BANESCO("Banesco", "823"),
        MERCANTIL("Mercantil", "500"),
        BANCARIBE("Bancaribe", "");
        public final String label, candidateSenders;
        Bank(String label, String candidates) { this.label=label; this.candidateSenders=candidates; }
    }
    public static final class Payment {
        public final Bank bank;
        public final long cents;
        public final String reference, date, time;
        public Payment(Bank bank, long cents, String reference, String date, String time) {
            this.bank=bank; this.cents=cents; this.reference=reference; this.date=date; this.time=time;
        }
        public String key() { return bank.name()+":"+date+":"+reference+":"+cents; }
        public String amount() { return String.format(Locale.US, "%d,%02d", cents/100, cents%100); }
    }

    private static String normalized(String text) {
        if (text==null) return "";
        return Normalizer.normalize(text, Normalizer.Form.NFD)
            .replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT)
            .replace('\u00a0',' ').replaceAll("\\s+", " ").trim();
    }
    private static final String AMOUNT = "((?:[0-9]{1,3}(?:[.,][0-9]{3})+|[0-9]+)[.,][0-9]{2})(?![0-9]|[.,][0-9])";
    private static final Pattern MONEY = Pattern.compile("(?<![a-z])(?:bs\\.?|ves)\\s*"+AMOUNT);
    private static final Pattern MONEY_LABEL=Pattern.compile("(?<![a-z])(?:monto|importe|total)\\s*:?\\s*"+AMOUNT);
    private static final Pattern REF=Pattern.compile("(?<![a-z])(?:numero\\s+de\\s+referencia|referencia|ref\\.?|numero\\s+de\\s+operacion|nro\\.?\\s+de\\s+operacion)\\s*[:#-]?\\s*([0-9]{6,18})(?![0-9])");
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
    public static boolean senderAllowed(String configured, String sender) {
        if(sender==null||configured==null||sender.isEmpty())return false;
        String candidate=sender.trim().toLowerCase(Locale.ROOT);
        for(String s:configured.split(",")) if(!s.trim().isEmpty()&&s.trim().toLowerCase(Locale.ROOT).equals(candidate))return true;
        return false;
    }
    public static boolean validSenders(String s) {
        if(s==null||s.trim().isEmpty()||s.length()>100)return false;
        for(String part:s.split(",",-1)) if(!part.trim().matches("[A-Za-z0-9+_-]{2,20}"))return false;
        return true;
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
        }
        if(!incoming) return null;
        long c=cents(unique(MONEY,t)); String r=unique(REF,t),d=date(t), tm=time(t);
        if(c<=0||r==null||d==null||tm==null)return null;
        if(bank!=Bank.BANCARIBE&&r.length()!=12)return null;
        return new Payment(bank,c,r,d,tm);
    }
    public static Payment parseReceipt(Bank bank,String raw) {
        String t=normalized(raw);
        if(t.length()>5000||Pattern.compile("\\b(?:rechazad[oa]|fallid[oa]|reversad[oa]|anulad[oa]|cancelad[oa]|pendiente|clave|otp|codigo de seguridad)\\b").matcher(t).find())return null;
        String money=unique(MONEY,t);
        if(money==null) {
            if(MONEY.matcher(t).find())return null; // ambiguous currencies
            money=unique(MONEY_LABEL,t);
        }
        long c=cents(money); String r=unique(REF,t), d=date(t);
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
}
