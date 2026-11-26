/* Modified and extended for Quick Draw Everywhere on 2026-11-26.
 * Original attribution is preserved below and in THIRD_PARTY_NOTICES.md.
 */
package com.byox.drawview.views;

import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.DashPathEffect;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.util.AttributeSet;
import android.util.Log;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.byox.drawview.R;
import com.byox.drawview.dictionaries.DrawMove;
import com.byox.drawview.enums.BackgroundScale;
import com.byox.drawview.enums.BackgroundType;
import com.byox.drawview.enums.CanvasTemplate;
import com.byox.drawview.enums.DrawingCapture;
import com.byox.drawview.enums.DrawingMode;
import com.byox.drawview.enums.DrawingOrientation;
import com.byox.drawview.enums.DrawingTool;
import com.byox.drawview.utils.BitmapUtils;
import com.byox.drawview.utils.MatrixUtils;
import com.byox.drawview.utils.SerializablePaint;
import com.byox.drawview.utils.SerializablePath;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Created by Ing. Oscar G. Medina Cruz on 06/11/2016.
 * Layered, zoomable, pressure-aware drawing view for Quick Draw Everywhere.
 */
public class DrawView extends FrameLayout implements View.OnTouchListener {

    final String TAG = "DrawView";

    private OnDrawViewListener onDrawViewListener;
    private OnToolInteractionListener onToolInteractionListener;

    // Paint & tool state
    private boolean isForCamera = false;
    private int mDrawColor = Color.BLACK;
    private int mDrawWidth = 8;
    private int mDrawAlpha = 255;
    private boolean mAntiAlias = true;
    private boolean mDither = true;
    private SerializablePaint.Style mPaintStyle = SerializablePaint.Style.STROKE;
    private SerializablePaint.Cap mLineCap = SerializablePaint.Cap.ROUND;
    private Typeface mFontFamily = Typeface.DEFAULT;
    private float mFontSize = 36f;
    private int mTextBackgroundColor = 0;
    private boolean mDashed = false;
    private int mMosaicBlockSize = 24;

    // Background & template
    private int mBackgroundColor = Color.WHITE;
    private int mCanvasBackgroundAlpha = 255;
    private CanvasTemplate mCanvasTemplate = CanvasTemplate.BLANK;

    // Stylus options
    private boolean mStylusOnly = false;
    private boolean mPressureEnabled = true;

    // Layered buffers
    private Bitmap mBaseBitmap;
    private Canvas mBaseCanvas;
    private Bitmap mStrokeBitmap;
    private Canvas mStrokeCanvas;
    private Bitmap mContentBitmap;
    private Canvas mContentCanvas;
    private Bitmap mMosaicSourceBitmap;
    private int mMosaicSourceKey = 0;

    // Zoom & pan
    private boolean mZoomEnabled = true;
    private float mZoomFactor = 1.0f;
    private float mMaxZoomFactor = 6.0f;
    private float mPanX = 0f;
    private float mPanY = 0f;
    private boolean mIsTransforming = false;
    private float mPrevSpan = 0f;
    private float mPrevFocusX = 0f;
    private float mPrevFocusY = 0f;
    private boolean mSingleFingerPanning = false;
    private float mLastRawPanX = 0f;
    private float mLastRawPanY = 0f;

    // History
    private DrawingMode mDrawingMode = DrawingMode.DRAW;
    private DrawingTool mDrawingTool = DrawingTool.PEN;
    private DrawingMode mModeBeforeCrop = DrawingMode.DRAW;
    private DrawingOrientation mInitialDrawingOrientation = DrawingOrientation.PORTRAIT;
    private List<DrawMove> mDrawMoveHistory;
    private int mDrawMoveHistoryIndex = -1;
    private int mDrawMoveBackgroundIndex = -1;
    private boolean mActiveMoveCreated = false;
    private int mLastTouchEvent = -1;

    // Text interaction
    private DrawMove mSelectedTextMove = null;
    private boolean mDraggingSelectedText = false;
    private float mTextDownX = 0f;
    private float mTextDownY = 0f;
    private float mTextOrigEndX = 0f;
    private float mTextOrigEndY = 0f;

    // Eyedropper overlay
    private boolean mEyedropperActive = false;
    private float mEyedropperX = 0f;
    private float mEyedropperY = 0f;
    private int mEyedropperColor = Color.BLACK;

    // Crop overlay
    private final RectF mCropRect = new RectF();
    private int mCropDragHandle = 0; // 0 none, 1 TL, 2 TR, 3 BL, 4 BR, 5 MOVE
    private float mCropLastX = 0f;
    private float mCropLastY = 0f;

    // Aux paints & geometry
    private RectF mAuxRect;
    private PorterDuffXfermode mEraserXferMode;
    private SerializablePaint mBackgroundPaint;
    private Paint mTemplatePaint;
    private Paint mCheckerLightPaint;
    private Paint mCheckerDarkPaint;
    private Paint mOverlayPaint;
    private Paint mSelectionPaint;
    private Paint mPressurePaint;
    private Paint mMosaicPaint;
    private int mTouchSlop;
    private float mDensity;

    public DrawView(Context context) {
        super(context);
        initVars();
    }

    public DrawView(Context context, AttributeSet attrs) {
        super(context, attrs);
        initVars();
        initAttributes(context, attrs);
    }

    public DrawView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        initVars();
        initAttributes(context, attrs);
    }

    private void initVars() {
        setWillNotDraw(false);
        mDensity = getResources().getDisplayMetrics().density;
        mTouchSlop = ViewConfiguration.get(getContext()).getScaledTouchSlop();
        mDrawMoveHistory = new ArrayList<>();
        mAuxRect = new RectF();
        mEraserXferMode = new PorterDuffXfermode(PorterDuff.Mode.CLEAR);

        mBackgroundPaint = new SerializablePaint();
        mBackgroundPaint.setStyle(Paint.Style.FILL);
        mBackgroundPaint.setColor(Color.WHITE);

        mTemplatePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mTemplatePaint.setStyle(Paint.Style.STROKE);

        mCheckerLightPaint = new Paint();
        mCheckerLightPaint.setColor(Color.rgb(245, 245, 248));
        mCheckerDarkPaint = new Paint();
        mCheckerDarkPaint.setColor(Color.rgb(225, 227, 232));

        mOverlayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mSelectionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mSelectionPaint.setStyle(Paint.Style.STROKE);
        mSelectionPaint.setStrokeWidth(2f * mDensity);
        mSelectionPaint.setColor(Color.rgb(63, 81, 181));
        mSelectionPaint.setPathEffect(new DashPathEffect(new float[]{6f * mDensity, 4f * mDensity}, 0f));

        mPressurePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mPressurePaint.setStyle(Paint.Style.STROKE);
        mPressurePaint.setStrokeCap(Paint.Cap.ROUND);
        mPressurePaint.setStrokeJoin(Paint.Join.ROUND);

        mMosaicPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        mMosaicPaint.setStyle(Paint.Style.STROKE);
        mMosaicPaint.setStrokeCap(Paint.Cap.ROUND);
        mMosaicPaint.setStrokeJoin(Paint.Join.ROUND);

        setOnTouchListener(this);
    }

    private void initAttributes(Context context, AttributeSet attrs) {
        TypedArray typedArray = context.getTheme().obtainStyledAttributes(attrs, R.styleable.DrawView, 0, 0);
        try {
            mDrawColor = typedArray.getColor(R.styleable.DrawView_dv_draw_color, Color.BLACK);
            mDrawWidth = typedArray.getInteger(R.styleable.DrawView_dv_draw_width, 8);
            mDrawAlpha = typedArray.getInteger(R.styleable.DrawView_dv_draw_alpha, 255);
            mAntiAlias = typedArray.getBoolean(R.styleable.DrawView_dv_draw_anti_alias, true);
            mDither = typedArray.getBoolean(R.styleable.DrawView_dv_draw_dither, true);
            int paintStyle = typedArray.getInteger(R.styleable.DrawView_dv_draw_style, 2);
            if (paintStyle == 0) mPaintStyle = SerializablePaint.Style.FILL;
            else if (paintStyle == 1) mPaintStyle = SerializablePaint.Style.FILL_AND_STROKE;
            else mPaintStyle = SerializablePaint.Style.STROKE;
            int cap = typedArray.getInteger(R.styleable.DrawView_dv_draw_corners, 1);
            if (cap == 0) mLineCap = SerializablePaint.Cap.BUTT;
            else if (cap == 2) mLineCap = SerializablePaint.Cap.SQUARE;
            else mLineCap = SerializablePaint.Cap.ROUND;
            int typeface = typedArray.getInteger(R.styleable.DrawView_dv_draw_font_family, 0);
            if (typeface == 1) mFontFamily = Typeface.MONOSPACE;
            else if (typeface == 2) mFontFamily = Typeface.SANS_SERIF;
            else if (typeface == 3) mFontFamily = Typeface.SERIF;
            else mFontFamily = Typeface.DEFAULT;
            mFontSize = typedArray.getInteger(R.styleable.DrawView_dv_draw_font_size, 18);
            isForCamera = typedArray.getBoolean(R.styleable.DrawView_dv_draw_is_camera, false);
            int orientation = typedArray.getInteger(R.styleable.DrawView_dv_draw_orientation, 0);
            if (orientation >= 0 && orientation < DrawingOrientation.values().length) {
                mInitialDrawingOrientation = DrawingOrientation.values()[orientation];
            }
            if (getBackground() instanceof ColorDrawable && !isForCamera) {
                mBackgroundColor = ((ColorDrawable) getBackground()).getColor();
            } else {
                mBackgroundColor = Color.WHITE;
            }
            setBackgroundColor(Color.TRANSPARENT);
            mBackgroundPaint.setColor(mBackgroundColor);

            int toolIdx = typedArray.getInteger(R.styleable.DrawView_dv_draw_tool, 0);
            if (toolIdx >= 0 && toolIdx < DrawingTool.values().length) {
                mDrawingTool = DrawingTool.values()[toolIdx];
            }
            int modeIdx = typedArray.getInteger(R.styleable.DrawView_dv_draw_mode, 0);
            if (modeIdx >= 0 && modeIdx < DrawingMode.values().length) {
                mDrawingMode = DrawingMode.values()[modeIdx];
            }
            mZoomEnabled = typedArray.getBoolean(R.styleable.DrawView_dv_draw_enable_zoom, true);
        } finally {
            typedArray.recycle();
        }
    }

    @Override
    protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
        super.onSizeChanged(width, height, oldWidth, oldHeight);
        if (width <= 0 || height <= 0) return;
        recycleBuffers();
        mBaseBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        mBaseCanvas = new Canvas(mBaseBitmap);
        mStrokeBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        mStrokeCanvas = new Canvas(mStrokeBitmap);
        mContentBitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        mContentCanvas = new Canvas(mContentBitmap);
        invalidateMosaicCache();
        clampPan();
        invalidate();
    }

    private void recycleBuffers() {
        if (mBaseBitmap != null && !mBaseBitmap.isRecycled()) mBaseBitmap.recycle();
        if (mStrokeBitmap != null && !mStrokeBitmap.isRecycled()) mStrokeBitmap.recycle();
        if (mContentBitmap != null && !mContentBitmap.isRecycled()) mContentBitmap.recycle();
        invalidateMosaicCache();
        mBaseBitmap = null;
        mStrokeBitmap = null;
        mContentBitmap = null;
    }

    private void invalidateMosaicCache() {
        if (mMosaicSourceBitmap != null && !mMosaicSourceBitmap.isRecycled()) {
            mMosaicSourceBitmap.recycle();
        }
        mMosaicSourceBitmap = null;
        mMosaicSourceKey = 0;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        if (mContentBitmap == null) return;

        renderContent(true);

        canvas.save();
        canvas.translate(mPanX, mPanY);
        canvas.scale(mZoomFactor, mZoomFactor);

        // Show subtle checkerboard only when user selected transparent template with opaque preview
        if (mCanvasTemplate == CanvasTemplate.TRANSPARENT && mCanvasBackgroundAlpha >= 245) {
            drawCheckerboard(canvas, mContentBitmap.getWidth(), mContentBitmap.getHeight());
        }

        canvas.drawBitmap(mContentBitmap, 0, 0, null);

        // Selected text highlight box
        if (mDrawingMode == DrawingMode.TEXT && mSelectedTextMove != null
                && !mSelectedTextMove.isTextDeleted() && mSelectedTextMove.getTextBounds() != null) {
            RectF b = mSelectedTextMove.getTextBounds();
            canvas.drawRoundRect(b, 6f * mDensity, 6f * mDensity, mSelectionPaint);
        }

        // Crop overlay
        if (mDrawingMode == DrawingMode.CROP && !mCropRect.isEmpty()) {
            drawCropOverlay(canvas);
        }

        canvas.restore();

        // Eyedropper loupe in screen space
        if (mEyedropperActive) {
            drawEyedropperLoupe(canvas);
        }

        super.onDraw(canvas);
    }

    private void drawCheckerboard(Canvas canvas, int width, int height) {
        int tile = Math.max(12, (int) (12 * mDensity));
        for (int y = 0; y < height; y += tile) {
            for (int x = 0; x < width; x += tile) {
                boolean dark = (((x / tile) + (y / tile)) & 1) == 1;
                canvas.drawRect(x, y, Math.min(x + tile, width), Math.min(y + tile, height),
                        dark ? mCheckerDarkPaint : mCheckerLightPaint);
            }
        }
    }

    private void drawCropOverlay(Canvas canvas) {
        int w = mContentBitmap.getWidth();
        int h = mContentBitmap.getHeight();
        mOverlayPaint.setStyle(Paint.Style.FILL);
        mOverlayPaint.setColor(Color.argb(145, 0, 0, 0));
        canvas.drawRect(0, 0, w, mCropRect.top, mOverlayPaint);
        canvas.drawRect(0, mCropRect.bottom, w, h, mOverlayPaint);
        canvas.drawRect(0, mCropRect.top, mCropRect.left, mCropRect.bottom, mOverlayPaint);
        canvas.drawRect(mCropRect.right, mCropRect.top, w, mCropRect.bottom, mOverlayPaint);

        // Border & rule of thirds
        mOverlayPaint.setStyle(Paint.Style.STROKE);
        mOverlayPaint.setStrokeWidth(2f * mDensity / mZoomFactor);
        mOverlayPaint.setColor(Color.WHITE);
        canvas.drawRect(mCropRect, mOverlayPaint);

        mOverlayPaint.setStrokeWidth(1f * mDensity / mZoomFactor);
        mOverlayPaint.setColor(Color.argb(140, 255, 255, 255));
        float thirdW = mCropRect.width() / 3f;
        float thirdH = mCropRect.height() / 3f;
        canvas.drawLine(mCropRect.left + thirdW, mCropRect.top, mCropRect.left + thirdW, mCropRect.bottom, mOverlayPaint);
        canvas.drawLine(mCropRect.left + thirdW * 2f, mCropRect.top, mCropRect.left + thirdW * 2f, mCropRect.bottom, mOverlayPaint);
        canvas.drawLine(mCropRect.left, mCropRect.top + thirdH, mCropRect.right, mCropRect.top + thirdH, mOverlayPaint);
        canvas.drawLine(mCropRect.left, mCropRect.top + thirdH * 2f, mCropRect.right, mCropRect.top + thirdH * 2f, mOverlayPaint);

        // Corner handles
        float r = 9f * mDensity / mZoomFactor;
        mOverlayPaint.setStyle(Paint.Style.FILL);
        mOverlayPaint.setColor(Color.rgb(63, 81, 181));
        canvas.drawCircle(mCropRect.left, mCropRect.top, r, mOverlayPaint);
        canvas.drawCircle(mCropRect.right, mCropRect.top, r, mOverlayPaint);
        canvas.drawCircle(mCropRect.left, mCropRect.bottom, r, mOverlayPaint);
        canvas.drawCircle(mCropRect.right, mCropRect.bottom, r, mOverlayPaint);
    }

    private void drawEyedropperLoupe(Canvas canvas) {
        float cx = mEyedropperX;
        float cy = Math.max(48f * mDensity, mEyedropperY - 56f * mDensity);
        float radius = 26f * mDensity;
        mOverlayPaint.setStyle(Paint.Style.FILL);
        mOverlayPaint.setColor(mEyedropperColor);
        canvas.drawCircle(cx, cy, radius, mOverlayPaint);
        mOverlayPaint.setStyle(Paint.Style.STROKE);
        mOverlayPaint.setStrokeWidth(3f * mDensity);
        mOverlayPaint.setColor(Color.WHITE);
        canvas.drawCircle(cx, cy, radius, mOverlayPaint);
        mOverlayPaint.setStrokeWidth(1.5f * mDensity);
        mOverlayPaint.setColor(Color.DKGRAY);
        canvas.drawCircle(cx, cy, radius + 1.5f * mDensity, mOverlayPaint);
    }

    private float toCanvasX(float viewX) {
        return (viewX - mPanX) / mZoomFactor;
    }

    private float toCanvasY(float viewY) {
        return (viewY - mPanY) / mZoomFactor;
    }

    @Override
    public boolean onTouch(View view, MotionEvent motionEvent) {
        int action = motionEvent.getActionMasked();
        int pointerCount = motionEvent.getPointerCount();

        // Multi-touch zoom & pan
        if (mZoomEnabled && pointerCount >= 2) {
            if (!mIsTransforming) {
                cancelActiveUnfinishedStroke();
                mIsTransforming = true;
                mDraggingSelectedText = false;
                mEyedropperActive = false;
                mPrevSpan = pointerSpan(motionEvent);
                mPrevFocusX = (motionEvent.getX(0) + motionEvent.getX(1)) * 0.5f;
                mPrevFocusY = (motionEvent.getY(0) + motionEvent.getY(1)) * 0.5f;
            }
            if (action == MotionEvent.ACTION_MOVE) {
                float span = pointerSpan(motionEvent);
                float focusX = (motionEvent.getX(0) + motionEvent.getX(1)) * 0.5f;
                float focusY = (motionEvent.getY(0) + motionEvent.getY(1)) * 0.5f;
                if (mPrevSpan > 10f && span > 10f) {
                    float oldZoom = mZoomFactor;
                    float scaleDelta = span / mPrevSpan;
                    float newZoom = Math.max(1f, Math.min(mMaxZoomFactor, oldZoom * scaleDelta));
                    float actualRatio = newZoom / oldZoom;
                    mPanX = focusX - (focusX - mPanX) * actualRatio + (focusX - mPrevFocusX);
                    mPanY = focusY - (focusY - mPanY) * actualRatio + (focusY - mPrevFocusY);
                    mZoomFactor = newZoom;
                    clampPan();
                    if (onToolInteractionListener != null) {
                        onToolInteractionListener.onZoomChanged(mZoomFactor);
                    }
                    invalidate();
                }
                mPrevSpan = span;
                mPrevFocusX = focusX;
                mPrevFocusY = focusY;
            } else if (action == MotionEvent.ACTION_POINTER_UP && pointerCount == 2) {
                // Keep transforming flag until final finger lifts
                mPrevSpan = 0f;
            }
            return true;
        }

        if (mIsTransforming) {
            if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                mIsTransforming = false;
                mLastTouchEvent = -1;
            }
            return true;
        }

        float viewX = motionEvent.getX();
        float viewY = motionEvent.getY();
        float touchX = toCanvasX(viewX);
        float touchY = toCanvasY(viewY);

        // Crop mode interaction
        if (mDrawingMode == DrawingMode.CROP) {
            handleCropTouch(action, touchX, touchY);
            return true;
        }

        // Stylus-only palm rejection: fingers pan when zoomed, ignored for strokes
        int toolType = motionEvent.getToolType(0);
        boolean isStylus = toolType == MotionEvent.TOOL_TYPE_STYLUS;
        if (mStylusOnly && !isStylus && mDrawingTool != DrawingTool.EYEDROPPER) {
            if (mZoomFactor > 1.01f) {
                if (action == MotionEvent.ACTION_DOWN) {
                    mSingleFingerPanning = true;
                    mLastRawPanX = viewX;
                    mLastRawPanY = viewY;
                } else if (action == MotionEvent.ACTION_MOVE && mSingleFingerPanning) {
                    mPanX += viewX - mLastRawPanX;
                    mPanY += viewY - mLastRawPanY;
                    mLastRawPanX = viewX;
                    mLastRawPanY = viewY;
                    clampPan();
                    invalidate();
                } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    mSingleFingerPanning = false;
                }
            }
            return true;
        }

        // Eyedropper tool
        if (mDrawingMode == DrawingMode.DRAW && mDrawingTool == DrawingTool.EYEDROPPER) {
            handleEyedropperTouch(action, viewX, viewY, touchX, touchY);
            return true;
        }

        // Text mode: select/drag/edit existing text or place new text
        if (mDrawingMode == DrawingMode.TEXT) {
            handleTextTouch(action, touchX, touchY);
            return true;
        }

        // Standard drawing & eraser
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                mLastTouchEvent = MotionEvent.ACTION_DOWN;
                mActiveMoveCreated = true;
                mSelectedTextMove = null;
                if (onDrawViewListener != null) onDrawViewListener.onStartDrawing();

                if (mDrawMoveHistoryIndex >= -1 && mDrawMoveHistoryIndex < mDrawMoveHistory.size() - 1) {
                    trimRedoHistory();
                }

                DrawMove move = DrawMove.newInstance()
                        .setPaint(getNewPaintParams())
                        .setStartX(touchX).setStartY(touchY)
                        .setEndX(touchX).setEndY(touchY)
                        .setDrawingMode(mDrawingMode)
                        .setDrawingTool(mDrawingTool)
                        .setDashed(mDashed)
                        .setMosaicBlockSize(mMosaicBlockSize);

                if (isFreehandMove(mDrawingMode, mDrawingTool)) {
                    SerializablePath path = new SerializablePath();
                    path.moveTo(touchX, touchY);
                    path.lineTo(touchX, touchY);
                    move.setDrawingPathList(path);
                    if (mPressureEnabled && isStylus && mDrawingMode == DrawingMode.DRAW && mDrawingTool == DrawingTool.PEN) {
                        move.addPressurePoint(touchX, touchY, motionEvent.getPressure());
                    }
                }
                mDrawMoveHistory.add(move);
                mDrawMoveHistoryIndex = mDrawMoveHistory.size() - 1;
                break;

            case MotionEvent.ACTION_MOVE:
                if ((mLastTouchEvent == MotionEvent.ACTION_DOWN || mLastTouchEvent == MotionEvent.ACTION_MOVE)
                        && mDrawMoveHistoryIndex >= 0 && mDrawMoveHistoryIndex < mDrawMoveHistory.size()) {
                    mLastTouchEvent = MotionEvent.ACTION_MOVE;
                    DrawMove current = mDrawMoveHistory.get(mDrawMoveHistoryIndex);
                    current.setEndX(touchX).setEndY(touchY);
                    if (isFreehandMove(current.getDrawingMode(), current.getDrawingTool()) && current.getDrawingPath() != null) {
                        for (int i = 0; i < motionEvent.getHistorySize(); i++) {
                            float hx = toCanvasX(motionEvent.getHistoricalX(i));
                            float hy = toCanvasY(motionEvent.getHistoricalY(i));
                            current.getDrawingPath().lineTo(hx, hy);
                            if (current.getPressurePoints() != null) {
                                current.addPressurePoint(hx, hy, motionEvent.getHistoricalPressure(i));
                            }
                        }
                        current.getDrawingPath().lineTo(touchX, touchY);
                        if (current.getPressurePoints() != null) {
                            current.addPressurePoint(touchX, touchY, motionEvent.getPressure());
                        }
                    }
                }
                break;

            case MotionEvent.ACTION_UP:
                if (mDrawMoveHistoryIndex >= 0 && mDrawMoveHistoryIndex < mDrawMoveHistory.size()) {
                    DrawMove current = mDrawMoveHistory.get(mDrawMoveHistoryIndex);
                    if (mLastTouchEvent == MotionEvent.ACTION_DOWN) {
                        if (isFreehandMove(current.getDrawingMode(), current.getDrawingTool()) && current.getDrawingPath() != null) {
                            current.getDrawingPath().lineTo(touchX + 0.01f, touchY + 0.01f);
                        }
                    } else if (mLastTouchEvent == MotionEvent.ACTION_MOVE) {
                        current.setEndX(touchX).setEndY(touchY);
                        if (isFreehandMove(current.getDrawingMode(), current.getDrawingTool()) && current.getDrawingPath() != null) {
                            for (int i = 0; i < motionEvent.getHistorySize(); i++) {
                                float hx = toCanvasX(motionEvent.getHistoricalX(i));
                                float hy = toCanvasY(motionEvent.getHistoricalY(i));
                                current.getDrawingPath().lineTo(hx, hy);
                                if (current.getPressurePoints() != null) {
                                    current.addPressurePoint(hx, hy, motionEvent.getHistoricalPressure(i));
                                }
                            }
                            current.getDrawingPath().lineTo(touchX, touchY);
                            if (current.getPressurePoints() != null) {
                                current.addPressurePoint(touchX, touchY, motionEvent.getPressure());
                            }
                        }
                    }
                }
                mLastTouchEvent = -1;
                mActiveMoveCreated = false;
                if (onDrawViewListener != null) onDrawViewListener.onEndDrawing();
                break;

            case MotionEvent.ACTION_CANCEL:
                mLastTouchEvent = -1;
                mActiveMoveCreated = false;
                break;

            default:
                return false;
        }

        invalidate();
        return true;
    }

    private void handleEyedropperTouch(int action, float viewX, float viewY, float canvasX, float canvasY) {
        if (mContentBitmap == null) return;
        int px = Math.max(0, Math.min(mContentBitmap.getWidth() - 1, (int) canvasX));
        int py = Math.max(0, Math.min(mContentBitmap.getHeight() - 1, (int) canvasY));
        if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_MOVE) {
            renderContent(false);
            int sampled = mContentBitmap.getPixel(px, py);
            if (Color.alpha(sampled) == 0) {
                sampled = Color.WHITE;
            } else {
                sampled = Color.rgb(Color.red(sampled), Color.green(sampled), Color.blue(sampled));
            }
            mEyedropperActive = true;
            mEyedropperX = viewX;
            mEyedropperY = viewY;
            mEyedropperColor = sampled;
            if (onToolInteractionListener != null) {
                onToolInteractionListener.onColorSampled(sampled, false);
            }
            invalidate();
        } else if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
            mEyedropperActive = false;
            if (action == MotionEvent.ACTION_UP) {
                mDrawColor = mEyedropperColor;
                if (onToolInteractionListener != null) {
                    onToolInteractionListener.onColorSampled(mEyedropperColor, true);
                }
            }
            invalidate();
        }
    }

    private void handleTextTouch(int action, float touchX, float touchY) {
        switch (action) {
            case MotionEvent.ACTION_DOWN:
                mTextDownX = touchX;
                mTextDownY = touchY;
                DrawMove hit = findTextMoveAt(touchX, touchY);
                if (hit != null) {
                    mSelectedTextMove = hit;
                    mDraggingSelectedText = true;
                    mTextOrigEndX = hit.getEndX();
                    mTextOrigEndY = hit.getEndY();
                    if (onDrawViewListener != null) onDrawViewListener.onStartDrawing();
                } else {
                    mSelectedTextMove = null;
                    mDraggingSelectedText = false;
                    mLastTouchEvent = MotionEvent.ACTION_DOWN;
                    if (onDrawViewListener != null) onDrawViewListener.onStartDrawing();
                    if (mDrawMoveHistoryIndex >= -1 && mDrawMoveHistoryIndex < mDrawMoveHistory.size() - 1) {
                        trimRedoHistory();
                    }
                    DrawMove move = DrawMove.newInstance()
                            .setPaint(getNewPaintParams())
                            .setStartX(touchX).setStartY(touchY)
                            .setEndX(touchX).setEndY(touchY)
                            .setTextBackgroundColor(mTextBackgroundColor)
                            .setDrawingMode(DrawingMode.TEXT)
                            .setDrawingTool(mDrawingTool);
                    mDrawMoveHistory.add(move);
                    mDrawMoveHistoryIndex = mDrawMoveHistory.size() - 1;
                    mActiveMoveCreated = true;
                }
                invalidate();
                break;

            case MotionEvent.ACTION_MOVE:
                if (mDraggingSelectedText && mSelectedTextMove != null) {
                    float dx = touchX - mTextDownX;
                    float dy = touchY - mTextDownY;
                    mSelectedTextMove.setEndX(mTextOrigEndX + dx).setEndY(mTextOrigEndY + dy);
                    invalidate();
                }
                break;

            case MotionEvent.ACTION_UP:
                if (mDraggingSelectedText && mSelectedTextMove != null) {
                    float dist = (float) Math.hypot(touchX - mTextDownX, touchY - mTextDownY);
                    mDraggingSelectedText = false;
                    if (dist < mTouchSlop / mZoomFactor) {
                        if (onToolInteractionListener != null) {
                            onToolInteractionListener.onEditTextRequested(mSelectedTextMove);
                        }
                    } else {
                        if (onDrawViewListener != null) onDrawViewListener.onEndDrawing();
                    }
                    invalidate();
                } else {
                    mLastTouchEvent = -1;
                    mActiveMoveCreated = false;
                    if (onDrawViewListener != null) {
                        onDrawViewListener.onRequestText();
                        onDrawViewListener.onEndDrawing();
                    }
                }
                break;

            case MotionEvent.ACTION_CANCEL:
                mDraggingSelectedText = false;
                mLastTouchEvent = -1;
                mActiveMoveCreated = false;
                break;
        }
    }

    private void handleCropTouch(int action, float touchX, float touchY) {
        if (mContentBitmap == null) return;
        float w = mContentBitmap.getWidth();
        float h = mContentBitmap.getHeight();
        float minSize = 48f * mDensity;
        float handleRadius = 28f * mDensity / mZoomFactor;

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                mCropLastX = touchX;
                mCropLastY = touchY;
                if (Math.hypot(touchX - mCropRect.left, touchY - mCropRect.top) <= handleRadius) mCropDragHandle = 1;
                else if (Math.hypot(touchX - mCropRect.right, touchY - mCropRect.top) <= handleRadius) mCropDragHandle = 2;
                else if (Math.hypot(touchX - mCropRect.left, touchY - mCropRect.bottom) <= handleRadius) mCropDragHandle = 3;
                else if (Math.hypot(touchX - mCropRect.right, touchY - mCropRect.bottom) <= handleRadius) mCropDragHandle = 4;
                else if (mCropRect.contains(touchX, touchY)) mCropDragHandle = 5;
                else mCropDragHandle = 0;
                break;

            case MotionEvent.ACTION_MOVE:
                float dx = touchX - mCropLastX;
                float dy = touchY - mCropLastY;
                mCropLastX = touchX;
                mCropLastY = touchY;
                if (mCropDragHandle == 1) {
                    mCropRect.left = Math.max(0f, Math.min(mCropRect.right - minSize, mCropRect.left + dx));
                    mCropRect.top = Math.max(0f, Math.min(mCropRect.bottom - minSize, mCropRect.top + dy));
                } else if (mCropDragHandle == 2) {
                    mCropRect.right = Math.min(w, Math.max(mCropRect.left + minSize, mCropRect.right + dx));
                    mCropRect.top = Math.max(0f, Math.min(mCropRect.bottom - minSize, mCropRect.top + dy));
                } else if (mCropDragHandle == 3) {
                    mCropRect.left = Math.max(0f, Math.min(mCropRect.right - minSize, mCropRect.left + dx));
                    mCropRect.bottom = Math.min(h, Math.max(mCropRect.top + minSize, mCropRect.bottom + dy));
                } else if (mCropDragHandle == 4) {
                    mCropRect.right = Math.min(w, Math.max(mCropRect.left + minSize, mCropRect.right + dx));
                    mCropRect.bottom = Math.min(h, Math.max(mCropRect.top + minSize, mCropRect.bottom + dy));
                } else if (mCropDragHandle == 5) {
                    float cw = mCropRect.width();
                    float ch = mCropRect.height();
                    float newLeft = Math.max(0f, Math.min(w - cw, mCropRect.left + dx));
                    float newTop = Math.max(0f, Math.min(h - ch, mCropRect.top + dy));
                    mCropRect.set(newLeft, newTop, newLeft + cw, newTop + ch);
                }
                invalidate();
                break;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                mCropDragHandle = 0;
                break;
        }
    }

    private DrawMove findTextMoveAt(float x, float y) {
        int start = findRenderStartIndex();
        float slop = 16f * mDensity / mZoomFactor;
        for (int i = mDrawMoveHistoryIndex; i >= start; i--) {
            DrawMove m = mDrawMoveHistory.get(i);
            if (m.getDrawingMode() == DrawingMode.TEXT && !m.isTextDeleted()
                    && m.getText() != null && !m.getText().isEmpty() && m.getTextBounds() != null) {
                RectF b = m.getTextBounds();
                if (x >= b.left - slop && x <= b.right + slop && y >= b.top - slop && y <= b.bottom + slop) {
                    return m;
                }
            }
        }
        return null;
    }

    private void cancelActiveUnfinishedStroke() {
        if (mActiveMoveCreated && mDrawMoveHistoryIndex >= 0
                && mDrawMoveHistoryIndex == mDrawMoveHistory.size() - 1) {
            DrawMove removed = mDrawMoveHistory.remove(mDrawMoveHistoryIndex);
            removed.recycleTransientBitmaps();
            mDrawMoveHistoryIndex--;
            recomputeBackgroundIndex();
        }
        mActiveMoveCreated = false;
        mLastTouchEvent = -1;
    }

    private void trimRedoHistory() {
        List<DrawMove> kept = new ArrayList<>(mDrawMoveHistory.subList(0, mDrawMoveHistoryIndex + 1));
        for (int i = mDrawMoveHistoryIndex + 1; i < mDrawMoveHistory.size(); i++) {
            mDrawMoveHistory.get(i).recycleTransientBitmaps();
        }
        mDrawMoveHistory = kept;
    }

    private float pointerSpan(MotionEvent e) {
        if (e.getPointerCount() < 2) return 0f;
        return (float) Math.hypot(e.getX(0) - e.getX(1), e.getY(0) - e.getY(1));
    }

    private void clampPan() {
        if (mContentBitmap == null) return;
        float w = mContentBitmap.getWidth();
        float h = mContentBitmap.getHeight();
        if (mZoomFactor <= 1.001f) {
            mZoomFactor = 1f;
            mPanX = 0f;
            mPanY = 0f;
            return;
        }
        float minPanX = w - w * mZoomFactor;
        float minPanY = h - h * mZoomFactor;
        mPanX = Math.max(minPanX, Math.min(0f, mPanX));
        mPanY = Math.max(minPanY, Math.min(0f, mPanY));
    }

    private boolean isFreehandMove(DrawingMode mode, DrawingTool tool) {
        return mode == DrawingMode.ERASER
                || (mode == DrawingMode.DRAW && (tool == DrawingTool.PEN
                || tool == DrawingTool.HIGHLIGHTER
                || tool == DrawingTool.MOSAIC));
    }

    private int findRenderStartIndex() {
        for (int i = mDrawMoveHistoryIndex; i >= 0; i--) {
            if (mDrawMoveHistory.get(i).getDrawingMode() == DrawingMode.CLEAR) {
                return i + 1;
            }
        }
        return 0;
    }

    private int findActiveBackgroundIndex(int renderStart) {
        int bgIdx = -1;
        for (int i = renderStart; i <= mDrawMoveHistoryIndex; i++) {
            if (mDrawMoveHistory.get(i).hasBackgroundImage()) {
                bgIdx = i;
            }
        }
        return bgIdx;
    }

    private void renderContent(boolean forDisplay) {
        if (mContentBitmap == null || mBaseBitmap == null || mStrokeBitmap == null) return;

        int width = mContentBitmap.getWidth();
        int height = mContentBitmap.getHeight();

        // 1. Render base layer (background color + template + background image)
        mBaseBitmap.eraseColor(Color.TRANSPARENT);
        int bgColor = resolveEffectiveBackgroundColor();
        int effectiveAlpha = mCanvasTemplate == CanvasTemplate.TRANSPARENT ? 0 : mCanvasBackgroundAlpha;
        if (effectiveAlpha > 0) {
            mBackgroundPaint.setColor(Color.argb(effectiveAlpha, Color.red(bgColor), Color.green(bgColor), Color.blue(bgColor)));
            mBaseCanvas.drawRect(0, 0, width, height, mBackgroundPaint);
            drawTemplate(mBaseCanvas, width, height, effectiveAlpha);
        }

        int startIdx = findRenderStartIndex();
        int activeBgIdx = findActiveBackgroundIndex(startIdx);
        mDrawMoveBackgroundIndex = activeBgIdx;
        if (activeBgIdx != -1) {
            DrawMove bgMove = mDrawMoveHistory.get(activeBgIdx);
            Bitmap bmp = bgMove.getCachedBackgroundBitmap();
            if (bmp != null && !bmp.isRecycled()) {
                Matrix matrix = bgMove.getBackgroundMatrix();
                if (matrix != null) {
                    mBaseCanvas.drawBitmap(bmp, matrix, null);
                } else {
                    mBaseCanvas.drawBitmap(bmp, 0, 0, null);
                }
            }
        }

        // 2. Render independent stroke layer (eraser only clears this layer, never damages background image!)
        mStrokeBitmap.eraseColor(Color.TRANSPARENT);

        for (int i = startIdx; i <= mDrawMoveHistoryIndex; i++) {
            DrawMove drawMove = mDrawMoveHistory.get(i);
            DrawingMode mode = drawMove.getDrawingMode();
            if (mode == null) continue;

            switch (mode) {
                case RESTORED_STROKES:
                    Bitmap layer = drawMove.getLayerBitmap();
                    if (layer != null && !layer.isRecycled()) {
                        mStrokeCanvas.drawBitmap(layer, 0, 0, null);
                    }
                    break;

                case DRAW:
                    drawStrokeMove(drawMove, activeBgIdx != -1);
                    break;

                case TEXT:
                    drawTextMove(drawMove);
                    break;

                case ERASER:
                    if (drawMove.getDrawingPath() != null) {
                        Paint p = drawMove.getPaint();
                        p.setXfermode(mEraserXferMode);
                        p.setStyle(Paint.Style.STROKE);
                        mStrokeCanvas.drawPath(drawMove.getDrawingPath(), p);
                        p.setXfermode(null);
                    }
                    break;

                default:
                    break;
            }
        }

        // 3. Composite base + stroke layers into content bitmap
        mContentBitmap.eraseColor(Color.TRANSPARENT);
        mContentCanvas.drawBitmap(mBaseBitmap, 0, 0, null);
        mContentCanvas.drawBitmap(mStrokeBitmap, 0, 0, null);

        if (forDisplay && onDrawViewListener != null && mDrawMoveHistoryIndex == mDrawMoveHistory.size() - 1) {
            onDrawViewListener.onAllMovesPainted();
        }
    }

    private int resolveEffectiveBackgroundColor() {
        if (mCanvasTemplate == CanvasTemplate.DARK_BOARD) {
            return Color.rgb(30, 34, 42);
        }
        return mBackgroundColor == -1 ? Color.WHITE : mBackgroundColor;
    }

    private void drawTemplate(Canvas canvas, int width, int height, int alpha) {
        if (mCanvasTemplate == CanvasTemplate.BLANK
                || mCanvasTemplate == CanvasTemplate.DARK_BOARD
                || mCanvasTemplate == CanvasTemplate.TRANSPARENT) {
            return;
        }
        int lineAlpha = (int) (alpha * 0.55f);
        if (mCanvasTemplate == CanvasTemplate.GRID) {
            mTemplatePaint.setStyle(Paint.Style.STROKE);
            mTemplatePaint.setStrokeWidth(1f * mDensity);
            mTemplatePaint.setColor(Color.argb(lineAlpha, 190, 205, 224));
            float step = 24f * mDensity;
            for (float x = step; x < width; x += step) {
                canvas.drawLine(x, 0, x, height, mTemplatePaint);
            }
            for (float y = step; y < height; y += step) {
                canvas.drawLine(0, y, width, y, mTemplatePaint);
            }
        } else if (mCanvasTemplate == CanvasTemplate.LINED) {
            mTemplatePaint.setStyle(Paint.Style.STROKE);
            mTemplatePaint.setStrokeWidth(1f * mDensity);
            mTemplatePaint.setColor(Color.argb(lineAlpha, 185, 202, 225));
            float step = 30f * mDensity;
            for (float y = step * 1.5f; y < height; y += step) {
                canvas.drawLine(0, y, width, y, mTemplatePaint);
            }
            // Subtle vertical margin line
            mTemplatePaint.setColor(Color.argb((int) (alpha * 0.35f), 235, 130, 130));
            float marginX = 36f * mDensity;
            canvas.drawLine(marginX, 0, marginX, height, mTemplatePaint);
        } else if (mCanvasTemplate == CanvasTemplate.DOTTED) {
            mTemplatePaint.setStyle(Paint.Style.FILL);
            mTemplatePaint.setColor(Color.argb(lineAlpha, 165, 178, 198));
            float step = 22f * mDensity;
            float r = 1.6f * mDensity;
            for (float y = step; y < height; y += step) {
                for (float x = step; x < width; x += step) {
                    canvas.drawCircle(x, y, r, mTemplatePaint);
                }
            }
        }
    }

    private void drawStrokeMove(DrawMove drawMove, boolean hasBackgroundImage) {
        DrawingTool tool = drawMove.getDrawingTool();
        if (tool == null) tool = DrawingTool.PEN;
        Paint paint = drawMove.getPaint();

        switch (tool) {
            case PEN:
                List<DrawMove.PressurePoint> pts = drawMove.getPressurePoints();
                if (pts != null && pts.size() >= 2) {
                    mPressurePaint.setColor(paint.getColor());
                    mPressurePaint.setAlpha(paint.getAlpha());
                    mPressurePaint.setPathEffect(paint.getPathEffect());
                    float baseWidth = paint.getStrokeWidth();
                    for (int k = 1; k < pts.size(); k++) {
                        DrawMove.PressurePoint p0 = pts.get(k - 1);
                        DrawMove.PressurePoint p1 = pts.get(k);
                        float pr = Math.max(0.12f, Math.min(1.0f, (p0.pressure + p1.pressure) * 0.5f));
                        mPressurePaint.setStrokeWidth(Math.max(1.5f, baseWidth * (0.35f + 1.15f * pr)));
                        mStrokeCanvas.drawLine(p0.x, p0.y, p1.x, p1.y, mPressurePaint);
                    }
                } else if (drawMove.getDrawingPath() != null) {
                    mStrokeCanvas.drawPath(drawMove.getDrawingPath(), paint);
                }
                break;

            case HIGHLIGHTER:
                if (drawMove.getDrawingPath() != null) {
                    mStrokeCanvas.drawPath(drawMove.getDrawingPath(), paint);
                }
                break;

            case MOSAIC:
                if (drawMove.getDrawingPath() != null) {
                    ensureMosaicSource(drawMove.getMosaicBlockSize(), hasBackgroundImage);
                    if (mMosaicSourceBitmap != null) {
                        mMosaicPaint.setShader(new BitmapShader(mMosaicSourceBitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP));
                        mMosaicPaint.setStrokeWidth(Math.max(paint.getStrokeWidth() * 1.8f, 24f));
                        mStrokeCanvas.drawPath(drawMove.getDrawingPath(), mMosaicPaint);
                        mMosaicPaint.setShader(null);
                    }
                }
                break;

            case LINE:
                mStrokeCanvas.drawLine(drawMove.getStartX(), drawMove.getStartY(),
                        drawMove.getEndX(), drawMove.getEndY(), paint);
                break;

            case ARROW:
                drawArrow(mStrokeCanvas, drawMove.getStartX(), drawMove.getStartY(),
                        drawMove.getEndX(), drawMove.getEndY(), paint);
                break;

            case RECTANGLE:
                mAuxRect.set(
                        Math.min(drawMove.getStartX(), drawMove.getEndX()),
                        Math.min(drawMove.getStartY(), drawMove.getEndY()),
                        Math.max(drawMove.getStartX(), drawMove.getEndX()),
                        Math.max(drawMove.getStartY(), drawMove.getEndY()));
                mStrokeCanvas.drawRect(mAuxRect, paint);
                break;

            case CIRCLE:
                float radius = (float) Math.hypot(drawMove.getEndX() - drawMove.getStartX(),
                        drawMove.getEndY() - drawMove.getStartY());
                mStrokeCanvas.drawCircle(drawMove.getStartX(), drawMove.getStartY(), radius, paint);
                break;

            case ELLIPSE:
                mAuxRect.set(
                        Math.min(drawMove.getStartX(), drawMove.getEndX()),
                        Math.min(drawMove.getStartY(), drawMove.getEndY()),
                        Math.max(drawMove.getStartX(), drawMove.getEndX()),
                        Math.max(drawMove.getStartY(), drawMove.getEndY()));
                mStrokeCanvas.drawOval(mAuxRect, paint);
                break;

            default:
                break;
        }
    }

    private void drawArrow(Canvas canvas, float sx, float sy, float ex, float ey, Paint paint) {
        canvas.drawLine(sx, sy, ex, ey, paint);
        float dx = ex - sx;
        float dy = ey - sy;
        if (Math.hypot(dx, dy) < 4f) return;
        double angle = Math.atan2(dy, dx);
        float headLen = Math.max(22f, paint.getStrokeWidth() * 3.2f);
        double wingAngle = Math.toRadians(30.0);
        float x1 = (float) (ex - headLen * Math.cos(angle - wingAngle));
        float y1 = (float) (ey - headLen * Math.sin(angle - wingAngle));
        float x2 = (float) (ex - headLen * Math.cos(angle + wingAngle));
        float y2 = (float) (ey - headLen * Math.sin(angle + wingAngle));
        canvas.drawLine(ex, ey, x1, y1, paint);
        canvas.drawLine(ex, ey, x2, y2, paint);
    }

    private void drawTextMove(DrawMove drawMove) {
        if (drawMove.isTextDeleted()) return;
        String text = drawMove.getText();
        if (text == null || text.isEmpty()) return;

        Paint paint = drawMove.getPaint();
        paint.setStyle(Paint.Style.FILL);
        String[] lines = text.split("\n", -1);
        Paint.FontMetrics fm = paint.getFontMetrics();
        float lineHeight = (fm.descent - fm.ascent) * 1.15f;
        float maxWidth = 0f;
        for (String line : lines) {
            maxWidth = Math.max(maxWidth, paint.measureText(line));
        }

        float baseX = drawMove.getEndX();
        float baseY = drawMove.getEndY();
        float padH = 8f * mDensity;
        float padV = 5f * mDensity;
        float top = baseY + fm.ascent - padV;
        float bottom = baseY + (lines.length - 1) * lineHeight + fm.descent + padV;
        RectF bounds = new RectF(baseX - padH, top, baseX + maxWidth + padH, bottom);
        drawMove.setTextBounds(bounds);

        if (drawMove.getTextBackgroundColor() != 0) {
            mOverlayPaint.setStyle(Paint.Style.FILL);
            mOverlayPaint.setColor(drawMove.getTextBackgroundColor());
            canvasDrawRoundRect(mStrokeCanvas, bounds, 6f * mDensity, mOverlayPaint);
        }

        for (int lineIdx = 0; lineIdx < lines.length; lineIdx++) {
            mStrokeCanvas.drawText(lines[lineIdx], baseX, baseY + lineIdx * lineHeight, paint);
        }
    }

    private void canvasDrawRoundRect(Canvas canvas, RectF rect, float radius, Paint paint) {
        canvas.drawRoundRect(rect, radius, radius, paint);
    }

    private void ensureMosaicSource(int blockSize, boolean hasBackgroundImage) {
        int key = blockSize * 31 + mDrawMoveBackgroundIndex * 7 + (hasBackgroundImage ? 1 : 0)
                + mCanvasTemplate.ordinal() * 13;
        if (mMosaicSourceBitmap != null && !mMosaicSourceBitmap.isRecycled() && mMosaicSourceKey == key) {
            return;
        }
        if (mMosaicSourceBitmap != null && !mMosaicSourceBitmap.isRecycled()) {
            mMosaicSourceBitmap.recycle();
        }
        int w = mBaseBitmap.getWidth();
        int h = mBaseBitmap.getHeight();
        int block = Math.max(10, blockSize);
        if (hasBackgroundImage) {
            int smallW = Math.max(1, w / block);
            int smallH = Math.max(1, h / block);
            Bitmap down = Bitmap.createScaledBitmap(mBaseBitmap, smallW, smallH, true);
            mMosaicSourceBitmap = Bitmap.createScaledBitmap(down, w, h, false);
            down.recycle();
        } else {
            // Visible privacy pixel-block pattern even on plain white/dark paper
            mMosaicSourceBitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
            Canvas c = new Canvas(mMosaicSourceBitmap);
            Paint p = new Paint();
            boolean dark = mCanvasTemplate == CanvasTemplate.DARK_BOARD;
            int[] tones = dark
                    ? new int[]{Color.rgb(65, 72, 86), Color.rgb(88, 96, 112), Color.rgb(52, 58, 70), Color.rgb(104, 112, 130)}
                    : new int[]{Color.rgb(210, 214, 222), Color.rgb(184, 190, 202), Color.rgb(228, 231, 238), Color.rgb(165, 172, 186)};
            for (int y = 0; y < h; y += block) {
                for (int x = 0; x < w; x += block) {
                    int hash = ((x / block) * 73856093 ^ (y / block) * 19349663) & 3;
                    p.setColor(tones[hash]);
                    c.drawRect(x, y, Math.min(x + block, w), Math.min(y + block, h), p);
                }
            }
        }
        mMosaicSourceKey = key;
    }

    private SerializablePaint getNewPaintParams() {
        SerializablePaint paint = new SerializablePaint();
        paint.setDither(mDither);
        paint.setAntiAlias(mAntiAlias);
        paint.setStrokeCap(mLineCap);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setTypeface(mFontFamily);
        paint.setTextSize(mFontSize);

        if (mDrawingMode == DrawingMode.ERASER) {
            paint.setColor(Color.TRANSPARENT);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(mDrawWidth);
            paint.setAlpha(255);
        } else if (mDrawingMode == DrawingMode.TEXT) {
            paint.setColor(mDrawColor);
            paint.setStyle(Paint.Style.FILL);
            paint.setAlpha(mDrawAlpha);
        } else if (mDrawingTool == DrawingTool.HIGHLIGHTER) {
            paint.setColor(mDrawColor);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(mDrawWidth * 2.4f, 22f));
            paint.setAlpha(Math.min(mDrawAlpha, 110));
            paint.setStrokeCap(Paint.Cap.ROUND);
        } else {
            paint.setColor(mDrawColor);
            boolean fillable = mDrawingTool == DrawingTool.RECTANGLE
                    || mDrawingTool == DrawingTool.CIRCLE
                    || mDrawingTool == DrawingTool.ELLIPSE;
            paint.setStyle(fillable ? mPaintStyle : Paint.Style.STROKE);
            paint.setStrokeWidth(mDrawWidth);
            paint.setAlpha(mDrawAlpha);
            if (mDashed && mDrawingTool != DrawingTool.MOSAIC) {
                float dash = Math.max(8f, mDrawWidth * 2.6f);
                paint.setPathEffect(new DashPathEffect(new float[]{dash, dash * 0.7f}, 0f));
            }
        }
        return paint;
    }

    private void recomputeBackgroundIndex() {
        int start = findRenderStartIndex();
        mDrawMoveBackgroundIndex = findActiveBackgroundIndex(start);
        invalidateMosaicCache();
    }

    // PUBLIC API

    public boolean restartDrawing() {
        if (mDrawMoveHistory != null) {
            for (DrawMove m : mDrawMoveHistory) {
                m.recycleTransientBitmaps();
            }
            mDrawMoveHistory.clear();
            mDrawMoveHistoryIndex = -1;
            mDrawMoveBackgroundIndex = -1;
            mSelectedTextMove = null;
            invalidateMosaicCache();
            resetZoom();
            invalidate();
            if (onDrawViewListener != null) onDrawViewListener.onClearDrawing();
            return true;
        }
        invalidate();
        return false;
    }

    public void clearCanvasUndoable() {
        if (mDrawMoveHistoryIndex >= -1 && mDrawMoveHistoryIndex < mDrawMoveHistory.size() - 1) {
            trimRedoHistory();
        }
        mDrawMoveHistory.add(DrawMove.newInstance()
                .setDrawingMode(DrawingMode.CLEAR)
                .setPaint(new SerializablePaint()));
        mDrawMoveHistoryIndex = mDrawMoveHistory.size() - 1;
        mSelectedTextMove = null;
        recomputeBackgroundIndex();
        invalidate();
        if (onDrawViewListener != null) onDrawViewListener.onEndDrawing();
    }

    public boolean undo() {
        if (mDrawMoveHistoryIndex > -1 && !mDrawMoveHistory.isEmpty()) {
            mDrawMoveHistoryIndex--;
            mSelectedTextMove = null;
            recomputeBackgroundIndex();
            invalidate();
            return true;
        }
        invalidate();
        return false;
    }

    public boolean canUndo() {
        return mDrawMoveHistoryIndex > -1 && !mDrawMoveHistory.isEmpty();
    }

    public boolean redo() {
        if (canRedo()) {
            mDrawMoveHistoryIndex++;
            mSelectedTextMove = null;
            recomputeBackgroundIndex();
            invalidate();
            return true;
        }
        invalidate();
        return false;
    }

    public boolean canRedo() {
        return mDrawMoveHistoryIndex < mDrawMoveHistory.size() - 1;
    }

    public boolean hasVisibleContent() {
        int start = findRenderStartIndex();
        for (int i = start; i <= mDrawMoveHistoryIndex; i++) {
            DrawMove m = mDrawMoveHistory.get(i);
            if (m.hasBackgroundImage()) return true;
            if (m.getDrawingMode() == DrawingMode.RESTORED_STROKES && m.getLayerBitmap() != null) return true;
            if (m.getDrawingMode() == DrawingMode.DRAW || m.getDrawingMode() == DrawingMode.ERASER) return true;
            if (m.getDrawingMode() == DrawingMode.TEXT && !m.isTextDeleted() && m.getText() != null && !m.getText().isEmpty()) {
                return true;
            }
        }
        return false;
    }

    public Object[] createCapture(DrawingCapture drawingCapture) {
        if (mContentBitmap == null) throw new IllegalStateException("Canvas has not been measured");
        renderContent(false);
        boolean isTransparent = mCanvasTemplate == CanvasTemplate.TRANSPARENT || mCanvasBackgroundAlpha == 0;
        Object[] result = new Object[2];
        switch (drawingCapture) {
            case BITMAP:
                result[0] = mContentBitmap.copy(Bitmap.Config.ARGB_8888, false);
                result[1] = isTransparent ? "PNG" : "JPG";
                break;
            case BYTES:
                ByteArrayOutputStream stream = new ByteArrayOutputStream();
                mContentBitmap.compress(isTransparent ? Bitmap.CompressFormat.PNG : Bitmap.CompressFormat.JPEG, 100, stream);
                result[0] = stream.toByteArray();
                result[1] = isTransparent ? "PNG" : "JPG";
                break;
        }
        return result;
    }

    public Bitmap createExportBitmap(boolean preserveTransparency) {
        if (mContentBitmap == null) throw new IllegalStateException("Canvas has not been measured");
        int savedAlpha = mCanvasBackgroundAlpha;
        if (preserveTransparency && mCanvasTemplate == CanvasTemplate.TRANSPARENT) {
            mCanvasBackgroundAlpha = 0;
        }
        renderContent(false);
        mCanvasBackgroundAlpha = savedAlpha;

        if (preserveTransparency) {
            return mContentBitmap.copy(Bitmap.Config.ARGB_8888, false);
        }
        Bitmap flat = Bitmap.createBitmap(mContentBitmap.getWidth(), mContentBitmap.getHeight(), Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(flat);
        c.drawColor(resolveEffectiveBackgroundColor());
        c.drawBitmap(mContentBitmap, 0, 0, null);
        return flat;
    }

    // Crop & Rotate

    public void enterCropMode() {
        if (mContentBitmap == null) return;
        mModeBeforeCrop = (mDrawingMode == DrawingMode.CROP) ? DrawingMode.DRAW : mDrawingMode;
        float w = mContentBitmap.getWidth();
        float h = mContentBitmap.getHeight();
        mCropRect.set(w * 0.1f, h * 0.1f, w * 0.9f, h * 0.9f);
        mDrawingMode = DrawingMode.CROP;
        resetZoom();
        invalidate();
    }

    public void cancelCropMode() {
        if (mDrawingMode == DrawingMode.CROP) {
            mDrawingMode = mModeBeforeCrop;
            mCropRect.setEmpty();
            invalidate();
        }
    }

    public boolean applyCrop() {
        if (mDrawingMode != DrawingMode.CROP || mContentBitmap == null || mCropRect.isEmpty()) return false;
        renderContent(false);
        int left = Math.max(0, Math.min(mContentBitmap.getWidth() - 2, (int) mCropRect.left));
        int top = Math.max(0, Math.min(mContentBitmap.getHeight() - 2, (int) mCropRect.top));
        int right = Math.max(left + 2, Math.min(mContentBitmap.getWidth(), (int) mCropRect.right));
        int bottom = Math.max(top + 2, Math.min(mContentBitmap.getHeight(), (int) mCropRect.bottom));
        Bitmap cropped = Bitmap.createBitmap(mContentBitmap, left, top, right - left, bottom - top);
        mDrawingMode = mModeBeforeCrop;
        mCropRect.setEmpty();
        replaceWithFlattenedImageUndoable(cropped);
        cropped.recycle();
        return true;
    }

    public boolean rotateCanvas90() {
        if (mContentBitmap == null) return false;
        renderContent(false);
        Matrix rot = new Matrix();
        rot.postRotate(90f);
        Bitmap rotated = Bitmap.createBitmap(mContentBitmap, 0, 0,
                mContentBitmap.getWidth(), mContentBitmap.getHeight(), rot, true);
        replaceWithFlattenedImageUndoable(rotated);
        rotated.recycle();
        return true;
    }

    private void replaceWithFlattenedImageUndoable(Bitmap image) {
        if (mDrawMoveHistoryIndex >= -1 && mDrawMoveHistoryIndex < mDrawMoveHistory.size() - 1) {
            trimRedoHistory();
        }
        // Push a CLEAR marker and then the flattened image as background so undo restores cleanly
        mDrawMoveHistory.add(DrawMove.newInstance()
                .setDrawingMode(DrawingMode.CLEAR)
                .setPaint(new SerializablePaint()));
        mDrawMoveHistoryIndex = mDrawMoveHistory.size() - 1;
        setBackgroundImage(image, BackgroundType.BITMAP, BackgroundScale.CENTER_INSIDE);
    }

    // Draft persistence helpers

    @Nullable
    public Bitmap captureBackgroundSnapshotForDraft() {
        int start = findRenderStartIndex();
        int idx = findActiveBackgroundIndex(start);
        if (idx == -1) return null;
        Bitmap bmp = mDrawMoveHistory.get(idx).getCachedBackgroundBitmap();
        if (bmp == null || bmp.isRecycled()) return null;
        return bmp.copy(Bitmap.Config.ARGB_8888, false);
    }

    @Nullable
    public float[] captureBackgroundMatrixForDraft() {
        int start = findRenderStartIndex();
        int idx = findActiveBackgroundIndex(start);
        if (idx == -1) return null;
        Matrix m = mDrawMoveHistory.get(idx).getBackgroundMatrix();
        if (m == null) return null;
        float[] values = new float[9];
        m.getValues(values);
        return values;
    }

    @Nullable
    public Bitmap captureStrokesSnapshotForDraft() {
        if (mStrokeBitmap == null) return null;
        renderContent(false);
        return mStrokeBitmap.copy(Bitmap.Config.ARGB_8888, false);
    }

    public void restoreFromDraft(
            @Nullable Bitmap bgBitmap,
            @Nullable float[] bgMatrixValues,
            @Nullable Bitmap strokesBitmap,
            @NonNull CanvasTemplate template,
            int bgColor,
            int bgAlpha) {
        restartDrawing();
        mCanvasTemplate = template;
        mBackgroundColor = bgColor;
        mCanvasBackgroundAlpha = bgAlpha;
        mBackgroundPaint.setColor(bgColor);

        if (bgBitmap != null && !bgBitmap.isRecycled()) {
            Matrix matrix = new Matrix();
            if (bgMatrixValues != null && bgMatrixValues.length == 9) {
                matrix.setValues(bgMatrixValues);
            } else if (getWidth() > 0 && getHeight() > 0) {
                matrix.setRectToRect(
                        new RectF(0, 0, bgBitmap.getWidth(), bgBitmap.getHeight()),
                        new RectF(0, 0, getWidth(), getHeight()),
                        Matrix.ScaleToFit.CENTER);
            }
            Bitmap copy = bgBitmap.copy(Bitmap.Config.ARGB_8888, false);
            mDrawMoveHistory.add(DrawMove.newInstance()
                    .setBackgroundBitmap(copy, matrix)
                    .setPaint(new SerializablePaint()));
            mDrawMoveHistoryIndex = mDrawMoveHistory.size() - 1;
            mDrawMoveBackgroundIndex = mDrawMoveHistoryIndex;
        }

        if (strokesBitmap != null && !strokesBitmap.isRecycled()) {
            Bitmap copy = strokesBitmap.copy(Bitmap.Config.ARGB_8888, false);
            mDrawMoveHistory.add(DrawMove.newInstance()
                    .setDrawingMode(DrawingMode.RESTORED_STROKES)
                    .setLayerBitmap(copy)
                    .setPaint(new SerializablePaint()));
            mDrawMoveHistoryIndex = mDrawMoveHistory.size() - 1;
        }
        invalidateMosaicCache();
        invalidate();
    }

    // Text update APIs

    public void refreshLastText(String newText) {
        if (mDrawMoveHistoryIndex >= 0 && mDrawMoveHistoryIndex < mDrawMoveHistory.size()
                && mDrawMoveHistory.get(mDrawMoveHistoryIndex).getDrawingMode() == DrawingMode.TEXT) {
            DrawMove move = mDrawMoveHistory.get(mDrawMoveHistoryIndex);
            move.setText(newText);
            move.setTextBackgroundColor(mTextBackgroundColor);
            move.getPaint().setTextSize(mFontSize);
            move.getPaint().setColor(mDrawColor);
            mSelectedTextMove = move;
            invalidate();
        } else {
            Log.e(TAG, "The last item that you want to refresh text isn't TEXT element.");
        }
    }

    public void refreshLastText(String newText, float fontSizePx, int textColor, int bgColor) {
        mFontSize = fontSizePx;
        mDrawColor = textColor;
        mTextBackgroundColor = bgColor;
        refreshLastText(newText);
    }

    public void updateTextMove(DrawMove move, String newText, float fontSizePx, int textColor, int bgColor) {
        if (move == null) return;
        move.setText(newText);
        move.setTextBackgroundColor(bgColor);
        move.getPaint().setTextSize(fontSizePx);
        move.getPaint().setColor(textColor);
        move.setTextDeleted(false);
        invalidate();
        if (onDrawViewListener != null) onDrawViewListener.onEndDrawing();
    }

    public void deleteTextMove(DrawMove move) {
        if (move == null) return;
        move.setTextDeleted(true);
        if (mSelectedTextMove == move) mSelectedTextMove = null;
        invalidate();
        if (onDrawViewListener != null) onDrawViewListener.onEndDrawing();
    }

    public void cancelTextRequest() {
        if (mDrawMoveHistory != null && mDrawMoveHistoryIndex >= 0
                && mDrawMoveHistoryIndex == mDrawMoveHistory.size() - 1) {
            mDrawMoveHistory.remove(mDrawMoveHistoryIndex);
            mDrawMoveHistoryIndex--;
            invalidate();
        }
    }

    public void clearSelectedText() {
        if (mSelectedTextMove != null) {
            mSelectedTextMove = null;
            invalidate();
        }
    }

    // Zoom control

    public void resetZoom() {
        mZoomFactor = 1.0f;
        mPanX = 0f;
        mPanY = 0f;
        if (onToolInteractionListener != null) {
            onToolInteractionListener.onZoomChanged(mZoomFactor);
        }
        invalidate();
    }

    public float getZoomFactor() {
        return mZoomFactor;
    }

    // Getters & Setters

    public int getDrawAlpha() { return mDrawAlpha; }
    public int getDrawColor() { return mDrawColor; }
    public int getDrawWidth() { return mDrawWidth; }
    public DrawingMode getDrawingMode() { return mDrawingMode; }
    public DrawingTool getDrawingTool() { return mDrawingTool; }
    public int getBackgroundColor() { return mBackgroundColor; }
    public int getCanvasBackgroundAlpha() { return mCanvasBackgroundAlpha; }
    public CanvasTemplate getCanvasTemplate() { return mCanvasTemplate; }
    public SerializablePaint.Style getPaintStyle() { return mPaintStyle; }
    public SerializablePaint.Cap getLineCap() { return mLineCap; }
    public Typeface getFontFamily() { return mFontFamily; }
    public float getFontSize() { return mFontSize; }
    public int getTextBackgroundColor() { return mTextBackgroundColor; }
    public boolean isDashed() { return mDashed; }
    public int getMosaicBlockSize() { return mMosaicBlockSize; }
    public boolean isStylusOnly() { return mStylusOnly; }
    public boolean isPressureEnabled() { return mPressureEnabled; }
    public boolean isAntiAlias() { return mAntiAlias; }
    public boolean isDither() { return mDither; }
    public boolean isZoomEnabled() { return mZoomEnabled; }
    public boolean isDrawViewEmpty() { return mDrawMoveHistory == null || mDrawMoveHistory.isEmpty(); }
    public boolean isForCamera() { return this.isForCamera; }

    public DrawView setDrawAlpha(int drawAlpha) { this.mDrawAlpha = Math.max(10, Math.min(255, drawAlpha)); return this; }
    public DrawView setDrawColor(int drawColor) { this.mDrawColor = drawColor; return this; }
    public DrawView setDrawWidth(int drawWidth) { this.mDrawWidth = Math.max(1, drawWidth); return this; }
    public DrawView setDrawingMode(DrawingMode drawingMode) {
        if (this.mDrawingMode == DrawingMode.CROP && drawingMode != DrawingMode.CROP) {
            mCropRect.setEmpty();
        }
        this.mDrawingMode = drawingMode;
        if (drawingMode != DrawingMode.TEXT) mSelectedTextMove = null;
        invalidate();
        return this;
    }
    public DrawView setDrawingTool(DrawingTool drawingTool) { this.mDrawingTool = drawingTool; return this; }
    public DrawView setBackgroundDrawColor(int backgroundColor) {
        this.mBackgroundColor = backgroundColor;
        if (mBackgroundPaint != null) mBackgroundPaint.setColor(backgroundColor);
        invalidateMosaicCache();
        invalidate();
        return this;
    }
    public DrawView setDrawViewBackgroundColor(int backgroundColor) { return setBackgroundDrawColor(backgroundColor); }
    public DrawView setCanvasBackgroundAlpha(int alpha) {
        this.mCanvasBackgroundAlpha = Math.max(0, Math.min(255, alpha));
        invalidate();
        return this;
    }
    public DrawView setCanvasTemplate(CanvasTemplate template) {
        this.mCanvasTemplate = template;
        if (template == CanvasTemplate.TRANSPARENT) {
            this.mBackgroundColor = Color.WHITE;
        } else if (template == CanvasTemplate.DARK_BOARD) {
            this.mBackgroundColor = Color.rgb(30, 34, 42);
        } else if (this.mBackgroundColor == Color.rgb(30, 34, 42)) {
            this.mBackgroundColor = Color.WHITE;
        }
        invalidateMosaicCache();
        invalidate();
        return this;
    }
    public DrawView setPaintStyle(SerializablePaint.Style paintStyle) { this.mPaintStyle = paintStyle; return this; }
    public DrawView setLineCap(SerializablePaint.Cap lineCap) { this.mLineCap = lineCap; return this; }
    public DrawView setFontFamily(Typeface fontFamily) { this.mFontFamily = fontFamily; return this; }
    public DrawView setFontSize(float fontSize) { this.mFontSize = fontSize; return this; }
    public DrawView setTextBackgroundColor(int color) { this.mTextBackgroundColor = color; return this; }
    public DrawView setDashed(boolean dashed) { this.mDashed = dashed; return this; }
    public DrawView setMosaicBlockSize(int size) { this.mMosaicBlockSize = Math.max(10, Math.min(60, size)); invalidateMosaicCache(); return this; }
    public DrawView setStylusOnly(boolean stylusOnly) { this.mStylusOnly = stylusOnly; return this; }
    public DrawView setPressureEnabled(boolean pressureEnabled) { this.mPressureEnabled = pressureEnabled; return this; }
    public DrawView setAntiAlias(boolean antiAlias) { this.mAntiAlias = antiAlias; return this; }
    public DrawView setDither(boolean dither) { this.mDither = dither; return this; }
    public DrawView setZoomEnabled(boolean zoomEnabled) { this.mZoomEnabled = zoomEnabled; return this; }
    public DrawView setMaxZoomFactor(float maxZoomFactor) { this.mMaxZoomFactor = Math.max(1f, maxZoomFactor); return this; }

    public DrawView setBackgroundImage(@NonNull Object backgroundImage,
                                       @NonNull BackgroundType backgroundType,
                                       @NonNull BackgroundScale backgroundScale) {
        if (!(backgroundImage instanceof File) && !(backgroundImage instanceof Bitmap)
                && !(backgroundImage instanceof byte[])) {
            throw new RuntimeException("Background image must be File, Bitmap or ByteArray");
        }
        if (onDrawViewListener != null) onDrawViewListener.onStartDrawing();
        if (mDrawMoveHistoryIndex >= -1 && mDrawMoveHistoryIndex < mDrawMoveHistory.size() - 1) {
            trimRedoHistory();
        }
        Bitmap bitmap = bitmapForBackground(backgroundImage, backgroundType);
        Matrix matrix = new Matrix();
        int targetW = getWidth() > 0 ? getWidth() : bitmap.getWidth();
        int targetH = getHeight() > 0 ? getHeight() : bitmap.getHeight();
        switch (backgroundScale) {
            case CENTER_CROP:
                matrix = MatrixUtils.GetCenterCropMatrix(
                        new RectF(0, 0, bitmap.getWidth(), bitmap.getHeight()),
                        new RectF(0, 0, targetW, targetH));
                break;
            case CENTER_INSIDE:
                matrix.setRectToRect(
                        new RectF(0, 0, bitmap.getWidth(), bitmap.getHeight()),
                        new RectF(0, 0, targetW, targetH), Matrix.ScaleToFit.CENTER);
                break;
            case FIT_XY:
                matrix.setRectToRect(
                        new RectF(0, 0, bitmap.getWidth(), bitmap.getHeight()),
                        new RectF(0, 0, targetW, targetH), Matrix.ScaleToFit.FILL);
                break;
            case FIT_START:
                matrix.setRectToRect(
                        new RectF(0, 0, bitmap.getWidth(), bitmap.getHeight()),
                        new RectF(0, 0, targetW, targetH), Matrix.ScaleToFit.START);
                break;
            case FIT_END:
                matrix.setRectToRect(
                        new RectF(0, 0, bitmap.getWidth(), bitmap.getHeight()),
                        new RectF(0, 0, targetW, targetH), Matrix.ScaleToFit.END);
                break;
        }
        mDrawMoveHistory.add(DrawMove.newInstance()
                .setBackgroundBitmap(bitmap, matrix)
                .setPaint(new SerializablePaint()));
        mDrawMoveHistoryIndex = mDrawMoveHistory.size() - 1;
        mDrawMoveBackgroundIndex = mDrawMoveHistoryIndex;
        invalidateMosaicCache();
        if (onDrawViewListener != null) onDrawViewListener.onEndDrawing();
        invalidate();
        return this;
    }

    private Bitmap bitmapForBackground(Object image, BackgroundType type) {
        if (type == BackgroundType.BITMAP) {
            return ((Bitmap) image).copy(Bitmap.Config.ARGB_8888, false);
        }
        return BitmapUtils.GetBitmapForDrawView(this, image, type, 80);
    }

    @Override
    protected Parcelable onSaveInstanceState() {
        Bundle bundle = new Bundle();
        bundle.putParcelable("superState", super.onSaveInstanceState());
        return bundle;
    }

    @Override
    protected void onRestoreInstanceState(Parcelable state) {
        if (state instanceof Bundle) {
            state = ((Bundle) state).getParcelable("superState");
        }
        super.onRestoreInstanceState(state);
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
    }

    public void releaseResources() {
        if (mDrawMoveHistory != null) {
            for (DrawMove m : mDrawMoveHistory) m.recycleTransientBitmaps();
            mDrawMoveHistory.clear();
        }
        recycleBuffers();
    }

    // Listeners

    public void setOnDrawViewListener(OnDrawViewListener onDrawViewListener) {
        this.onDrawViewListener = onDrawViewListener;
    }

    public void setOnToolInteractionListener(OnToolInteractionListener listener) {
        this.onToolInteractionListener = listener;
    }

    public interface OnDrawViewListener {
        void onStartDrawing();
        void onEndDrawing();
        void onClearDrawing();
        void onRequestText();
        void onAllMovesPainted();
    }

    public interface OnToolInteractionListener {
        void onColorSampled(int color, boolean finished);
        void onEditTextRequested(DrawMove move);
        void onZoomChanged(float zoomFactor);
    }
}
