package ve.cobrolab.app;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Native Android result panel, based on the user's dark result-card reference. */
final class ResultCard extends LinearLayout {
    private static final int PANEL=0xff1b1b1b, BORDER=0xff343434, WHITE=0xfff8f8f8, SUB=0xffb5b5b5,
        GREEN=0xff00c45d, RED=0xffff7373, AMBER=0xffffc66b,
        WARN_BG=0xfffff4df, WARN_INK=0xff77510a;
    private static final int CHECK=0,CROSS=1,PARTIAL=2,UNKNOWN=3,ALERT=4;
    ResultCard(Context context,ResultSummary summary,boolean demo){
        super(context);
        setOrientation(VERTICAL);
        setPadding(dp(16),dp(19),dp(16),dp(16));
        setBackground(shape(PANEL,BORDER,16));
        if(demo){
            TextView mark=text("SIMULACIÓN · DATOS FICTICIOS",12,AMBER,true);
            mark.setPadding(0,0,0,dp(9));addView(mark);
        }
        int tone=summary.tone==ResultSummary.Tone.FULL?GREEN:summary.tone==ResultSummary.Tone.MISMATCH?RED:AMBER;
        int kind=summary.tone==ResultSummary.Tone.FULL?CHECK:summary.tone==ResultSummary.Tone.MISMATCH?CROSS:ALERT;
        LinearLayout headline=new LinearLayout(context);headline.setOrientation(HORIZONTAL);headline.setGravity(Gravity.CENTER_VERTICAL);
        Symbol large=new Symbol(context,tone,kind,true);
        headline.addView(large,new LayoutParams(dp(31),dp(31)));
        LinearLayout heading=new LinearLayout(context);heading.setOrientation(VERTICAL);heading.setPadding(dp(10),0,0,0);
        TextView percent=text(summary.heading(),24,tone,true);
        percent.setIncludeFontPadding(false);percent.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        heading.addView(percent,new LayoutParams(-1,-2));
        TextView extra=text(summary.explanation(),14,SUB,false);extra.setPadding(0,dp(5),0,0);
        heading.addView(extra,new LayoutParams(-1,-2));
        headline.addView(heading,new LayoutParams(0,-2,1f));
        addView(headline,new LayoutParams(-1,-2));
        View divider=new View(context);divider.setBackgroundColor(BORDER);
        LayoutParams dividerParams=new LayoutParams(-1,dp(1));dividerParams.topMargin=dp(21);dividerParams.bottomMargin=dp(10);
        addView(divider,dividerParams);
        for(ResultSummary.Row row:summary.rows)addCheck(row);
        LinearLayout warning=new LinearLayout(context);warning.setOrientation(HORIZONTAL);warning.setGravity(Gravity.TOP);
        warning.setPadding(dp(13),dp(13),dp(13),dp(13));warning.setBackground(shape(WARN_BG,0,9));
        Symbol alert=new Symbol(context,WARN_INK,ALERT,false);
        LayoutParams alertParams=new LayoutParams(dp(18),dp(18));alertParams.topMargin=dp(2);warning.addView(alert,alertParams);
        TextView warningText=text(ResultSummary.WARNING,14,WARN_INK,false);
        warningText.setPadding(dp(9),0,0,0);warningText.setLineSpacing(dp(2),1.05f);
        warning.addView(warningText,new LayoutParams(0,-2,1f));
        LayoutParams wp=new LayoutParams(-1,-2);wp.topMargin=dp(14);addView(warning,wp);
    }
    private void addCheck(ResultSummary.Row row){
        Context c=getContext();
        BankEngine.Status status=row.check.status;
        int color=status==BankEngine.Status.MATCH?GREEN:status==BankEngine.Status.DIFFERENT?RED:AMBER;
        int kind=status==BankEngine.Status.MATCH?CHECK:status==BankEngine.Status.DIFFERENT?CROSS:status==BankEngine.Status.PARTIAL?PARTIAL:UNKNOWN;
        LinearLayout line=new LinearLayout(c);line.setOrientation(HORIZONTAL);line.setGravity(Gravity.CENTER_VERTICAL);
        line.setMinimumHeight(dp(43));line.setPadding(0,dp(8),0,dp(8));
        TextView label=text(row.label,16,WHITE,false);
        label.setPadding(0,0,dp(8),0);
        line.addView(label,new LayoutParams(0,-2,1.3f));
        LinearLayout right=new LinearLayout(c);right.setOrientation(HORIZONTAL);right.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        Symbol symbol=new Symbol(c,color,kind,false);right.addView(symbol,new LayoutParams(dp(15),dp(15)));
        TextView statusText=text(row.status,14,color,false);statusText.setPadding(dp(7),0,0,0);statusText.setGravity(Gravity.END);
        right.addView(statusText,new LayoutParams(0,-2,1f));
        line.addView(right,new LayoutParams(0,-2,1f));
        addView(line,new LayoutParams(-1,-2));
        if(row.showValues()){
            // Preserve the actual two source values; an absent field is never imputed.
            TextView values=text("Comprobante: "+present(row.check.receipt)+"\nSMS: "+present(row.check.sms),12,SUB,false);
            values.setPadding(0,0,0,dp(8));addView(values,new LayoutParams(-1,-2));
        }
    }
    private static String present(String value){return value==null?"No consta":value;}
    private TextView text(String value,int sp,int color,boolean bold){
        TextView t=new TextView(getContext());t.setText(value);t.setTextColor(color);t.setTextSize(sp);
        t.setTypeface(Typeface.DEFAULT,bold?Typeface.BOLD:Typeface.NORMAL);t.setLineSpacing(dp(1),1f);return t;
    }
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int border,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1),border);return d;
    }
    /** Simple shapes rather than font-dependent emoji; labels carry the same status accessibly. */
    private static final class Symbol extends View {
        private final int color,kind;private final boolean filled;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Symbol(Context c,int color,int kind,boolean filled){
            super(c);this.color=color;this.kind=kind;this.filled=filled;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }
        @Override protected void onDraw(Canvas canvas){
            super.onDraw(canvas);
            float size=Math.min(getWidth(),getHeight());
            if(size<=0)return;
            canvas.save();canvas.translate((getWidth()-size)/2,(getHeight()-size)/2);canvas.scale(size/24f,size/24f);
            p.setColor(color);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);
            p.setStrokeWidth(1.9f);p.setStyle(Paint.Style.STROKE);
            if(kind==ALERT){
                Path triangle=new Path();triangle.moveTo(12,2.4f);triangle.lineTo(22,20.8f);triangle.lineTo(2,20.8f);triangle.close();
                canvas.drawPath(triangle,p);
                canvas.drawLine(12,8.7f,12,13.8f,p);p.setStyle(Paint.Style.FILL);canvas.drawCircle(12,17.1f,1,p);
            }else{
                p.setStyle(filled?Paint.Style.FILL:Paint.Style.STROKE);
                canvas.drawCircle(12,12,10.5f,p);
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(filled?2.45f:1.75f);p.setColor(filled?PANEL:color);
                if(kind==CHECK){
                    Path tick=new Path();tick.moveTo(7.5f,12.2f);tick.lineTo(10.6f,15.2f);tick.lineTo(16.7f,8.8f);canvas.drawPath(tick,p);
                }else if(kind==CROSS){
                    canvas.drawLine(8.5f,8.5f,15.5f,15.5f,p);canvas.drawLine(15.5f,8.5f,8.5f,15.5f,p);
                }else if(kind==PARTIAL){
                    canvas.drawLine(8,12,16,12,p);
                }else{
                    canvas.drawLine(12,7.5f,12,12.7f,p);p.setStyle(Paint.Style.FILL);canvas.drawCircle(12,16,1,p);
                }
            }
            canvas.restore();
        }
    }
}
