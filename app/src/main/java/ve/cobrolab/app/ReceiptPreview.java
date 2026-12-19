package ve.cobrolab.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.os.Build;
import java.io.IOException;
import java.io.InputStream;

/** Bounded, unenhanced, in-memory preview of the one explicitly selected image. */
final class ReceiptPreview {
    private static final int MAX_SIDE=2400;
    private ReceiptPreview(){}
    static Bitmap load(Context context,Uri uri)throws IOException{
        if(Build.VERSION.SDK_INT>=28){
            return ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.getContentResolver(),uri),(decoder,info,source)->{
                decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                double scale=Math.min(1.0,MAX_SIDE/(double)Math.max(w,h));
                if(scale<1)decoder.setTargetSize(Math.max(1,(int)Math.round(w*scale)),Math.max(1,(int)Math.round(h*scale)));
            });
        }
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inJustDecodeBounds=true;
        try(InputStream in=context.getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("No image");BitmapFactory.decodeStream(in,null,opts);}
        if(opts.outWidth<=0||opts.outHeight<=0)throw new IOException("No image dimensions");
        int sample=1;while(Math.max(opts.outWidth,opts.outHeight)/sample>MAX_SIDE)sample*=2;
        opts.inJustDecodeBounds=false;opts.inSampleSize=sample;opts.inPreferredConfig=Bitmap.Config.ARGB_8888;
        Bitmap bmp;
        try(InputStream in=context.getContentResolver().openInputStream(uri)){if(in==null)throw new IOException("No image");bmp=BitmapFactory.decodeStream(in,null,opts);}
        if(bmp==null)throw new IOException("No bitmap");
        try(InputStream in=context.getContentResolver().openInputStream(uri)){
            if(in==null)return bmp;
            int orientation=new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION,ExifInterface.ORIENTATION_NORMAL);
            Matrix m=new Matrix();
            switch(orientation){
                case ExifInterface.ORIENTATION_FLIP_HORIZONTAL:m.setScale(-1,1);break;
                case ExifInterface.ORIENTATION_ROTATE_180:m.setRotate(180);break;
                case ExifInterface.ORIENTATION_FLIP_VERTICAL:m.setScale(1,-1);break;
                case ExifInterface.ORIENTATION_TRANSPOSE:m.setRotate(90);m.postScale(-1,1);break;
                case ExifInterface.ORIENTATION_ROTATE_90:m.setRotate(90);break;
                case ExifInterface.ORIENTATION_TRANSVERSE:m.setRotate(-90);m.postScale(-1,1);break;
                case ExifInterface.ORIENTATION_ROTATE_270:m.setRotate(-90);break;
                default:break;
            }
            if(!m.isIdentity()){
                Bitmap rotated=Bitmap.createBitmap(bmp,0,0,bmp.getWidth(),bmp.getHeight(),m,true);
                if(rotated!=bmp){bmp.recycle();bmp=rotated;}
            }
        }catch(IOException|RuntimeException ignored){}
        return bmp;
    }
}
