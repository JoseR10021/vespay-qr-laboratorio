package ve.cobrolab.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Display-only projection of the six comparisons. Never changes the compared data. */
final class ResultSummary {
    enum Tone { FULL, MISMATCH, UNCERTAIN, AUTOMATIC, REVIEW, AUTOMATIC_REVIEW }
    final ReceiptSimilarity score;
    final Tone tone;
    final List<Row> rows;
    final String sourceLabel;
    final PaymentMatcher.Status automaticReview;
    static final class Row {
        final BankEngine.Check check;
        final String label, status, receiptValue, smsValue;
        Row(BankEngine.Check check,boolean automatic){
            this.check=check;
            label=check.label.equals("Referencia completa")?"Referencia bancaria":check.label;
            // Each column is independent, even when both normalized values match.
            receiptValue=present(check.receipt);
            smsValue=present(check.sms);
            switch(check.status){
                case MATCH:status="Coincide";break;
                case DIFFERENT:status="No coincide";break;
                case PARTIAL:status=automatic&&(check.label.equals("Fecha")||check.label.equals("Hora"))?"Dentro de ventana":"Coincidencia parcial";break;
                default:status="No comparable";break;
            }
        }
        private static String present(String value){return value==null?"No consta":value;}
    }
    private ResultSummary(BankEngine.Comparison comparison,boolean automatic,boolean review,PaymentMatcher.Status automaticReview){
        this.automaticReview=automaticReview;
        sourceLabel=automatic||automaticReview!=null?"Aviso del banco":"SMS banco";
        score=ReceiptSimilarity.from(comparison);
        tone=automaticReview!=null?Tone.AUTOMATIC_REVIEW:automatic?Tone.AUTOMATIC:review?Tone.REVIEW:comparison.allMatch()&&score.total>0?Tone.FULL:comparison.different()?Tone.MISMATCH:Tone.UNCERTAIN;
        List<Row> ordered=new ArrayList<>();
        for(BankEngine.Check check:comparison.checks)ordered.add(new Row(check,automatic));
        ordered.sort(Comparator.comparingInt(row->rank(row.check.label)));
        rows=Collections.unmodifiableList(ordered);
    }
    private static int rank(String label){
        switch(label){
            case "Monto (Bs.)":return 0;
            case "Referencia completa":return 1;
            case "Fecha":return 2;
            case "Hora":return 3;
            case "Banco receptor":return 4;
            case "Teléfono del pagador":return 5;
            default:return 6;
        }
    }
    static ResultSummary from(BankEngine.Comparison comparison){return new ResultSummary(comparison,false,false,null);}
    static ResultSummary fromAutomatic(BankEngine.Comparison comparison){return new ResultSummary(comparison,true,false,null);}
    static ResultSummary fromReview(BankEngine.Comparison comparison){return new ResultSummary(comparison,false,true,null);}
    static ResultSummary fromAutomaticReview(BankEngine.Comparison comparison,PaymentMatcher.Status reason){
        if(reason==null)throw new IllegalArgumentException("Review reason required");
        switch(reason){
            case AMOUNT_DIFFERENT:case TIME_DIFFERENT:case PARTIAL_REVIEW:case NEEDS_REVIEW:
                return new ResultSummary(comparison,false,false,reason);
            default:throw new IllegalArgumentException("No comparable candidate");
        }
    }
    String verdictLabel(){
        if(automaticReview!=null)switch(automaticReview){
            case AMOUNT_DIFFERENT:return "Monto diferente · no conciliado";
            case TIME_DIFFERENT:return "Fecha/hora fuera de ventana · no conciliado";
            case PARTIAL_REVIEW:return "Referencia parcial · no conciliado";
            default:return "Datos por revisar · no conciliado";
        }
        return tone==Tone.REVIEW?"Origen no verificado · revisar":tone==Tone.AUTOMATIC?"Aviso conciliado":tone==Tone.FULL?"¡Cuadró!":tone==Tone.MISMATCH?"¡Ojo! No cuadra":"Comparación incompleta";}
    String heading(){return score.percent+" % de similitud";}
    String explanation(){if(tone==Tone.AUTOMATIC_REVIEW)return score.matches+" de "+score.total+" criterios idénticos. Este aviso no fue conciliado. Revisa los valores y consulta los fondos en tu banco.";if(tone==Tone.REVIEW)return "La similitud del texto no autentica el remitente. Consulta el movimiento real en tu banco.";if(tone==Tone.AUTOMATIC)return "Referencia y monto exactos; fecha/hora dentro de ventana. "+score.matches+" de "+score.total+" criterios idénticos.";return score.matches+" de "+score.total+" criterios coinciden plenamente";}
    static final String WARNING="CuadraYA solo compara los datos del capture con el aviso bancario recibido en tu teléfono. La coincidencia no garantiza el abono. Consulta los movimientos de tu cuenta en tu banca para confirmar la recepción.";
}
