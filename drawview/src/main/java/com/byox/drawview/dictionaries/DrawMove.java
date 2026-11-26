package com.byox.drawview.dictionaries;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.graphics.RectF;

import com.byox.drawview.enums.DrawingMode;
import com.byox.drawview.enums.DrawingTool;
import com.byox.drawview.utils.SerializablePaint;
import com.byox.drawview.utils.SerializablePath;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * Created by Ing. Oscar G. Medina Cruz on 07/11/2016.
 * Fixed instance mutation bug and extended with text box, pressure points, mosaic,
 * and cached background bitmaps for Quick Draw Everywhere.
 */
public class DrawMove implements Serializable {

    public static class PressurePoint implements Serializable {
        public final float x;
        public final float y;
        public final float pressure;

        public PressurePoint(float x, float y, float pressure) {
            this.x = x;
            this.y = y;
            this.pressure = pressure;
        }
    }

    private SerializablePaint mPaint;
    private DrawingMode mDrawingMode = null;
    private DrawingTool mDrawingTool = null;
    private SerializablePath mDrawingPath;
    private float mStartX, mStartY, mEndX, mEndY;
    private String mText;
    private int mTextBackgroundColor = 0;
    private transient RectF mTextBounds;
    private boolean mTextDeleted = false;
    private boolean mDashed = false;
    private int mMosaicBlockSize = 24;
    private List<PressurePoint> mPressurePoints;
    private Matrix mBackgroundMatrix;
    private byte[] mBackgroundImage;
    private transient Bitmap mCachedBackgroundBitmap;
    private transient Bitmap mLayerBitmap;

    private DrawMove() {
    }

    public static DrawMove newInstance() {
        return new DrawMove();
    }

    // GETTERS

    public SerializablePaint getPaint() {
        return mPaint;
    }

    public DrawingMode getDrawingMode() {
        return mDrawingMode;
    }

    public DrawingTool getDrawingTool() {
        return mDrawingTool;
    }

    public SerializablePath getDrawingPath() {
        return mDrawingPath;
    }

    public float getStartX() {
        return mStartX;
    }

    public float getStartY() {
        return mStartY;
    }

    public float getEndX() {
        return mEndX;
    }

    public float getEndY() {
        return mEndY;
    }

    public String getText() {
        return mText;
    }

    public int getTextBackgroundColor() {
        return mTextBackgroundColor;
    }

    public RectF getTextBounds() {
        return mTextBounds;
    }

    public boolean isTextDeleted() {
        return mTextDeleted;
    }

    public boolean isDashed() {
        return mDashed;
    }

    public int getMosaicBlockSize() {
        return mMosaicBlockSize;
    }

    public List<PressurePoint> getPressurePoints() {
        return mPressurePoints;
    }

    public Matrix getBackgroundMatrix() {
        return mBackgroundMatrix;
    }

    public byte[] getBackgroundImage() {
        return mBackgroundImage;
    }

    public Bitmap getCachedBackgroundBitmap() {
        if (mCachedBackgroundBitmap != null && !mCachedBackgroundBitmap.isRecycled()) {
            return mCachedBackgroundBitmap;
        }
        if (mBackgroundImage != null && mBackgroundImage.length > 0) {
            mCachedBackgroundBitmap = BitmapFactory.decodeByteArray(mBackgroundImage, 0, mBackgroundImage.length);
            return mCachedBackgroundBitmap;
        }
        return null;
    }

    public boolean hasBackgroundImage() {
        return (mCachedBackgroundBitmap != null && !mCachedBackgroundBitmap.isRecycled())
                || (mBackgroundImage != null && mBackgroundImage.length > 0);
    }

    public Bitmap getLayerBitmap() {
        return mLayerBitmap;
    }

    // SETTERS

    public DrawMove setPaint(SerializablePaint paint) {
        this.mPaint = paint;
        return this;
    }

    public DrawMove setDrawingMode(DrawingMode drawingMode) {
        this.mDrawingMode = drawingMode;
        return this;
    }

    public DrawMove setDrawingTool(DrawingTool drawingTool) {
        this.mDrawingTool = drawingTool;
        return this;
    }

    public DrawMove setDrawingPathList(SerializablePath drawingPath) {
        this.mDrawingPath = drawingPath;
        return this;
    }

    public DrawMove setStartX(float startX) {
        this.mStartX = startX;
        return this;
    }

    public DrawMove setStartY(float startY) {
        this.mStartY = startY;
        return this;
    }

    public DrawMove setEndX(float endX) {
        this.mEndX = endX;
        return this;
    }

    public DrawMove setEndY(float endY) {
        this.mEndY = endY;
        return this;
    }

    public DrawMove setText(String text) {
        this.mText = text;
        return this;
    }

    public DrawMove setTextBackgroundColor(int color) {
        this.mTextBackgroundColor = color;
        return this;
    }

    public DrawMove setTextBounds(RectF bounds) {
        this.mTextBounds = bounds;
        return this;
    }

    public DrawMove setTextDeleted(boolean deleted) {
        this.mTextDeleted = deleted;
        return this;
    }

    public DrawMove setDashed(boolean dashed) {
        this.mDashed = dashed;
        return this;
    }

    public DrawMove setMosaicBlockSize(int size) {
        this.mMosaicBlockSize = Math.max(8, size);
        return this;
    }

    public DrawMove addPressurePoint(float x, float y, float pressure) {
        if (this.mPressurePoints == null) {
            this.mPressurePoints = new ArrayList<>();
        }
        this.mPressurePoints.add(new PressurePoint(x, y, pressure));
        return this;
    }

    public DrawMove setBackgroundImage(byte[] backgroundImage, Matrix backgroundMatrix) {
        this.mBackgroundImage = backgroundImage;
        this.mBackgroundMatrix = backgroundMatrix;
        this.mCachedBackgroundBitmap = null;
        return this;
    }

    public DrawMove setBackgroundBitmap(Bitmap bitmap, Matrix backgroundMatrix) {
        this.mCachedBackgroundBitmap = bitmap;
        this.mBackgroundMatrix = backgroundMatrix;
        this.mBackgroundImage = null;
        return this;
    }

    public DrawMove setLayerBitmap(Bitmap bitmap) {
        this.mLayerBitmap = bitmap;
        return this;
    }

    public void recycleTransientBitmaps() {
        if (mCachedBackgroundBitmap != null && !mCachedBackgroundBitmap.isRecycled()) {
            mCachedBackgroundBitmap.recycle();
        }
        mCachedBackgroundBitmap = null;
        if (mLayerBitmap != null && !mLayerBitmap.isRecycled()) {
            mLayerBitmap.recycle();
        }
        mLayerBitmap = null;
    }
}
