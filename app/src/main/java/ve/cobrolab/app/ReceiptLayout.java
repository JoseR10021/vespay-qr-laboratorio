package ve.cobrolab.app;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** Orders OCR lines by physical rows, compensating for rotation of a photographed screen. */
final class ReceiptLayout {
    private ReceiptLayout(){}
    static final class Line {
        final String text;
        final int left,top,right,bottom;
        final double x,y,slope,inkHeight;
        Line(String text,int left,int top,int right,int bottom){
            this(text,left,top,right,bottom,null);
        }
        // ML Kit's four corner points, clockwise from the top left. The bounding
        // rectangle alone cannot describe a slanted text line.
        Line(String text,int left,int top,int right,int bottom,int[] corners){
            this.text=text;this.left=left;this.top=top;this.right=right;this.bottom=bottom;
            double cx=(left+(double)right)/2,cy=(top+(double)bottom)/2;
            double angle=Double.NaN,height=bottom-top;
            if(corners!=null&&corners.length==8){
                double dx=(corners[2]-corners[0]+corners[4]-corners[6])/2.0;
                double dy=(corners[3]-corners[1]+corners[5]-corners[7])/2.0;
                if(dx>5&&Math.abs(dy/dx)<=0.45){
                    angle=dy/dx;
                    cx=(corners[0]+(double)corners[2]+corners[4]+corners[6])/4;
                    cy=(corners[1]+(double)corners[3]+corners[5]+corners[7])/4;
                    double sideX=(corners[6]-corners[0]+corners[4]-corners[2])/2.0;
                    double sideY=(corners[7]-corners[1]+corners[5]-corners[3])/2.0;
                    double corrected=sideY-angle*sideX;
                    if(corrected>0)height=corrected;
                }
            }
            x=cx;y=cy;slope=angle;inkHeight=height;
        }
        double center(double angle){return y-angle*x;}
        double height(){return inkHeight;}
    }
    private static double rotation(List<Line> lines){
        List<Double> angles=new ArrayList<>();
        for(Line line:lines)if(Double.isFinite(line.slope))angles.add(line.slope);
        if(angles.size()<3)return 0;
        angles.sort(Double::compare);
        int middle=angles.size()/2;
        return angles.size()%2==0?(angles.get(middle-1)+angles.get(middle))/2:angles.get(middle);
    }
    private static final class Row {
        final List<Line> lines=new ArrayList<>();
        final Line anchor;
        final double angle;
        Row(Line anchor,double angle){this.anchor=anchor;this.angle=angle;lines.add(anchor);}
        double distance(Line line){return Math.abs(anchor.center(angle)-line.center(angle));}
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
        double angle=rotation(lines);
        lines.sort(Comparator.comparingDouble((Line l)->l.center(angle)).thenComparingInt(l->l.left));
        List<Row> rows=new ArrayList<>();
        for(Line line:lines){
            Row nearest=null;
            for(Row r:rows)if(r.accepts(line)&&(nearest==null||r.distance(line)<nearest.distance(line)))nearest=r;
            if(nearest==null)rows.add(new Row(line,angle));else nearest.lines.add(line);
        }
        rows.sort(Comparator.comparingDouble(r->r.anchor.center(angle)));
        List<String> ordered=new ArrayList<>();
        for(Row r:rows)ordered.add(r.text());
        return String.join("\n",ordered);
    }
}
