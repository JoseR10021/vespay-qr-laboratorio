package ve.cobrolab.app;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Orders OCR lines by their physical rows rather than the recognizer's block order. */
final class ReceiptLayout {
    private ReceiptLayout(){}
    static final class Line {
        final String text;
        final int left,top,right,bottom;
        Line(String text,int left,int top,int right,int bottom){
            this.text=text;this.left=left;this.top=top;this.right=right;this.bottom=bottom;
        }
        double center(){return (top+(double)bottom)/2.0;}
        int height(){return bottom-top;}
    }
    private static final class Row {
        final List<Line> lines=new ArrayList<>();
        final Line anchor;
        Row(Line anchor){this.anchor=anchor;lines.add(anchor);}
        double distance(Line line){return Math.abs(anchor.center()-line.center());}
        boolean accepts(Line line){
            if(distance(line)>0.60*Math.min(anchor.height(),line.height()))return false;
            for(Line existing:lines){
                int overlap=Math.min(existing.right,line.right)-Math.max(existing.left,line.left);
                if(overlap>Math.min(existing.right-existing.left,line.right-line.left)*0.20)return false;
            }
            return true;
        }
        String text(){
            lines.sort(Comparator.comparingInt(l->l.left));
            List<String> pieces=new ArrayList<>();
            for(Line l:lines)pieces.add(l.text.trim());
            return String.join(" ",pieces);
        }
    }
    static String readingOrder(String raw,List<Line> input){
        if(input==null||input.isEmpty()||input.size()>500)return raw;
        List<Line> lines=new ArrayList<>();
        for(Line line:input){
            if(line==null||line.text==null||line.text.trim().isEmpty()||line.height()<=0||line.right<=line.left)return raw;
            lines.add(line);
        }
        lines.sort(Comparator.comparingDouble(Line::center).thenComparingInt(l->l.left));
        List<Row> rows=new ArrayList<>();
        for(Line line:lines){
            Row nearest=null;
            for(Row r:rows)if(r.accepts(line)&&(nearest==null||r.distance(line)<nearest.distance(line)))nearest=r;
            if(nearest==null)rows.add(new Row(line));else nearest.lines.add(line);
        }
        rows.sort(Comparator.comparingDouble(r->r.anchor.center()));
        List<String> ordered=new ArrayList<>();
        for(Row r:rows)ordered.add(r.text());
        return String.join("\n",ordered);
    }
}
