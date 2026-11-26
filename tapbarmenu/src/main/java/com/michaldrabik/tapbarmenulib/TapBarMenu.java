/* Modified for AndroidX and Quick Draw Everywhere QA on 2026-11-26.
 * Original attribution is preserved below and in THIRD_PARTY_NOTICES.md.
 */
package com.michaldrabik.tapbarmenulib;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ValueAnimator;
import android.annotation.TargetApi;
import android.content.Context;
import android.content.res.TypedArray;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.Animatable;
import android.graphics.drawable.Drawable;
import android.os.Build;
import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.core.content.res.ResourcesCompat;
import android.util.AttributeSet;
import android.view.Gravity;
import android.view.HapticFeedbackConstants;
import android.view.MotionEvent;
import android.view.SoundEffectConstants;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.LinearLayout;

/**
 * TapBar Menu Layout.
 *
 * @author Michal Drabik (michal.drabik0@gmail.com) on 2015-11-13.
 */
public class TapBarMenu extends LinearLayout {
	
	public static final int BUTTON_POSITION_LEFT = 0;
	public static final int BUTTON_POSITION_CENTER = 1;
	public static final int BUTTON_POSITION_RIGHT = 2;
	public static final int MENU_ANCHOR_BOTTOM = 3;
	public static final int MENU_ANCHOR_TOP = 4;
	private static final DecelerateInterpolator DECELERATE_INTERPOLATOR = new DecelerateInterpolator(
			2.5f);
	private static final int LEFT = 0;
	private static final int RIGHT = 1;
	private static final int TOP = 2;
	private static final int BOTTOM = 3;
	private static final int RADIUS = 4;
	private AnimatorSet animatorSet = new AnimatorSet();
	private ValueAnimator[] animator = new ValueAnimator[5];
	private float[] button = new float[5];
	private Path path = new Path();
	private State state = State.CLOSED;
	private Paint paint;
	private Paint pressOverlayPaint;
	private boolean buttonPressed;
	private float buttonPressScale = 1f;
	private ValueAnimator pressScaleAnimator;
	private int animationDuration;
	private float width;
	private float height;
	private float buttonLeftInitial;
	private float buttonRightInitial;
	private float yPosition;
	private Drawable iconOpenedDrawable;
	private Drawable iconClosedDrawable;
	private OnClickListener onClickListener;
	//Custom XML Attributes
	private int backgroundColor;
	private int buttonSize;
	private int buttonPosition;
	private int buttonMarginRight;
	private int buttonMarginLeft;
	private int menuAnchor;
	private boolean showMenuItems;
	
	public TapBarMenu(Context context, AttributeSet attrs) {
		super(context, attrs);
		init(attrs);
	}
	
	public TapBarMenu(Context context, AttributeSet attrs, int defStyleAttr) {
		super(context, attrs, defStyleAttr);
		init(attrs);
	}
	
	private void init(AttributeSet attrs) {
		setWillNotDraw(false);
		setupAttributes(attrs);
		setGravity(Gravity.CENTER);
		setupAnimators();
		setupPaint();
		showIcons(false);
	}
	
	private void setupAttributes(AttributeSet attrs) {
		TypedArray typedArray = getContext()
				.obtainStyledAttributes(attrs, R.styleable.TapBarMenu, 0, 0);
		
		if (typedArray.hasValue(R.styleable.TapBarMenu_tbm_iconOpened)) {
			iconOpenedDrawable = typedArray.getDrawable(R.styleable.TapBarMenu_tbm_iconOpened);
		} else {
			iconOpenedDrawable = ResourcesCompat
					.getDrawable(getContext().getResources(), R.drawable.tbm_icon_animated, null);
		}
		
		if (typedArray.hasValue(R.styleable.TapBarMenu_tbm_iconClosed)) {
			iconClosedDrawable = typedArray.getDrawable(R.styleable.TapBarMenu_tbm_iconClosed);
		} else {
			iconClosedDrawable = ResourcesCompat
					.getDrawable(getContext().getResources(), R.drawable.tbm_icon_close_animated,
							null);
		}
		
		backgroundColor = typedArray.getColor(R.styleable.TapBarMenu_tbm_backgroundColor,
				ContextCompat.getColor(getContext(), R.color.red));
		buttonSize =
				typedArray.getDimensionPixelSize(R.styleable.TapBarMenu_tbm_buttonSize,
						getResources().getDimensionPixelSize(R.dimen.defaultButtonSize));
		buttonMarginRight = typedArray
				.getDimensionPixelSize(R.styleable.TapBarMenu_tbm_buttonMarginRight, 0);
		buttonMarginLeft = typedArray
				.getDimensionPixelSize(R.styleable.TapBarMenu_tbm_buttonMarginLeft, 0);
		buttonPosition = typedArray
				.getInt(R.styleable.TapBarMenu_tbm_buttonPosition, BUTTON_POSITION_CENTER);
		menuAnchor = typedArray.getInt(R.styleable.TapBarMenu_tbm_menuAnchor, MENU_ANCHOR_BOTTOM);
		showMenuItems = typedArray.getBoolean(R.styleable.TapBarMenu_tbm_showItems, false);
		typedArray.recycle();
	}
	
	private void setupAnimators() {
		for (int i = 0; i < 5; i++) {
			animator[i] = new ValueAnimator();
		}
		
		animator[LEFT].addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
			@Override
			public void onAnimationUpdate(ValueAnimator valueAnimator) {
				button[LEFT] = (float) valueAnimator.getAnimatedValue();
			}
		});
		animator[RIGHT].addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
			@Override
			public void onAnimationUpdate(ValueAnimator valueAnimator) {
				button[RIGHT] = (float) valueAnimator.getAnimatedValue();
			}
		});
		animator[TOP].addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
			@Override
			public void onAnimationUpdate(ValueAnimator valueAnimator) {
				button[TOP] = (float) valueAnimator.getAnimatedValue();
			}
		});
		animator[BOTTOM].addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
			@Override
			public void onAnimationUpdate(ValueAnimator valueAnimator) {
				button[BOTTOM] = (float) valueAnimator.getAnimatedValue();
			}
		});
		animator[RADIUS].addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
			@Override
			public void onAnimationUpdate(ValueAnimator valueAnimator) {
				button[RADIUS] = (float) valueAnimator.getAnimatedValue();
				invalidate();
			}
		});
		animationDuration = getResources().getInteger(R.integer.animationDuration);
		animatorSet.setDuration(animationDuration);
		animatorSet.setInterpolator(DECELERATE_INTERPOLATOR);
		animatorSet.playTogether(animator);
	}
	
	private void setupMenuItems() {
		for (int i = 0; i < getChildCount(); i++) {
			getChildAt(i).setVisibility(showMenuItems ? VISIBLE : GONE);
		}
	}
	
	private void setupPaint() {
		paint = new Paint();
		paint.setColor(backgroundColor);
		paint.setAntiAlias(true);
		pressOverlayPaint = new Paint();
		pressOverlayPaint.setColor(Color.argb(68, 255, 255, 255));
		pressOverlayPaint.setAntiAlias(true);
	}

	private void animateButtonPress(boolean pressed) {
		if (buttonPressed == pressed) return;
		buttonPressed = pressed;
		if (pressScaleAnimator != null) {
			pressScaleAnimator.cancel();
		}
		float target = pressed ? 0.90f : 1f;
		pressScaleAnimator = ValueAnimator.ofFloat(buttonPressScale, target);
		pressScaleAnimator.setDuration(pressed ? 65 : 130);
		pressScaleAnimator.setInterpolator(DECELERATE_INTERPOLATOR);
		pressScaleAnimator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
			@Override
			public void onAnimationUpdate(ValueAnimator anim) {
				buttonPressScale = (float) anim.getAnimatedValue();
				invalidate();
			}
		});
		pressScaleAnimator.start();
		invalidate();
	}
	
	@Override
	protected void onAttachedToWindow() {
		super.onAttachedToWindow();
		setupMenuItems();
	}
	
	/**
	 * Opens the menu if it's closed or close it if it's opened.
	 */
	public void toggle() {
		if (state == State.OPENED) {
			close();
		} else {
			open();
		}
	}
	
	/**
	 * Open the menu.
	 */
	public void open() {
		state = State.OPENED;
		showIcons(true);
		
		animator[LEFT].setFloatValues(button[LEFT], 0);
		animator[RIGHT].setFloatValues(button[RIGHT], width);
		animator[RADIUS].setFloatValues(button[RADIUS], 0);
		animator[TOP].setFloatValues(button[TOP], 0);
		animator[BOTTOM].setFloatValues(button[BOTTOM], height);
		
		animatorSet.cancel();
		animatorSet.start();
		if (iconOpenedDrawable instanceof Animatable) {
			((Animatable) iconOpenedDrawable).start();
		}
		ViewGroup parentView = (ViewGroup) TapBarMenu.this.getParent();
		this.animate()
				.y(menuAnchor == MENU_ANCHOR_BOTTOM ? parentView.getHeight() - height : 0)
				.setDuration(animationDuration)
				.setInterpolator(DECELERATE_INTERPOLATOR)
				.start();
	}
	
	/**
	 * Close the menu.
	 */
	public void close() {
		updateDimensions(width, height);
		state = State.CLOSED;
		showIcons(false);
		
		animator[LEFT].setFloatValues(0, button[LEFT]);
		animator[RIGHT].setFloatValues(width, button[RIGHT]);
		animator[RADIUS].setFloatValues(0, button[RADIUS]);
		animator[TOP].setFloatValues(0, button[TOP]);
		animator[BOTTOM].setFloatValues(height, button[BOTTOM]);
		
		animatorSet.cancel();
		animatorSet.start();
		if (iconClosedDrawable instanceof Animatable) {
			((Animatable) iconClosedDrawable).start();
		}
		this.animate()
				.y(yPosition)
				.setDuration(animationDuration)
				.setInterpolator(DECELERATE_INTERPOLATOR)
				.start();
	}
	
	/**
	 * @return True if menu is opened. False otherwise.
	 */
	public boolean isOpened() {
		return state == State.OPENED;
	}
	
	/**
	 * Sets TapBarMenu's background color from given resource.
	 *
	 * @param colorResId Color resource id. For example: R.color.holo_blue_light
	 */
	public void setMenuBackgroundColor(int colorResId) {
		backgroundColor = ContextCompat.getColor(getContext(), colorResId);
		paint.setColor(backgroundColor);
		invalidate();
	}
	
	/**
	 * Set position of 'Open Menu' button.
	 *
	 * @param position One of: {@link #BUTTON_POSITION_CENTER}, {@link #BUTTON_POSITION_LEFT}, {@link #BUTTON_POSITION_RIGHT}.
	 */
	public void setButtonPosition(int position) {
		buttonPosition = position;
		invalidate();
	}
	
	/**
	 * Sets diameter of 'Open Menu' button.
	 *
	 * @param size Diameter in pixels.
	 */
	public void setButtonSize(int size) {
		buttonSize = size;
		invalidate();
	}
	
	/**
	 * Sets left margin for 'Open Menu' button.
	 *
	 * @param margin Left margin in pixels
	 */
	public void setButtonMarginLeft(int margin) {
		buttonMarginLeft = margin;
	}
	
	/**
	 * Sets right margin for 'Open Menu' button.
	 *
	 * @param margin Right margin in pixels
	 */
	public void setButtonMarginRight(int margin) {
		buttonMarginRight = margin;
	}
	
	/**
	 * Set anchor point of the menu. Can be either bottom or top.
	 *
	 * @param anchor One of: {@link #MENU_ANCHOR_BOTTOM}, {@link #MENU_ANCHOR_TOP}.
	 */
	public void setAnchor(int anchor) {
		menuAnchor = anchor;
	}
	
	/**
	 * Sets the passed drawable as the drawable to be used in the open state.
	 *
	 * @param openDrawable The open state drawable
	 */
	public void setIconOpenDrawable(Drawable openDrawable) {
		this.iconOpenedDrawable = openDrawable;
		invalidate();
	}
	
	/**
	 * Sets the passed drawable as the drawable to be used in the closed state.
	 *
	 * @param closeDrawable The closed state drawable
	 */
	public void setIconCloseDrawable(Drawable closeDrawable) {
		this.iconClosedDrawable = closeDrawable;
		invalidate();
	}
	
	/**
	 * Sets the passed drawable as the drawable to be used in the open state.
	 *
	 * @param openDrawable The open state drawable
	 */
	public void setIconOpenedDrawable(Drawable openDrawable) {
		this.iconOpenedDrawable = openDrawable;
		invalidate();
	}
	
	/**
	 * Sets the passed drawable as the drawable to be used in the closed state.
	 *
	 * @param closeDrawable The closed state drawable
	 */
	public void setIconClosedDrawable(Drawable closeDrawable) {
		this.iconClosedDrawable = closeDrawable;
		invalidate();
	}
	
	@Override
	public void setOnClickListener(OnClickListener listener) {
		onClickListener = listener;
	}
	
	@Override
	protected void onSizeChanged(int w, int h, int oldw, int oldh) {
		super.onSizeChanged(w, h, oldw, oldh);
		animatorSet.cancel();
		updateDimensions(w, h);
		yPosition = getTop();
		if (state == State.OPENED) {
			button[LEFT] = 0;
			button[RIGHT] = w;
			button[TOP] = 0;
			button[BOTTOM] = h;
			button[RADIUS] = 0;
		}
	}
	
	@Override
	protected void onDraw(Canvas canvas) {
		if (button == null) {
			invalidate();
			return;
		}
		boolean applyScale = (state == State.CLOSED && buttonPressScale != 1f);
		if (applyScale) {
			float cx = (button[LEFT] + button[RIGHT]) * 0.5f;
			float cy = (button[TOP] + button[BOTTOM]) * 0.5f;
			canvas.save();
			canvas.scale(buttonPressScale, buttonPressScale, cx, cy);
		}
		Path rounded = createRoundedRectPath(button[LEFT], button[TOP], button[RIGHT], button[BOTTOM],
				button[RADIUS], button[RADIUS], false);
		canvas.drawPath(rounded, paint);
		if (buttonPressed) {
			if (state == State.CLOSED) {
				canvas.drawPath(rounded, pressOverlayPaint);
			} else {
				float cx = (buttonLeftInitial + buttonRightInitial) * 0.5f;
				float cy = height * 0.5f;
				canvas.drawCircle(cx, cy, buttonSize * 0.44f, pressOverlayPaint);
			}
		}
		if (state == State.CLOSED) {
			iconClosedDrawable.draw(canvas);
		} else {
			iconOpenedDrawable.draw(canvas);
		}
		if (applyScale) {
			canvas.restore();
		}
	}
	
	private void updateDimensions(float w, float h) {
		int ratio;
		width = w;
		height = h;
		
		button[RADIUS] = buttonSize;
		setButtonPosition(width);
		if (iconClosedDrawable instanceof Animatable) {
			ratio = 3;
		} else {
			ratio = 5;
		}
		float iconLeft = button[LEFT] + buttonSize / ratio;
		float iconTop = (height - buttonSize) / 2 + buttonSize / ratio;
		
		float iconRight = button[RIGHT] - buttonSize / ratio;
		float iconBottom = (height + buttonSize) / 2 - buttonSize / ratio;
		iconOpenedDrawable
				.setBounds((int) iconLeft, (int) iconTop, (int) iconRight, (int) iconBottom);
		iconClosedDrawable
				.setBounds((int) iconLeft, (int) iconTop, (int) iconRight, (int) iconBottom);
	}
	
	private void setButtonPosition(float width) {
		if (buttonPosition == BUTTON_POSITION_CENTER) {
			button[LEFT] = ((width / 2) - (buttonSize / 2));
		} else if (buttonPosition == BUTTON_POSITION_LEFT) {
			button[LEFT] = 0;
		} else {
			button[LEFT] = width - buttonSize;
		}
		int padding = buttonMarginLeft - buttonMarginRight;
		button[LEFT] += padding;
		button[RIGHT] = button[LEFT] + buttonSize;
		button[TOP] = (height - buttonSize) / 2;
		button[BOTTOM] = (height + buttonSize) / 2;
		buttonLeftInitial = button[LEFT];
		buttonRightInitial = button[RIGHT];
	}
	
	private void showIcons(final boolean show) {
		for (int i = 0; i < getChildCount(); i++) {
			final View view = getChildAt(i);
			int translation =
					menuAnchor == MENU_ANCHOR_BOTTOM ? view.getHeight() : -view.getHeight();
			view.setTranslationY(show ? translation : 0f);
			view.setScaleX(show ? 0f : 1f);
			view.setScaleY(show ? 0f : 1f);
			view.setVisibility(VISIBLE);
			view.setAlpha(show ? 0f : 1f);
			view.animate()
					.scaleX(show ? 1f : 0f)
					.scaleY(show ? 1f : 0f)
					.translationY(0f)
					.alpha(show ? 1f : 0f)
					.setInterpolator(DECELERATE_INTERPOLATOR)
					.setDuration(show ? animationDuration / 2 : animationDuration / 3)
					.setStartDelay(show ? animationDuration / 3 : 0)
					.setListener(new AnimatorListenerAdapter() {
						@Override
						public void onAnimationEnd(Animator animation) {
							super.onAnimationEnd(animation);
							view.setVisibility(show ? VISIBLE : GONE);
						}
					})
					.start();
		}
	}
	
	private Path createRoundedRectPath(float left, float top, float right, float bottom, float rx,
	                                   float ry, boolean conformToOriginalPost) {
		path.reset();
		if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
			return createRoundedRectPathApi21(path, left, top, right, bottom, rx, ry,
					conformToOriginalPost);
		} else {
			return createRoundedRectPathPreApi21(path, left, top, right, bottom, rx, ry,
					conformToOriginalPost);
		}
	}
	
	@TargetApi(Build.VERSION_CODES.LOLLIPOP)
	private Path createRoundedRectPathApi21(Path path, float left, float top, float right,
	                                        float bottom, float rx, float ry, boolean
			                                        conformToOriginalPost) {
		if (rx < 0) rx = 0;
		if (ry < 0) ry = 0;
		float width = right - left;
		float height = bottom - top;
		if (rx > width / 2) rx = width / 2;
		if (ry > height / 2) ry = height / 2;
		float widthMinusCorners = (width - (2 * rx));
		float heightMinusCorners = (height - (2 * ry));
		path.moveTo(right, top + ry);
		path.arcTo(right - 2 * rx, top, right, top + 2 * ry, 0, -90, false);
		path.rLineTo(-widthMinusCorners, 0);
		path.arcTo(left, top, left + 2 * rx, top + 2 * ry, 270, -90, false);
		path.rLineTo(0, heightMinusCorners);
		if (conformToOriginalPost) {
			path.rLineTo(0, ry);
			path.rLineTo(width, 0);
			path.rLineTo(0, -ry);
		} else {
			path.arcTo(left, bottom - 2 * ry, left + 2 * rx, bottom, 180, -90, false);
			path.rLineTo(widthMinusCorners, 0);
			path.arcTo(right - 2 * rx, bottom - 2 * ry, right, bottom, 90, -90, false);
		}
		path.rLineTo(0, -heightMinusCorners);
		path.close();
		return path;
	}
	
	private Path createRoundedRectPathPreApi21(Path path, float left, float top, float right,
	                                           float bottom, float rx, float ry, boolean
			                                           conformToOriginalPost) {
		if (rx < 0) rx = 0;
		if (ry < 0) ry = 0;
		float width = right - left;
		float height = bottom - top;
		if (rx > width / 2) rx = width / 2;
		if (ry > height / 2) ry = height / 2;
		float widthMinusCorners = (width - (2 * rx));
		float heightMinusCorners = (height - (2 * ry));
		path.moveTo(right, top + ry);
		path.rQuadTo(0, -ry, -rx, -ry);
		path.rLineTo(-widthMinusCorners, 0);
		path.rQuadTo(-rx, 0, -rx, ry);
		path.rLineTo(0, heightMinusCorners);
		if (conformToOriginalPost) {
			path.rLineTo(0, ry);
			path.rLineTo(width, 0);
			path.rLineTo(0, -ry);
		} else {
			path.rQuadTo(0, ry, rx, ry);
			path.rLineTo(widthMinusCorners, 0);
			path.rQuadTo(rx, 0, rx, -ry);
		}
		path.rLineTo(0, -heightMinusCorners);
		path.close();
		return path;
	}
	
	private boolean isPointInCenterButton(float x, float y) {
		return x >= buttonLeftInitial && x <= buttonRightInitial && y >= 0 && y <= height;
	}

	@Override
	public boolean onInterceptTouchEvent(MotionEvent event) {
		return isPointInCenterButton(event.getX(), event.getY());
	}
	
	@Override
	public boolean onTouchEvent(@NonNull MotionEvent event) {
		boolean inCenter = isPointInCenterButton(event.getX(), event.getY());
		if (state == State.CLOSED && !inCenter && !buttonPressed) {
			// Pass through touches outside the circular FAB so users can draw near the bottom edge.
			return false;
		}
		switch (event.getActionMasked()) {
			case MotionEvent.ACTION_DOWN:
				if (inCenter) {
					animateButtonPress(true);
					return true;
				}
				return state == State.OPENED;
			case MotionEvent.ACTION_MOVE:
				if (buttonPressed && !inCenter) {
					animateButtonPress(false);
				}
				return true;
			case MotionEvent.ACTION_UP:
				boolean wasPressed = buttonPressed;
				animateButtonPress(false);
				if (inCenter && wasPressed) {
					performHapticFeedback(
							HapticFeedbackConstants.VIRTUAL_KEY,
							HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
					);
					playSoundEffect(SoundEffectConstants.CLICK);
					if (onClickListener != null) {
						onClickListener.onClick(this);
					}
				}
				return true;
			case MotionEvent.ACTION_CANCEL:
				animateButtonPress(false);
				return true;
		}
		return state == State.OPENED;
	}
	
	@Override
	protected void onDetachedFromWindow() {
		onDestroy();
		super.onDetachedFromWindow();
	}
	
	private void onDestroy() {
		// Floating canvases detach temporarily. Keep the reusable view's fields,
		// and stop every callback before the window leaves the screen.
		animatorSet.cancel();
		if (pressScaleAnimator != null) pressScaleAnimator.cancel();
		buttonPressed = false;
		buttonPressScale = 1f;
		animate().cancel();
		if (iconOpenedDrawable instanceof Animatable) ((Animatable) iconOpenedDrawable).stop();
		if (iconClosedDrawable instanceof Animatable) ((Animatable) iconClosedDrawable).stop();
		state = State.CLOSED;
		updateDimensions(width, height);
		setY(yPosition);
		for (int i = 0; i < getChildCount(); i++) {
			View child = getChildAt(i);
			child.animate().setListener(null);
			child.animate().cancel();
			child.setTranslationY(0f);
			child.setScaleX(1f);
			child.setScaleY(1f);
			child.setAlpha(1f);
			child.setVisibility(GONE);
		}
	}
	
	private enum State {
		OPENED,
		CLOSED
	}
}
