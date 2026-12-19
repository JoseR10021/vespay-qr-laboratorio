package ve.cobrolab.app;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;

/** Fits the useful area within the existing preview frame without copying the bitmap. */
final class ReceiptFrameDrawable extends Drawable {
    private final Bitmap image;
    private final Rect source;
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    ReceiptFrameDrawable(Bitmap image,ReceiptFraming.Frame frame){
        this.image=image;
        source=new Rect(0,frame.top,image.getWidth(),frame.bottom);
    }
    @Override public int getIntrinsicWidth(){return source.width();}
    @Override public int getIntrinsicHeight(){return source.height();}
    @Override public void draw(Canvas canvas){
        if(!image.isRecycled())canvas.drawBitmap(image,source,getBounds(),paint);
    }
    @Override public void setAlpha(int alpha){paint.setAlpha(alpha);invalidateSelf();}
    @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);invalidateSelf();}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
