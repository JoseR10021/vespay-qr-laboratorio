package ve.cobrolab.app;

/**
 * Display-only framing of screenshots with black letterboxing.
 * Never changes the bitmap used by OCR or the original full-size viewer.
 */
final class ReceiptFraming {
    interface Rows { void read(int y,int[] pixels); }
    static final class Frame {
        final int top,bottom;
        Frame(int top,int bottom){this.top=top;this.bottom=bottom;}
        int height(){return bottom-top;}
    }
    private ReceiptFraming(){}

    static Frame find(int width,int height,Rows rows){
        if(width<100||height<200)return new Frame(0,height);
        int[] pixels=new int[width];
        int limit=(int)(height*.34),minimum=Math.max(16,(int)(height*.07));
        int margin=Math.max(3,(int)(height*.008));
        int top=0,bottom=0;
        // A uniformly dark outer band must lead into clearly different content.
        while(top<=limit){rows.read(top,pixels);if(!blackRow(pixels))break;top++;}
        if(top<minimum||top>limit)top=0;

        int markerRows=0,markerHeight=Math.max(2,height/100);
        boolean markerEnded=false,markerSeen=false;
        while(bottom<=limit){
            rows.read(height-1-bottom,pixels);
            if(blackRow(pixels)){
                if(markerSeen)markerEnded=true;
            }else{
                // Android screenshots can include a single centered navigation
                // pill at the extreme bottom. Only skip the narrowly defined
                // grayscale shape, and never an arbitrary line of text.
                if(bottom>height/30||markerEnded||markerRows>=markerHeight||!navigationPillRow(pixels))break;
                markerSeen=true;markerRows++;
            }
            bottom++;
        }
        if(bottom<minimum||bottom>limit)bottom=0;
        if(top+bottom==0||height-top-bottom<height*.42)return new Frame(0,height);
        return new Frame(top==0?0:Math.max(0,top-margin),
            bottom==0?height:Math.min(height,height-bottom+margin));
    }

    private static boolean black(int c){return (c>>>24)==0||((c>>>16&255)<=20&&(c>>>8&255)<=20&&(c&255)<=20);}
    private static boolean blackRow(int[] pixels){
        for(int p:pixels)if(!black(p))return false;
        return true;
    }
    private static boolean navigationPillRow(int[] pixels){
        int first=-1,last=-1,nonBlack=0,min=256,max=-1;
        for(int x=0;x<pixels.length;x++){
            int p=pixels[x];if(black(p))continue;
            int r=p>>>16&255,g=p>>>8&255,b=p&255;
            if(Math.max(r,Math.max(g,b))-Math.min(r,Math.min(g,b))>12)return false;
            if(first<0)first=x;last=x;nonBlack++;min=Math.min(min,r);max=Math.max(max,r);
        }
        if(first<0)return false;
        int span=last-first+1,w=pixels.length;
        return span>=w*.12&&span<=w*.45&&nonBlack>=span*.98
            &&Math.abs((first+last)/2.0-(w-1)/2.0)<=w*.06&&max-min<=96;
    }
}
