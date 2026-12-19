package ve.cobrolab.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.ScaleGestureDetector;
import android.view.View;

/** Local bitmap viewer; bounded pinch zoom, panning and double-tap reset. */
final class ReceiptZoomView extends View {
    private final Bitmap image;
    private final Matrix transform=new Matrix();
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final ScaleGestureDetector pinch;
    private final GestureDetector gestures;
    private float base=1f,scale=1f;
    ReceiptZoomView(Context context,Bitmap bitmap){
        super(context);image=bitmap;
        setContentDescription("Imagen del comprobante. Pellizca para ampliar.");setFocusable(true);
        pinch=new ScaleGestureDetector(context,new ScaleGestureDetector.SimpleOnScaleGestureListener(){
            @Override public boolean onScale(ScaleGestureDetector d){
                float target=Math.max(base,Math.min(base*6f,scale*d.getScaleFactor()));
                if(scale>0){float factor=target/scale;transform.postScale(factor,factor,d.getFocusX(),d.getFocusY());scale=target;}
                constrain();invalidate();return true;
            }
        });
        gestures=new GestureDetector(context,new GestureDetector.SimpleOnGestureListener(){
            @Override public boolean onDown(MotionEvent e){return true;}
            @Override public boolean onScroll(MotionEvent a,MotionEvent b,float dx,float dy){
                if(!pinch.isInProgress()&&scale>base){transform.postTranslate(-dx,-dy);constrain();invalidate();}return true;
            }
            @Override public boolean onDoubleTap(MotionEvent e){
                if(scale>base*1.1f)fit();else{transform.postScale(2f,2f,e.getX(),e.getY());scale=base*2f;constrain();invalidate();}return true;
            }
        });
    }
    private void fit(){
        if(getWidth()<=0||getHeight()<=0)return;
        base=Math.min(getWidth()/(float)image.getWidth(),getHeight()/(float)image.getHeight());scale=base;
        transform.reset();transform.setScale(base,base);
        transform.postTranslate((getWidth()-image.getWidth()*base)/2f,(getHeight()-image.getHeight()*base)/2f);
        invalidate();
    }
    private void constrain(){
        RectF r=new RectF(0,0,image.getWidth(),image.getHeight());transform.mapRect(r);
        float dx=r.width()<=getWidth()?(getWidth()-r.width())/2-r.left:r.left>0?-r.left:r.right<getWidth()?getWidth()-r.right:0;
        float dy=r.height()<=getHeight()?(getHeight()-r.height())/2-r.top:r.top>0?-r.top:r.bottom<getHeight()?getHeight()-r.bottom:0;
        transform.postTranslate(dx,dy);
    }
    @Override protected void onSizeChanged(int w,int h,int ow,int oh){super.onSizeChanged(w,h,ow,oh);fit();}
    @Override protected void onDraw(Canvas c){super.onDraw(c);c.drawBitmap(image,transform,paint);}
    @Override public boolean onTouchEvent(MotionEvent event){pinch.onTouchEvent(event);gestures.onTouchEvent(event);if(event.getActionMasked()==MotionEvent.ACTION_UP)performClick();return true;}
    @Override public boolean performClick(){super.performClick();return true;}
}
