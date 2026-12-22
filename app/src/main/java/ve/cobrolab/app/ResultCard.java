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
import static ve.cobrolab.app.AppPalette.*;

/** A consistent, always-visible comparison of both original source values. */
final class ResultCard extends LinearLayout {
    private static final int CHECK=0,CROSS=1,PARTIAL=2,UNKNOWN=3,ALERT=4;
    ResultCard(Context context,ResultSummary summary){
        super(context);
        setOrientation(VERTICAL);
        setPadding(dp(15),dp(17),dp(15),dp(15));
        setBackground(shape(BRAND,0,10));
        int tone=(summary.tone==ResultSummary.Tone.FULL||summary.tone==ResultSummary.Tone.AUTOMATIC)?RESULT_MATCH:(summary.tone==ResultSummary.Tone.MISMATCH||summary.tone==ResultSummary.Tone.REVIEW||summary.tone==ResultSummary.Tone.AUTOMATIC_REVIEW)?RESULT_DIFFERENT:RESULT_UNCERTAIN;
        int kind=(summary.tone==ResultSummary.Tone.FULL||summary.tone==ResultSummary.Tone.AUTOMATIC)?CHECK:summary.tone==ResultSummary.Tone.MISMATCH?CROSS:ALERT;
        LinearLayout headline=new LinearLayout(context);headline.setOrientation(HORIZONTAL);headline.setGravity(Gravity.CENTER_VERTICAL);
        Symbol large=new Symbol(context,tone,kind,true);
        headline.addView(large,new LayoutParams(dp(29),dp(29)));
        LinearLayout heading=new LinearLayout(context);heading.setOrientation(VERTICAL);heading.setPadding(dp(9),0,0,0);
        TextView resultTitle=text(summary.verdictLabel(),16,tone,true);
        heading.addView(resultTitle,new LayoutParams(-1,-2));
        TextView percent=text(summary.heading(),24,PAPER,true);
        percent.setIncludeFontPadding(false);percent.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
        heading.addView(percent,new LayoutParams(-1,-2));
        TextView extra=text(summary.explanation(),13,RESULT_MUTED,false);extra.setPadding(0,dp(5),0,0);
        heading.addView(extra,new LayoutParams(-1,-2));
        headline.addView(heading,new LayoutParams(0,-2,1f));
        addView(headline,new LayoutParams(-1,-2));
        addDivider(15,3);
        for(ResultSummary.Row row:summary.rows){
            addCheck(row,summary.sourceLabel);
            addDivider(2,2);
        }
        LinearLayout warning=new LinearLayout(context);warning.setOrientation(HORIZONTAL);warning.setGravity(Gravity.TOP);
        warning.setPadding(dp(12),dp(12),dp(12),dp(12));warning.setBackground(shape(PAPER,0,8));
        Symbol alert=new Symbol(context,BRAND,ALERT,false);
        LayoutParams alertParams=new LayoutParams(dp(18),dp(18));alertParams.topMargin=dp(2);warning.addView(alert,alertParams);
        TextView warningText=text(ResultSummary.WARNING,13,BRAND,false);
        warningText.setPadding(dp(8),0,0,0);warningText.setLineSpacing(dp(2),1.05f);
        warning.addView(warningText,new LayoutParams(0,-2,1f));
        LayoutParams wp=new LayoutParams(-1,-2);wp.topMargin=dp(12);addView(warning,wp);
    }
    private void addDivider(int top,int bottom){
        View divider=new View(getContext());divider.setBackgroundColor(RESULT_LINE);
        LayoutParams p=new LayoutParams(-1,dp(1));p.topMargin=dp(top);p.bottomMargin=dp(bottom);
        addView(divider,p);
    }
    private void addCheck(ResultSummary.Row row,String sourceLabel){
        Context c=getContext();
        BankEngine.Status status=row.check.status;
        int color=status==BankEngine.Status.MATCH?RESULT_MATCH:status==BankEngine.Status.DIFFERENT?RESULT_DIFFERENT:RESULT_UNCERTAIN;
        int kind=status==BankEngine.Status.MATCH?CHECK:status==BankEngine.Status.DIFFERENT?CROSS:status==BankEngine.Status.PARTIAL?PARTIAL:UNKNOWN;
        LinearLayout item=new LinearLayout(c);item.setOrientation(VERTICAL);item.setPadding(0,dp(10),0,dp(10));
        LinearLayout line=new LinearLayout(c);line.setOrientation(HORIZONTAL);line.setGravity(Gravity.CENTER_VERTICAL);
        TextView label=text(row.label,15,PAPER,true);
        label.setPadding(0,0,dp(5),0);
        line.addView(label,new LayoutParams(0,-2,1.3f));
        LinearLayout right=new LinearLayout(c);right.setOrientation(HORIZONTAL);right.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        Symbol symbol=new Symbol(c,color,kind,false);right.addView(symbol,new LayoutParams(dp(15),dp(15)));
        TextView statusText=text(row.status,12,color,true);statusText.setPadding(dp(5),0,0,0);statusText.setGravity(Gravity.END);
        right.addView(statusText,new LayoutParams(0,-2,1f));
        line.addView(right,new LayoutParams(0,-2,1f));
        item.addView(line,new LayoutParams(-1,-2));
        // Both independently extracted, read-only values are shown on EVERY row,
        // never copied from the other source or hidden on a 100% match.
        LinearLayout values=new LinearLayout(c);values.setOrientation(HORIZONTAL);values.setGravity(Gravity.TOP);
        values.setPadding(0,dp(8),0,0);
        if(getResources().getConfiguration().fontScale>1.3f){
            // Preserve full values at enlarged accessibility text sizes.
            values.setOrientation(VERTICAL);
            values.addView(valueColumn("Comprobante",row.receiptValue),new LayoutParams(-1,-2));
            LayoutParams second=new LayoutParams(-1,-2);second.topMargin=dp(6);
            values.addView(valueColumn(sourceLabel,row.smsValue),second);
        }else{
            LayoutParams first=new LayoutParams(0,-2,1f);first.rightMargin=dp(6);
            values.addView(valueColumn("Comprobante",row.receiptValue),first);
            LayoutParams second=new LayoutParams(0,-2,1f);second.leftMargin=dp(6);
            values.addView(valueColumn(sourceLabel,row.smsValue),second);
        }
        item.addView(values,new LayoutParams(-1,-2));
        addView(item,new LayoutParams(-1,-2));
    }
    private LinearLayout valueColumn(String source,String value){
        LinearLayout column=new LinearLayout(getContext());column.setOrientation(VERTICAL);
        TextView label=text(source,11,RESULT_MUTED,false);
        label.setIncludeFontPadding(false);column.addView(label);
        TextView data=text(value,14,PAPER,true);data.setPadding(0,dp(4),0,0);
        data.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);data.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
        data.setFontFeatureSettings("'tnum'");data.setTextIsSelectable(false);
        column.addView(data,new LayoutParams(-1,-2));return column;
    }
    private TextView text(String value,int sp,int color,boolean bold){
        TextView t=new TextView(getContext());t.setText(value);t.setTextColor(color);t.setTextSize(sp);
        t.setTypeface(Typeface.DEFAULT,bold?Typeface.BOLD:Typeface.NORMAL);t.setLineSpacing(dp(1),1f);return t;
    }
    private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
    private GradientDrawable shape(int color,int border,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(border!=0)d.setStroke(dp(1),border);return d;
    }
    /** Status is conveyed by a shape, a label, and a restrained semantic color. */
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
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(filled?2.45f:1.75f);p.setColor(filled?BRAND:color);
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
