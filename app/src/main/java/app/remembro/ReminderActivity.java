package app.remembro;

import android.Manifest;
import android.app.DatePickerDialog;
import android.app.TimePickerDialog;
import android.content.Intent;
import android.content.pm.PackageManager;

import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ListAdapter;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.OnBackPressedCallback;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.ArrayList;
import java.util.Calendar;

public final class ReminderActivity extends AppCompatActivity {
    private static final int NOTIFICATION_REQUEST = 1;
    private static final int MAX_LENGTH = 1000;

    private Reminders reminders;
    private AlertDialog dialog;
    private TextInputEditText input;
    private TextInputLayout inputLayout;
    private MaterialButton settingsButton;
    private TextView mainHeading;
    private FrameLayout mainMenuButton;
    private ImageView mainMenuIcon;
    private android.widget.LinearLayout screenRoot;
    private MaterialCardView mainCard;
    private OnBackPressedCallback backCallback;
    private boolean viewingReminderList;
    private boolean returnToReminders;
    private boolean transitioning;
    private boolean closing;
    private String reminderId;
    private boolean permissionRequested;
    private View lastDragTarget;
    private boolean lastDragAfter;
    private final java.util.IdentityHashMap<View, android.animation.ValueAnimator>
            rowSpringAnimations = new java.util.IdentityHashMap<>();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        reminders = new Reminders(this);
        reminders.restore();
        boolean editing = Reminders.EDIT.equals(getIntent().getAction());
        reminderId = editing ? Reminders.idFrom(getIntent()) : null;
        String existing = reminderId == null ? null : reminders.get(reminderId);
        if (editing && existing == null) {
            finish();
            return;
        }

        permissionRequested = state != null && state.getBoolean("permissionRequested");
        returnToReminders = state != null && state.getBoolean("returnToReminders");
        int surface = themeColor(com.google.android.material.R.attr.colorSurface);
        int onSurface = themeColor(com.google.android.material.R.attr.colorOnSurface);
        int primary = themeColor(androidx.appcompat.R.attr.colorPrimary);
        int onPrimary = themeColor(com.google.android.material.R.attr.colorOnPrimary);
        screenRoot = new android.widget.LinearLayout(this);
        screenRoot.setGravity(android.view.Gravity.CENTER);
        screenRoot.setBackgroundColor(android.graphics.Color.TRANSPARENT);
        screenRoot.setOnClickListener(ignored -> finish());
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(screenRoot,
                (view, insets) -> {
                    int imeHeight = insets.getInsets(
                            androidx.core.view.WindowInsetsCompat.Type.ime()).bottom;
                    view.setTranslationY(-imeHeight / 2f);
                    return insets;
                });
        int outer = dp(16);
        screenRoot.setPadding(outer, outer, outer, outer);

        mainCard = new MaterialCardView(this);
        mainCard.setRadius(dp(18));
        mainCard.setCardElevation(0);
        mainCard.setCardBackgroundColor(surface);
        mainCard.setStrokeWidth(0);
        mainCard.setRippleColor(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.TRANSPARENT));
        mainCard.setClickable(true);
        mainCard.setOnClickListener(ignored -> { });
        android.widget.LinearLayout content = new android.widget.LinearLayout(this);
        content.setOrientation(android.widget.LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(24), dp(20), dp(24));
        mainCard.addView(content);

        android.widget.LinearLayout headingRow = new android.widget.LinearLayout(this);
        headingRow.setGravity(android.view.Gravity.TOP);
        mainHeading = new TextView(this);
        mainHeading.setText(editing ? R.string.edit_title : R.string.new_title);
        mainHeading.setTextColor(onSurface);
        mainHeading.setTextSize(24);
        mainHeading.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        android.widget.LinearLayout.LayoutParams headingParams =
                new android.widget.LinearLayout.LayoutParams(0, -2, 1);
        headingRow.addView(mainHeading, headingParams);

        mainMenuButton = new FrameLayout(this);
        mainMenuButton.setContentDescription(getString(R.string.reminders));
        mainMenuButton.setClickable(true);
        mainMenuButton.setFocusable(true);
        mainMenuButton.setOnClickListener(ignored -> showReminderList());
        MaterialCardView listCircle = new MaterialCardView(this);
        listCircle.setRadius(dp(16));
        listCircle.setCardElevation(0);
        listCircle.setCardBackgroundColor(surface);
        listCircle.setStrokeWidth(0);
        mainMenuIcon = new ImageView(this);
        mainMenuIcon.setImageResource(R.drawable.ic_list);
        mainMenuIcon.setColorFilter(onSurface);
        listCircle.addView(mainMenuIcon, new FrameLayout.LayoutParams(dp(24), dp(24),
                android.view.Gravity.CENTER));
        mainMenuButton.addView(listCircle, new FrameLayout.LayoutParams(-1, -1));
        android.widget.LinearLayout.LayoutParams mainMenuParams =
                new android.widget.LinearLayout.LayoutParams(dp(48), dp(48));
        mainMenuParams.gravity = android.view.Gravity.TOP | android.view.Gravity.END;
        headingRow.addView(mainMenuButton, mainMenuParams);
        content.addView(headingRow);

        android.widget.LinearLayout.LayoutParams fieldParams =
                new android.widget.LinearLayout.LayoutParams(-1, -2);
        fieldParams.topMargin = dp(24);
        inputLayout = new TextInputLayout(this);
        inputLayout.setHintEnabled(false);
        inputLayout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_FILLED);
        inputLayout.setBoxBackgroundColor(themeColor(
                com.google.android.material.R.attr.colorSurfaceContainerHighest));
        inputLayout.setBoxCornerRadii(dp(28), dp(28), dp(28), dp(28));
        inputLayout.setBoxStrokeWidth(0);
        inputLayout.setBoxStrokeWidthFocused(0);
        inputLayout.setHint(getString(R.string.hint));
        input = new TextInputEditText(inputLayout.getContext());
        input.setHint(R.string.hint);
        input.setTextColor(onSurface);
        input.setHintTextColor((onSurface & 0x00ffffff) | 0x99000000);
        input.setTextSize(16);
        input.setPadding(dp(16), dp(12), dp(16), dp(12));
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        input.setSingleLine(true);
        input.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        input.setOnEditorActionListener((view, actionId, event) -> {
            if (actionId == android.view.inputmethod.EditorInfo.IME_ACTION_DONE
                    || (event != null
                    && event.getKeyCode() == android.view.KeyEvent.KEYCODE_ENTER
                    && event.getAction() == android.view.KeyEvent.ACTION_UP)) {
                save();
                return true;
            }
            return false;
        });
        input.setFilters(new InputFilter[] { new InputFilter.LengthFilter(MAX_LENGTH) });
        input.setText(state == null ? existing : state.getString("draft"));
        input.setSelection(input.length());
        inputLayout.addView(input);
        content.addView(inputLayout, fieldParams);

        android.widget.LinearLayout actions = new android.widget.LinearLayout(this);
        actions.setGravity(android.view.Gravity.END | android.view.Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams actionParams =
                new android.widget.LinearLayout.LayoutParams(-1, -2);
        actionParams.topMargin = dp(20);
        MaterialButton snoozeButton = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        snoozeButton.setText(R.string.snooze);
        snoozeButton.setTextSize(14);
        snoozeButton.setTextColor(onSurface);
        snoozeButton.setIconResource(R.drawable.ic_snooze);
        snoozeButton.setIconTint(android.content.res.ColorStateList.valueOf(onSurface));
        snoozeButton.setStrokeWidth(0);
        snoozeButton.setRippleColor(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.TRANSPARENT));
        snoozeButton.setCornerRadius(dp(16));
        snoozeButton.setOnClickListener(ignored -> showSnoozeMenu());
        actions.addView(snoozeButton);
        MaterialButton saveButton = new MaterialButton(this);
        saveButton.setText(R.string.save);
        saveButton.setTextSize(14);
        saveButton.setIconResource(R.drawable.ic_check);
        saveButton.setIconTint(android.content.res.ColorStateList.valueOf(onPrimary));
        saveButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(primary));
        saveButton.setTextColor(onPrimary);
        saveButton.setRippleColor(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.TRANSPARENT));
        saveButton.setCornerRadius(dp(24));
        saveButton.setOnClickListener(ignored -> save());
        android.widget.LinearLayout.LayoutParams saveParams =
                new android.widget.LinearLayout.LayoutParams(-2, -2);
        saveParams.leftMargin = dp(16);
        actions.addView(saveButton, saveParams);
        content.addView(actions, actionParams);

        settingsButton = new MaterialButton(this);
        settingsButton.setText(R.string.settings);
        settingsButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.TRANSPARENT));
        settingsButton.setTextColor(onSurface);
        settingsButton.setRippleColor(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.TRANSPARENT));
        settingsButton.setVisibility(View.GONE);
        settingsButton.setOnClickListener(ignored -> openSettings());
        content.addView(settingsButton);
        screenRoot.addView(mainCard, new android.widget.LinearLayout.LayoutParams(-1, -2));
        setContentView(screenRoot);
        backCallback = new OnBackPressedCallback(viewingReminderList || returnToReminders) {
            @Override
            public void handleOnBackPressed() {
                if (viewingReminderList) {
                    showMainScreen();
                } else {
                    backToReminderList();
                }
            }
        };
        getOnBackPressedDispatcher().addCallback(this, backCallback);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        input.requestFocus();
        input.post(() -> {
            android.view.inputmethod.InputMethodManager keyboard =
                    (android.view.inputmethod.InputMethodManager)
                            getSystemService(INPUT_METHOD_SERVICE);
            if (keyboard != null) {
                keyboard.showSoftInput(input,
                        android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
            }
        });
        if (state != null && state.getBoolean("showSettings")) {
            showSettings();
        }
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private int themeColor(int attribute) {
        android.util.TypedValue value = new android.util.TypedValue();
        getTheme().resolveAttribute(attribute, value, true);
        return value.resourceId != 0 ? getColor(value.resourceId) : value.data;
    }

    private void showReminderList() {
        showReminderList(true);
    }

    private void showReminderList(boolean forward) {
        java.util.Map<String, ?> stored = getSharedPreferences("reminders", MODE_PRIVATE).getAll();
        android.view.inputmethod.InputMethodManager keyboard =
                (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(input.getWindowToken(), 0);
        viewingReminderList = true;
        updateBackCallback();

        int surface = themeColor(com.google.android.material.R.attr.colorSurface);
        int itemFill = themeColor(
                com.google.android.material.R.attr.colorSurfaceContainerHighest);
        int onSurface = themeColor(com.google.android.material.R.attr.colorOnSurface);
        MaterialCardView page = new MaterialCardView(this);
        page.setRadius(dp(18));
        page.setCardElevation(0);
        page.setCardBackgroundColor(surface);
        page.setStrokeWidth(0);
        page.setRippleColor(android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
        page.setClickable(true);
        page.setOnClickListener(ignored -> { });
        android.widget.LinearLayout pageContent = new android.widget.LinearLayout(this);
        pageContent.setOrientation(android.widget.LinearLayout.VERTICAL);
        pageContent.setPadding(dp(20), dp(24), dp(20), dp(24));
        page.addView(pageContent);

        android.widget.LinearLayout header = new android.widget.LinearLayout(this);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(R.string.reminders);
        title.setTextColor(onSurface);
        title.setTextSize(24);
        title.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        header.addView(title, new android.widget.LinearLayout.LayoutParams(0, -2, 1));
        header.addView(makeIconButton(R.drawable.ic_arrow_back, getString(R.string.back),
                this::showMainScreen, surface, onSurface),
                new android.widget.LinearLayout.LayoutParams(dp(48), dp(48)));
        pageContent.addView(header);

        android.widget.ScrollView scroll = new android.widget.ScrollView(this) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int maxHeight = getResources().getDisplayMetrics().heightPixels * 2 / 3;
                int boundedHeight = View.MeasureSpec.makeMeasureSpec(maxHeight,
                        View.MeasureSpec.AT_MOST);
                super.onMeasure(widthMeasureSpec, boundedHeight);
            }
        };
        android.widget.LinearLayout.LayoutParams scrollParams =
                new android.widget.LinearLayout.LayoutParams(-1, -2);
        scrollParams.topMargin = dp(20);
        pageContent.addView(scroll, scrollParams);
        android.widget.LinearLayout rows = new android.widget.LinearLayout(this);
        rows.setOrientation(android.widget.LinearLayout.VERTICAL);
        scroll.addView(rows);
        ArrayList<View> rowOrder = new ArrayList<>();

        int count = 0;
        for (String id : reminders.orderedIds()) {
            Object storedValue = stored.get(id);
            if (!(storedValue instanceof String)) continue;
            count++;
            String text = (String) storedValue;
            MaterialCardView row = new MaterialCardView(this);
            row.setRadius(dp(16));
            row.setCardElevation(0);
            row.setCardBackgroundColor(itemFill);
            row.setStrokeWidth(0);
            row.setTag(id);
            android.widget.LinearLayout.LayoutParams rowParams =
                    new android.widget.LinearLayout.LayoutParams(-1, -2);
            rowParams.bottomMargin = dp(12);
            rows.addView(row, rowParams);
            rowOrder.add(row);

            android.widget.LinearLayout rowContent = new android.widget.LinearLayout(this);
            rowContent.setGravity(android.view.Gravity.CENTER_VERTICAL);
            rowContent.setPadding(dp(16), dp(12), dp(12), dp(12));
            row.addView(rowContent);
            android.widget.LinearLayout textColumn = new android.widget.LinearLayout(this);
            textColumn.setOrientation(android.widget.LinearLayout.VERTICAL);
            rowContent.addView(textColumn, new android.widget.LinearLayout.LayoutParams(0, -2, 1));
            TextView reminderText = new TextView(this);
            reminderText.setText(text);
            reminderText.setTextColor(onSurface);
            reminderText.setTextSize(16);
            textColumn.addView(reminderText);

            long snoozedUntil = getSharedPreferences("reminders", MODE_PRIVATE)
                    .getLong("snoozedUntil:" + id, 0);
            if (snoozedUntil > System.currentTimeMillis()) {
                TextView snoozed = new TextView(this);
                snoozed.setText(android.text.format.DateFormat.getTimeFormat(this)
                        .format(new java.util.Date(snoozedUntil)));
                snoozed.setTextColor(onSurface);
                snoozed.setTextSize(14);
                android.graphics.drawable.Drawable snoozeIcon =
                        androidx.appcompat.content.res.AppCompatResources.getDrawable(
                                this, R.drawable.ic_snooze);
                if (snoozeIcon != null) {
                    snoozeIcon = snoozeIcon.mutate();
                    snoozeIcon.setTint(onSurface);
                    int iconSize = dp(18);
                    snoozeIcon.setBounds(0, 0, iconSize, iconSize);
                }
                snoozed.setCompoundDrawables(snoozeIcon, null, null, null);
                snoozed.setCompoundDrawablePadding(dp(8));
                android.widget.LinearLayout.LayoutParams snoozedParams =
                        new android.widget.LinearLayout.LayoutParams(-2, -2);
                snoozedParams.topMargin = dp(8);
                textColumn.addView(snoozed, snoozedParams);
            }

            android.widget.LinearLayout actions = new android.widget.LinearLayout(this);
            actions.setGravity(android.view.Gravity.CENTER_VERTICAL);
            android.widget.LinearLayout.LayoutParams actionsParams =
                    new android.widget.LinearLayout.LayoutParams(-2, -2);
            actionsParams.leftMargin = dp(12);
            rowContent.addView(actions, actionsParams);
            actions.addView(makeIconButton(R.drawable.ic_edit, getString(R.string.edit), () -> {
                showEditReminder(id, text);
            }, surface, onSurface),
                    new android.widget.LinearLayout.LayoutParams(dp(40), dp(40)));
            android.widget.LinearLayout.LayoutParams deleteParams =
                    new android.widget.LinearLayout.LayoutParams(dp(40), dp(40));
            deleteParams.leftMargin = dp(8);
            actions.addView(makeIconButton(R.drawable.ic_delete, getString(R.string.delete), () -> {
                if (reminders.done(id)) showReminderList();
                else Toast.makeText(this, R.string.done_error, Toast.LENGTH_SHORT).show();
            }, surface, onSurface), deleteParams);

            row.setOnLongClickListener(ignored -> {
                row.performHapticFeedback(android.view.HapticFeedbackConstants.LONG_PRESS);
                android.content.ClipData dragData =
                        android.content.ClipData.newPlainText("reminder", id);
                View.DragShadowBuilder dragShadow = new View.DragShadowBuilder(row) {
                    @Override
                    public void onDrawShadow(android.graphics.Canvas canvas) {
                        int layer = canvas.saveLayerAlpha(0, 0, getView().getWidth(),
                                getView().getHeight(), 180);
                        getView().draw(canvas);
                        canvas.restoreToCount(layer);
                    }
                };
                boolean started = row.startDragAndDrop(
                        dragData, dragShadow, row, 0);
                if (started) {
                    animateReminderSpring(row, dp(2));
                    Toast.makeText(this, R.string.reorder_hint, Toast.LENGTH_SHORT).show();
                    return true;
                }
                return false;
            });
            row.setOnDragListener((target, event) -> {
                if (event.getAction() == android.view.DragEvent.ACTION_DRAG_ENDED) {
                    lastDragTarget = null;
                    return true;
                }
                View dragged = (View) event.getLocalState();
                if (dragged == null) return false;
                if (event.getAction() == android.view.DragEvent.ACTION_DRAG_STARTED) {
                    lastDragTarget = null;
                    return true;
                }
                if (event.getAction() == android.view.DragEvent.ACTION_DRAG_ENTERED
                        || event.getAction() == android.view.DragEvent.ACTION_DRAG_LOCATION) {
                    boolean after = event.getY() >= target.getHeight() / 2f;
                    if (target == lastDragTarget && after == lastDragAfter) return true;
                    lastDragTarget = target;
                    lastDragAfter = after;
                    int from = rowOrder.indexOf(dragged);
                    int targetIndex = rowOrder.indexOf(target);
                    if (from >= 0 && targetIndex >= 0 && dragged != target) {
                        int insertAt = targetIndex + (after ? 1 : 0);
                        if (from < insertAt) insertAt--;
                        insertAt = Math.max(0, Math.min(insertAt, rowOrder.size() - 1));
                        if (from != insertAt) {
                            moveReminderRow(rowOrder, dragged, insertAt);
                        }
                    }
                    return true;
                }
                if (event.getAction() == android.view.DragEvent.ACTION_DROP) {
                    lastDragTarget = null;
                    ArrayList<String> order = new ArrayList<>();
                    for (View orderedRow : rowOrder) {
                        Object tag = orderedRow.getTag();
                        if (tag instanceof String) order.add((String) tag);
                    }
                    reminders.setOrder(order);
                    return true;
                }
                return true;
            });
        }
        if (count == 0) {
            TextView empty = new TextView(this);
            empty.setText(R.string.no_reminders);
            empty.setTextColor(onSurface);
            empty.setTextSize(16);
            empty.setPadding(dp(16), dp(16), dp(16), dp(16));
            rows.addView(empty);
        }
        transitionTo(page, forward);
    }

    private void moveReminderRow(ArrayList<View> rowOrder, View dragged, int insertAt) {
        int from = rowOrder.indexOf(dragged);
        if (from < 0 || from == insertAt) return;
        rowOrder.remove(from);
        rowOrder.add(insertAt, dragged);
        int targetTop = 0;
        for (int slot = 0; slot < rowOrder.size(); slot++) {
            View row = rowOrder.get(slot);
            animateReminderSpringTo(row, targetTop - row.getTop());
            android.widget.LinearLayout.LayoutParams params =
                    (android.widget.LinearLayout.LayoutParams) row.getLayoutParams();
            targetTop += row.getHeight() + params.topMargin + params.bottomMargin;
        }
    }

    private void animateReminderSpring(View row, float startOffset) {
        animateReminderSpringTo(row, row.getTranslationY() - startOffset);
    }

    private void animateReminderSpringTo(View row, float targetTranslation) {
        cancelReminderSpring(row);
        float startOffset = row.getTranslationY() - targetTranslation;
        if (Math.abs(startOffset) < dp(1) / 2f) {
            row.setTranslationY(targetTranslation);
            return;
        }
        final float dampingRatio = 0.92f;
        final float naturalFrequency = 18f;
        final float dampedFrequency = (float) (naturalFrequency
                * Math.sqrt(1f - dampingRatio * dampingRatio));
        android.animation.ValueAnimator spring = android.animation.ValueAnimator.ofFloat(0f, 1f);
        spring.setDuration(420);
        spring.addUpdateListener(animator -> {
            float seconds = (float) animator.getAnimatedFraction() * 0.42f;
            float decay = (float) Math.exp(-dampingRatio * naturalFrequency * seconds);
            float oscillation = (float) (Math.cos(dampedFrequency * seconds)
                    + (dampingRatio * naturalFrequency / dampedFrequency)
                    * Math.sin(dampedFrequency * seconds));
            row.setTranslationY(targetTranslation + startOffset * decay * oscillation);
        });
        spring.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (rowSpringAnimations.get(row) == spring) {
                    row.setTranslationY(targetTranslation);
                    rowSpringAnimations.remove(row);
                }
            }
        });
        rowSpringAnimations.put(row, spring);
        spring.start();
    }

    private void cancelReminderSpring(View row) {
        android.animation.ValueAnimator spring = rowSpringAnimations.remove(row);
        if (spring != null) spring.cancel();
    }

    private FrameLayout makeIconButton(int iconId, String description, Runnable action,
            int surface, int onSurface) {
        FrameLayout button = new FrameLayout(this);
        button.setContentDescription(description);
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(ignored -> action.run());
        MaterialCardView circle = new MaterialCardView(this);
        circle.setRadius(dp(20));
        circle.setCardElevation(0);
        circle.setCardBackgroundColor(surface);
        circle.setStrokeWidth(0);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconId);
        icon.setColorFilter(onSurface);
        circle.addView(icon, new FrameLayout.LayoutParams(dp(24), dp(24),
                android.view.Gravity.CENTER));
        button.addView(circle, new FrameLayout.LayoutParams(-1, -1));
        return button;
    }

    private void showMainScreen() {
        viewingReminderList = false;
        updateBackCallback();
        mainHeading.setText(R.string.new_title);
        mainMenuIcon.setImageResource(R.drawable.ic_list);
        mainMenuButton.setContentDescription(getString(R.string.reminders));
        mainMenuButton.setOnClickListener(ignored -> showReminderList());
        transitionTo(mainCard, false);
    }

    private void showEditReminder(String id, String text) {
        reminderId = id;
        returnToReminders = true;
        viewingReminderList = false;
        updateBackCallback();
        input.setText(text);
        input.setSelection(input.length());
        mainHeading.setText(R.string.edit_title);
        mainMenuIcon.setImageResource(R.drawable.ic_arrow_back);
        mainMenuButton.setContentDescription(getString(R.string.back));
        mainMenuButton.setOnClickListener(ignored -> backToReminderList());
        transitionTo(mainCard, true);
        screenRoot.postDelayed(() -> {
            input.requestFocus();
            android.view.inputmethod.InputMethodManager ime =
                    (android.view.inputmethod.InputMethodManager)
                            getSystemService(INPUT_METHOD_SERVICE);
            if (ime != null) ime.showSoftInput(input,
                    android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        }, 240);
    }

    private void transitionTo(View next, boolean forward) {
        if (transitioning) return;
        View current = screenRoot.getChildAt(0);
        if (current == null || current == next) return;
        transitioning = true;
        current.animate().cancel();
        current.animate()
                .alpha(0f)
                .translationX(forward ? -dp(12) : dp(12))
                .setDuration(90)
                .withEndAction(() -> {
                    screenRoot.removeAllViews();
                    next.setAlpha(0f);
                    next.setTranslationX(forward ? dp(12) : -dp(12));
                    screenRoot.addView(next,
                            new android.widget.LinearLayout.LayoutParams(-1, -2));
                    next.animate()
                            .alpha(1f)
                            .translationX(0f)
                            .setDuration(140)
                            .withEndAction(() -> transitioning = false)
                            .start();
                })
                .start();
    }

    private void returnAfterConfirmation() {
        if (returnToReminders) {
            returnToReminders = false;
            showReminderList(false);
        } else {
            finish();
        }
    }

    @Override
    public void finish() {
        if (screenRoot == null || closing || isFinishing()) {
            super.finish();
            return;
        }
        closing = true;
        View visiblePage = screenRoot.getChildAt(0);
        if (visiblePage != null) {
            visiblePage.animate().cancel();
            visiblePage.animate().alpha(0f).setDuration(180).start();
        }
        float currentDim = getWindow().getAttributes().dimAmount;
        android.animation.ValueAnimator fadeOut =
                android.animation.ValueAnimator.ofFloat(currentDim, 0f);
        fadeOut.setDuration(180);
        fadeOut.addUpdateListener(animation -> {
            WindowManager.LayoutParams params = getWindow().getAttributes();
            params.dimAmount = (Float) animation.getAnimatedValue();
            getWindow().setAttributes(params);
        });
        fadeOut.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                ReminderActivity.super.finish();
            }
        });
        fadeOut.start();
    }

    private void backToReminderList() {
        returnToReminders = false;
        updateBackCallback();
        showReminderList(false);
    }

    private void updateBackCallback() {
        if (backCallback != null) {
            backCallback.setEnabled(viewingReminderList || returnToReminders);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (settingsButton != null && settingsButton.getVisibility() == View.VISIBLE
                && reminders.canNotify()) {
            inputLayout.setError(null);
            settingsButton.setVisibility(View.GONE);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (input != null) {
            state.putString("draft", input.getText().toString());
            state.putBoolean("permissionRequested", permissionRequested);
            state.putBoolean("returnToReminders", returnToReminders);
            state.putBoolean("showSettings", settingsButton.getVisibility() == View.VISIBLE);
        }
    }

    @Override
    protected void onDestroy() {
        if (dialog != null) dialog.dismiss();
        super.onDestroy();
    }

    private void save() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) {
            inputLayout.setError(getString(R.string.empty));
            return;
        }
        if (!reminders.canNotify()) {
            if (Build.VERSION.SDK_INT >= 33 && !permissionRequested
                    && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                       != PackageManager.PERMISSION_GRANTED) {
                permissionRequested = true;
                requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS },
                        NOTIFICATION_REQUEST);
            } else {
                showSettings();
            }
            return;
        }
        if (reminderId != null && reminders.get(reminderId) == null) {
            finish();
        } else if (reminders.save(reminderId, text)) {
            returnAfterConfirmation();
        } else {
            Toast.makeText(this, R.string.save_error, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == NOTIFICATION_REQUEST) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                reminders.restore();
                save();
            } else {
                showSettings();
            }
        }
    }

    private void showSettings() {
        inputLayout.setError(getString(R.string.disabled));
        settingsButton.setVisibility(View.VISIBLE);
    }

    private void openSettings() {
        startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
    }

    private void showSnoozeMenu() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) {
            inputLayout.setError(getString(R.string.empty));
            return;
        }
        if (!reminders.canNotify()) {
            showSettings();
            return;
        }
        Calendar now = Calendar.getInstance();
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Long> times = new ArrayList<>();
        // One hour from now, always offered.
        Calendar soon = (Calendar) now.clone();
        soon.add(Calendar.HOUR_OF_DAY, 1);
        labels.add(getString(R.string.for_an_hour, timeLabel(soon)));
        times.add(soon.getTimeInMillis());
        // Later today, only the slots that are still in the future.
        addSlot(labels, times, now, 13, R.string.afternoon);
        addSlot(labels, times, now, 17, R.string.evening);
        addSlot(labels, times, now, 20, R.string.night);
        // Tomorrow morning.
        Calendar tomorrow = (Calendar) now.clone();
        tomorrow.add(Calendar.DAY_OF_YEAR, 1);
        tomorrow.set(Calendar.HOUR_OF_DAY, 9);
        tomorrow.set(Calendar.MINUTE, 0);
        tomorrow.set(Calendar.SECOND, 0);
        labels.add(getString(R.string.tomorrow_morning, timeLabel(tomorrow)));
        times.add(tomorrow.getTimeInMillis());
        // Tomorrow's later slots are useful when the current day's slots have passed.
        addTomorrowSlot(labels, times, tomorrow, 13, R.string.tomorrow_afternoon);
        addTomorrowSlot(labels, times, tomorrow, 17, R.string.tomorrow_evening);
        addTomorrowSlot(labels, times, tomorrow, 20, R.string.tomorrow_night);
        // Free choice, always last.
        labels.add(getString(R.string.pick_date_time));
        times.add(null);
        String[] options = labels.toArray(new String[0]);
        AlertDialog snoozeDialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.snooze_title)
                .setItems(options, (ignored, which) -> {
                    Long at = times.get(which);
                    if (at == null) {
                        pickDateTime();
                    } else {
                        snoozeAt(at);
                    }
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
        int dialogSurface = themeColor(com.google.android.material.R.attr.colorSurface);
        int dialogText = themeColor(com.google.android.material.R.attr.colorOnSurface);
        android.graphics.drawable.GradientDrawable dialogBackground =
                new android.graphics.drawable.GradientDrawable();
        dialogBackground.setColor(dialogSurface);
        dialogBackground.setCornerRadius(dp(18));
        if (snoozeDialog.getWindow() != null) {
            snoozeDialog.getWindow().setBackgroundDrawable(dialogBackground);
        }
        TextView title = snoozeDialog.findViewById(com.google.android.material.R.id.alertTitle);
        ListView list = snoozeDialog.findViewById(androidx.appcompat.R.id.select_dialog_listview);
        if (list != null && title != null && list.getAdapter() != null) {
            title.setTextColor(dialogText);
            title.setTextSize(24);
            title.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
            title.setPadding(0, 0, dp(24), 0);
            list.setDivider(null);
            list.setPadding(0, 0, 0, dp(8));
            final ListAdapter inner = list.getAdapter();
            list.setAdapter(new ArrayAdapter<CharSequence>(this,
                    androidx.appcompat.R.layout.select_dialog_item_material) {
                @Override
                public int getCount() {
                    return inner.getCount();
                }
                @Override
                public CharSequence getItem(int position) {
                    return (CharSequence) inner.getItem(position);
                }
                @Override
                public View getView(int position, View convertView, ViewGroup parent) {
                    View view = super.getView(position, convertView, parent);
                    if (view instanceof TextView) {
                        TextView item = (TextView) view;
                        item.setTextColor(dialogText);
                        item.setTextSize(16);
                        item.setMinHeight(dp(52));
                        item.setPadding(dp(24), dp(12), dp(24), dp(12));
                    }
                    return view;
                }
            });
        }
        android.widget.Button cancel = snoozeDialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (cancel != null) {
            cancel.setTextColor(themeColor(androidx.appcompat.R.attr.colorPrimary));
            cancel.setTextSize(14);
            cancel.setTypeface(android.graphics.Typeface.create("sans-serif", android.graphics.Typeface.BOLD));
        }
    }

    private void addSlot(ArrayList<String> labels, ArrayList<Long> times,
            Calendar now, int hour, int label) {
        Calendar slot = (Calendar) now.clone();
        slot.set(Calendar.HOUR_OF_DAY, hour);
        slot.set(Calendar.MINUTE, 0);
        slot.set(Calendar.SECOND, 0);
        if (slot.getTimeInMillis() > now.getTimeInMillis()) {
            labels.add(getString(label, timeLabel(slot)));
            times.add(slot.getTimeInMillis());
        }
    }

    private void addTomorrowSlot(ArrayList<String> labels, ArrayList<Long> times,
            Calendar tomorrow, int hour, int label) {
        Calendar slot = (Calendar) tomorrow.clone();
        slot.set(Calendar.HOUR_OF_DAY, hour);
        slot.set(Calendar.MINUTE, 0);
        slot.set(Calendar.SECOND, 0);
        labels.add(getString(label, timeLabel(slot)));
        times.add(slot.getTimeInMillis());
    }

    private String timeLabel(Calendar calendar) {
        return android.text.format.DateFormat.getTimeFormat(this).format(calendar.getTime());
    }

    private void pickDateTime() {
        Calendar now = Calendar.getInstance();
        new DatePickerDialog(this, (view, year, month, day) ->
                new TimePickerDialog(this, (view2, hour, minute) -> {
                    Calendar target = Calendar.getInstance();
                    target.set(year, month, day, hour, minute, 0);
                    target.set(Calendar.MILLISECOND, 0);
                    snoozeAt(target.getTimeInMillis());
                }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE),
                android.text.format.DateFormat.is24HourFormat(this)).show(),
                now.get(Calendar.YEAR), now.get(Calendar.MONTH),
                now.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void snoozeAt(long whenMillis) {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) {
            inputLayout.setError(getString(R.string.empty));
            return;
        }
        if (reminders.snooze(reminderId, text, whenMillis)) {
            returnAfterConfirmation();
        } else {
            Toast.makeText(this, R.string.save_error, Toast.LENGTH_SHORT).show();
        }
    }
}
