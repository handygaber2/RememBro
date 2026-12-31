package app.remembro;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;

import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputFilter;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.widget.BaseAdapter;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.activity.OnBackPressedCallback;
import androidx.graphics.shapes.Morph;
import androidx.graphics.shapes.Shapes_androidKt;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.datepicker.MaterialDatePicker;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;

import java.util.ArrayList;
import java.util.Calendar;

public final class ReminderActivity extends AppCompatActivity {
    private static final int NOTIFICATION_REQUEST = 1;
    private static final int MAX_LENGTH = 1000;
    private static final android.view.animation.Interpolator EXPRESSIVE_DEFAULT_SPATIAL =
            new android.view.animation.PathInterpolator(0.38f, 1.21f, 0.22f, 1f);
    private static final android.view.animation.Interpolator EXPRESSIVE_DEFAULT_EFFECTS =
            new android.view.animation.PathInterpolator(0.34f, 0.80f, 0.34f, 1f);

    private Reminders reminders;
    private AlertDialog dialog;
    private TextInputEditText input;
    private TextInputLayout inputLayout;
    private MaterialButton settingsButton;
    private MaterialButton snoozeButton;
    private MaterialButton saveButton;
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
    private boolean saveAfterNotificationPermission;
    private long pendingSnoozeAt;
    private boolean saveConfirmationPending;
    private boolean snoozeDialogClosing;
    private View snoozeDimOverlay;
    private View activeDeleteConfirmationView;
    private Runnable activeDeleteCancellation;
    private boolean swallowOutsideDeleteTouch;
    private View lastDragTarget;
    private boolean lastDragAfter;
    private final java.util.IdentityHashMap<View, android.animation.ValueAnimator>
            rowSpringAnimations = new java.util.IdentityHashMap<>();
    private int reorderAnimationGeneration;

    @Override
    public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        if (event.getActionMasked() == android.view.MotionEvent.ACTION_DOWN
                && activeDeleteConfirmationView != null
                && activeDeleteCancellation != null) {
            android.graphics.Rect bounds = new android.graphics.Rect();
            boolean visible = activeDeleteConfirmationView.getGlobalVisibleRect(bounds);
            if (!visible || !bounds.contains((int) event.getRawX(), (int) event.getRawY())) {
                Runnable cancel = activeDeleteCancellation;
                activeDeleteConfirmationView = null;
                activeDeleteCancellation = null;
                cancel.run();
                swallowOutsideDeleteTouch = true;
            }
        }
        if (swallowOutsideDeleteTouch) {
            if (event.getActionMasked() == android.view.MotionEvent.ACTION_UP
                    || event.getActionMasked() == android.view.MotionEvent.ACTION_CANCEL) {
                swallowOutsideDeleteTouch = false;
            }
            return true;
        }
        return super.dispatchTouchEvent(event);
    }

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        reminders = new Reminders(this);
        reminders.restore();
        boolean openList = Reminders.OPEN_LIST.equals(getIntent().getAction());
        boolean editing = Reminders.EDIT.equals(getIntent().getAction());
        reminderId = editing ? Reminders.idFrom(getIntent()) : null;
        String existing = reminderId == null ? null : reminders.get(reminderId);
        if (editing && existing == null) {
            finish();
            return;
        }

        permissionRequested = state != null && state.getBoolean("permissionRequested");
        saveAfterNotificationPermission = state != null
                && state.getBoolean("saveAfterNotificationPermission");
        returnToReminders = state != null && state.getBoolean("returnToReminders");
        pendingSnoozeAt = state == null ? 0 : state.getLong("pendingSnoozeAt");
        int surface = themeColor(com.google.android.material.R.attr.colorSurfaceContainerLow);
        int onSurface = themeColor(com.google.android.material.R.attr.colorOnSurface);
        int primary = themeColor(com.google.android.material.R.attr.colorTertiary);
        int onPrimary = themeColor(com.google.android.material.R.attr.colorOnTertiary);
        int secondaryContainer = themeColor(
                com.google.android.material.R.attr.colorSecondaryContainer);
        int onSecondaryContainer = themeColor(
                com.google.android.material.R.attr.colorOnSecondaryContainer);
        int inputContainer = themeColor(
                com.google.android.material.R.attr.colorSurfaceContainerHighest);
        int onSurfaceVariant = themeColor(
                com.google.android.material.R.attr.colorOnSurfaceVariant);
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
        mainCard.setRadius(dp(32));
        mainCard.setCardElevation(0);
        mainCard.setCardBackgroundColor(surface);
        mainCard.setStrokeWidth(0);
        mainCard.setRippleColor(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.TRANSPARENT));
        mainCard.setClickable(true);
        mainCard.setOnClickListener(ignored -> { });
        android.widget.LinearLayout content = new android.widget.LinearLayout(this);
        content.setOrientation(android.widget.LinearLayout.VERTICAL);
        content.setPadding(dp(24), dp(24), dp(24), dp(24));
        mainCard.addView(content);

        android.widget.LinearLayout headingRow = new android.widget.LinearLayout(this);
        headingRow.setGravity(android.view.Gravity.TOP);
        mainHeading = new TextView(this);
        mainHeading.setText(editing ? R.string.edit_title : R.string.new_title);
        applyExpressiveHeadline(mainHeading,
                com.google.android.material.R.style.TextAppearance_Material3_HeadlineMedium_Emphasized);
        android.widget.LinearLayout.LayoutParams headingParams =
                new android.widget.LinearLayout.LayoutParams(0, -2, 1);
        headingRow.addView(mainHeading, headingParams);

        mainMenuButton = new FrameLayout(this);
        mainMenuButton.setContentDescription(getString(R.string.reminders));
        mainMenuButton.setClickable(true);
        mainMenuButton.setFocusable(true);
        mainMenuButton.setOnClickListener(ignored -> {
            if (editing) finish();
            else showReminderList();
        });
        MaterialCardView listCircle = new MaterialCardView(this);
        listCircle.setRadius(dp(12));
        listCircle.setCardElevation(0);
        listCircle.setCardBackgroundColor(secondaryContainer);
        listCircle.setStrokeWidth(0);
        mainMenuIcon = new ImageView(this);
        mainMenuIcon.setImageResource(editing ? R.drawable.ic_arrow_back : R.drawable.ic_list);
        if (editing) {
            mainMenuButton.setContentDescription(getString(R.string.back));
        }
        mainMenuIcon.setColorFilter(onSecondaryContainer);
        listCircle.addView(mainMenuIcon, new FrameLayout.LayoutParams(dp(24), dp(24),
                android.view.Gravity.CENTER));
        mainMenuButton.addView(listCircle, new FrameLayout.LayoutParams(-1, -1));
        android.widget.LinearLayout.LayoutParams mainMenuParams =
                new android.widget.LinearLayout.LayoutParams(dp(48), dp(48));
        mainMenuParams.gravity = android.view.Gravity.TOP | android.view.Gravity.END;
        mainMenuParams.leftMargin = dp(12);
        headingRow.addView(mainMenuButton, mainMenuParams);
        content.addView(headingRow);

        android.widget.LinearLayout.LayoutParams fieldParams =
                new android.widget.LinearLayout.LayoutParams(-1, -2);
        fieldParams.topMargin = dp(28);
        inputLayout = new TextInputLayout(this);
        inputLayout.setHintEnabled(false);
        inputLayout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_FILLED);
        inputLayout.setBoxBackgroundColor(inputContainer);
        inputLayout.setBoxCornerRadii(dp(28), dp(28), dp(28), dp(28));
        inputLayout.setBoxStrokeWidth(0);
        inputLayout.setBoxStrokeWidthFocused(0);
        inputLayout.setHint(getString(R.string.hint));
        input = new TextInputEditText(inputLayout.getContext());
        input.setHint(R.string.hint);
        input.setTextColor(onSurface);
        input.setHintTextColor(onSurfaceVariant);
        input.setTextSize(16);
        input.setPadding(dp(16), dp(12), dp(16), dp(12));
        input.setMinHeight(dp(56));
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
        actions.setGravity(android.view.Gravity.CENTER_VERTICAL);
        android.widget.LinearLayout.LayoutParams actionParams =
                new android.widget.LinearLayout.LayoutParams(-1, -2);
        actionParams.topMargin = dp(24);
        snoozeButton = new MaterialButton(this, null,
                com.google.android.material.R.attr.materialButtonOutlinedStyle);
        snoozeButton.setText(R.string.snooze);
        snoozeButton.setTextSize(15);
        snoozeButton.setTextColor(onSecondaryContainer);
        snoozeButton.setIconResource(R.drawable.ic_snooze);
        snoozeButton.setIconTint(android.content.res.ColorStateList.valueOf(onSecondaryContainer));
        snoozeButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
                secondaryContainer));
        snoozeButton.setStrokeWidth(0);
        snoozeButton.setRippleColor(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.TRANSPARENT));
        snoozeButton.setShapeAppearanceModel(buttonShape(dp(32), dp(32), dp(32), dp(32)));
        snoozeButton.setInsetLeft(0);
        snoozeButton.setInsetRight(0);
        snoozeButton.setInsetTop(0);
        snoozeButton.setInsetBottom(0);
        snoozeButton.setMinHeight(dp(64));
        snoozeButton.setOnClickListener(ignored -> showSnoozeMenu(snoozeButton));
        android.widget.LinearLayout.LayoutParams snoozeParams =
                new android.widget.LinearLayout.LayoutParams(0, dp(64), 0.8f);
        actions.addView(snoozeButton, snoozeParams);
        saveButton = new MaterialButton(this);
        saveButton.setText(R.string.save);
        saveButton.setTextSize(16);
        saveButton.setIconResource(R.drawable.ic_check);
        saveButton.setIconGravity(MaterialButton.ICON_GRAVITY_TEXT_START);
        saveButton.setGravity(android.view.Gravity.CENTER);
        saveButton.setIconTint(android.content.res.ColorStateList.valueOf(onPrimary));
        saveButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(primary));
        saveButton.setTextColor(onPrimary);
        saveButton.setRippleColor(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.TRANSPARENT));
        saveButton.setShapeAppearanceModel(buttonShape(dp(32), dp(32), dp(32), dp(32)));
        saveButton.setInsetLeft(0);
        saveButton.setInsetRight(0);
        saveButton.setInsetTop(0);
        saveButton.setInsetBottom(0);
        saveButton.setMinHeight(dp(64));
        saveButton.setElevation(0);
        saveButton.setOnClickListener(ignored -> save());
        android.widget.LinearLayout.LayoutParams saveParams =
                new android.widget.LinearLayout.LayoutParams(0, dp(64), 1.2f);
        saveParams.leftMargin = dp(6);
        actions.addView(saveButton, saveParams);
        content.addView(actions, actionParams);

        settingsButton = new MaterialButton(this);
        settingsButton.setText(R.string.settings);
        settingsButton.setTextSize(15);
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
        animateExpressiveEnter(mainCard, 0f, dp(12), null);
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
        if (openList) {
            showReminderList(false);
        }
        getWindow().setSoftInputMode((openList
                ? WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                : WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        if (!openList) {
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
        }
        if (state != null && state.getBoolean("showSettings")) {
            showSettings();
        }
        requestNotificationPermissionOnFirstLaunch();
    }

    private void requestNotificationPermissionOnFirstLaunch() {
        if (Build.VERSION.SDK_INT < 33
                || checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                   == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        if (permissionRequested) return;
        permissionRequested = true;
        requestPermissions(new String[] { Manifest.permission.POST_NOTIFICATIONS },
                NOTIFICATION_REQUEST);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private com.google.android.material.shape.ShapeAppearanceModel buttonShape(
            int topLeft, int topRight, int bottomRight, int bottomLeft) {
        return com.google.android.material.shape.ShapeAppearanceModel.builder()
                .setTopLeftCornerSize(topLeft)
                .setTopRightCornerSize(topRight)
                .setBottomRightCornerSize(bottomRight)
                .setBottomLeftCornerSize(bottomLeft)
                .build();
    }

    private int themeColor(int attribute) {
        android.util.TypedValue value = new android.util.TypedValue();
        getTheme().resolveAttribute(attribute, value, true);
        return value.resourceId != 0 ? getColor(value.resourceId) : value.data;
    }

    private void applyExpressiveHeadline(TextView heading, int textAppearance) {
        heading.setTextAppearance(textAppearance);
        heading.setTextColor(themeColor(com.google.android.material.R.attr.colorOnSurface));
        heading.setTypeface(android.graphics.Typeface.create(
                "sans-serif-condensed", android.graphics.Typeface.NORMAL));
        heading.setFontVariationSettings("'wght' 900");
    }

    private TextView createEmptyReminderView() {
        TextView empty = new TextView(this);
        empty.setText(R.string.no_reminders);
        empty.setTextAppearance(
                com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
        empty.setTextColor(themeColor(com.google.android.material.R.attr.colorOnSurfaceVariant));
        empty.setPadding(dp(20), dp(18), dp(20), dp(18));
        android.graphics.drawable.GradientDrawable background =
                new android.graphics.drawable.GradientDrawable();
        background.setColor(themeColor(
                com.google.android.material.R.attr.colorSurfaceContainerHigh));
        background.setCornerRadius(dp(24));
        empty.setBackground(background);
        return empty;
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

        int surface = themeColor(com.google.android.material.R.attr.colorSurfaceContainerLow);
        int itemFill = themeColor(
                com.google.android.material.R.attr.colorSurfaceContainerHighest);
        int onSurface = themeColor(com.google.android.material.R.attr.colorOnSurface);
        MaterialCardView page = new MaterialCardView(this);
        page.setRadius(dp(32));
        page.setCardElevation(0);
        page.setCardBackgroundColor(surface);
        page.setStrokeWidth(0);
        page.setRippleColor(android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT));
        page.setClickable(true);
        page.setOnClickListener(ignored -> { });
        android.widget.LinearLayout pageContent = new android.widget.LinearLayout(this);
        pageContent.setOrientation(android.widget.LinearLayout.VERTICAL);
        pageContent.setPadding(dp(24), dp(24), dp(24), dp(24));
        page.addView(pageContent);

        android.widget.LinearLayout header = new android.widget.LinearLayout(this);
        header.setGravity(android.view.Gravity.CENTER_VERTICAL);
        TextView title = new TextView(this);
        title.setText(R.string.reminders);
        applyExpressiveHeadline(title,
                com.google.android.material.R.style.TextAppearance_Material3_HeadlineMedium_Emphasized);
        header.addView(title, new android.widget.LinearLayout.LayoutParams(0, -2, 1));
        header.addView(makeIconButton(R.drawable.ic_arrow_back, getString(R.string.back),
                this::showMainScreen),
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
        scrollParams.topMargin = dp(28);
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
            row.setRadius(0);
            row.setCardElevation(0);
            row.setCardBackgroundColor(itemFill);
            row.setStrokeWidth(0);
            row.setTag(id);
            android.widget.LinearLayout.LayoutParams rowParams =
                    new android.widget.LinearLayout.LayoutParams(-1, -2);
            rowParams.bottomMargin = dp(2);
            rows.addView(row, rowParams);
            rowOrder.add(row);

            android.widget.LinearLayout rowContent = new android.widget.LinearLayout(this);
            rowContent.setGravity(android.view.Gravity.CENTER_VERTICAL);
            rowContent.setPadding(dp(16), dp(16), dp(12), dp(16));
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
                java.util.Date snoozeDate = new java.util.Date(snoozedUntil);
                String snoozeTime = android.text.format.DateFormat.getTimeFormat(this)
                        .format(snoozeDate);
                Calendar today = Calendar.getInstance();
                Calendar snoozeDay = Calendar.getInstance();
                snoozeDay.setTimeInMillis(snoozedUntil);
                String snoozeDateLabel = "";
                if (today.get(Calendar.YEAR) != snoozeDay.get(Calendar.YEAR)
                        || today.get(Calendar.DAY_OF_YEAR) != snoozeDay.get(Calendar.DAY_OF_YEAR)) {
                    Calendar tomorrow = (Calendar) today.clone();
                    tomorrow.add(Calendar.DAY_OF_YEAR, 1);
                    if (tomorrow.get(Calendar.YEAR) == snoozeDay.get(Calendar.YEAR)
                            && tomorrow.get(Calendar.DAY_OF_YEAR)
                            == snoozeDay.get(Calendar.DAY_OF_YEAR)) {
                        snoozeDateLabel = getString(R.string.tomorrow);
                    } else {
                        java.util.Locale locale = getResources().getConfiguration()
                                .getLocales().get(0);
                        String pattern = android.text.format.DateFormat
                                .getBestDateTimePattern(locale, "dMMMM");
                        snoozeDateLabel = new java.text.SimpleDateFormat(pattern, locale)
                                .format(snoozeDate);
                    }
                }
                snoozed.setText(snoozeDateLabel.isEmpty()
                        ? snoozeTime : snoozeDateLabel + ", " + snoozeTime);
                snoozed.setTextColor(themeColor(
                        com.google.android.material.R.attr.colorOnSurfaceVariant));
                snoozed.setTextSize(14);
                android.graphics.drawable.Drawable snoozeIcon =
                        androidx.appcompat.content.res.AppCompatResources.getDrawable(
                                this, R.drawable.ic_snooze);
                if (snoozeIcon != null) {
                    snoozeIcon = snoozeIcon.mutate();
                    snoozeIcon.setTint(themeColor(
                            com.google.android.material.R.attr.colorOnSurfaceVariant));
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
            android.widget.LinearLayout actionGroup = new android.widget.LinearLayout(this);
            actionGroup.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            actions.addView(actionGroup, new android.widget.LinearLayout.LayoutParams(
                    dp(98), dp(48)));
            FrameLayout editButton = makeGroupedActionButton(R.drawable.ic_edit,
                    getString(R.string.edit), true, () -> { });
            setEditButtonStyle(editButton);
            android.widget.LinearLayout.LayoutParams editParams =
                    new android.widget.LinearLayout.LayoutParams(dp(49), dp(48));
            actionGroup.addView(editButton, editParams);
            FrameLayout deleteButton = makeGroupedActionButton(R.drawable.ic_delete,
                    getString(R.string.delete), false, () -> { });
            setDeleteButtonStyle(deleteButton);
            android.widget.LinearLayout.LayoutParams deleteParams =
                    new android.widget.LinearLayout.LayoutParams(dp(49), dp(48));
            actionGroup.addView(deleteButton, deleteParams);
            boolean[] confirmingDelete = {false};
            Runnable cancelDelete = () -> {
                confirmingDelete[0] = false;
                if (activeDeleteConfirmationView == actionGroup) {
                    activeDeleteConfirmationView = null;
                    activeDeleteCancellation = null;
                }
                restoreDeleteButton(editButton, deleteButton, actionGroup,
                        editParams, deleteParams, rowContent, textColumn, actions,
                        actionsParams);
            };
            editButton.setOnClickListener(ignored -> {
                if (confirmingDelete[0]) cancelDelete.run();
                else showEditReminder(id, text);
            });
            deleteButton.setOnClickListener(ignored -> {
                if (!confirmingDelete[0]) {
                    confirmingDelete[0] = true;
                    activeDeleteConfirmationView = actionGroup;
                    activeDeleteCancellation = cancelDelete;
                    showDeleteConfirmation(editButton, deleteButton, actionGroup,
                            editParams, deleteParams, rowContent, textColumn, actions,
                            actionsParams);
                    return;
                }
                if (reminders.done(id)) {
                    if (activeDeleteConfirmationView == actionGroup) {
                        activeDeleteConfirmationView = null;
                        activeDeleteCancellation = null;
                    }
                    animateReminderRemoval(rows, rowOrder, row);
                } else {
                    Toast.makeText(this, R.string.done_error, Toast.LENGTH_SHORT).show();
                    cancelDelete.run();
                }
            });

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
                            moveReminderRow(rows, rowOrder, dragged, insertAt);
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
                    commitReminderRowOrder(rows, rowOrder);
                    return true;
                }
                return true;
            });
        }
        if (count == 0) {
            rows.addView(createEmptyReminderView());
        } else {
            updateReminderGroupShapes(rowOrder);
        }
        transitionTo(page, forward);
    }

    private void moveReminderRow(android.widget.LinearLayout rows, ArrayList<View> rowOrder,
            View dragged, int insertAt) {
        int from = rowOrder.indexOf(dragged);
        if (from < 0 || from == insertAt) return;
        rowOrder.remove(from);
        rowOrder.add(insertAt, dragged);
        updateReminderGroupShapes(rowOrder);
        int targetTop = rows.getPaddingTop();
        for (View row : rowOrder) {
            android.widget.LinearLayout.LayoutParams params =
                    (android.widget.LinearLayout.LayoutParams) row.getLayoutParams();
            animateReminderSpringTo(row, targetTop - row.getTop());
            targetTop += row.getHeight() + params.topMargin + params.bottomMargin;
        }
    }

    private void commitReminderRowOrder(android.widget.LinearLayout rows,
            ArrayList<View> rowOrder) {
        java.util.IdentityHashMap<View, Float> previousVisualTops =
                new java.util.IdentityHashMap<>();
        for (View row : rowOrder) {
            cancelReminderSpring(row);
            previousVisualTops.put(row, row.getTop() + row.getTranslationY());
        }
        for (int index = 0; index < rowOrder.size(); index++) {
            View row = rowOrder.get(index);
            if (rows.indexOfChild(row) != index) {
                rows.removeView(row);
                rows.addView(row, index);
            }
        }
        updateReminderGroupShapes(rowOrder);
        int targetTop = rows.getPaddingTop();
        for (View row : rowOrder) {
            Float previousTop = previousVisualTops.get(row);
            if (previousTop != null) row.setTranslationY(previousTop - targetTop);
            android.widget.LinearLayout.LayoutParams params =
                    (android.widget.LinearLayout.LayoutParams) row.getLayoutParams();
            targetTop += row.getHeight() + params.topMargin + params.bottomMargin;
        }
        int generation = ++reorderAnimationGeneration;
        rows.post(() -> {
            if (generation != reorderAnimationGeneration) return;
            for (View row : rowOrder) {
                animateReminderSpringTo(row, 0f);
            }
        });
    }

    private void updateReminderGroupShapes(ArrayList<View> rowOrder) {
        int lastIndex = rowOrder.size() - 1;
        for (int index = 0; index < rowOrder.size(); index++) {
            MaterialCardView row = (MaterialCardView) rowOrder.get(index);
            boolean first = index == 0;
            boolean last = index == lastIndex;
            com.google.android.material.shape.ShapeAppearanceModel.Builder shape =
                    com.google.android.material.shape.ShapeAppearanceModel.builder();
            shape.setTopLeftCornerSize(first ? dp(32) : dp(8))
                    .setTopRightCornerSize(first ? dp(32) : dp(8))
                    .setBottomRightCornerSize(last ? dp(32) : dp(8))
                    .setBottomLeftCornerSize(last ? dp(32) : dp(8));
            row.setShapeAppearanceModel(shape.build());
            android.widget.LinearLayout.LayoutParams params =
                    (android.widget.LinearLayout.LayoutParams) row.getLayoutParams();
            if (params.bottomMargin != dp(2)) {
                params.bottomMargin = dp(2);
                row.setLayoutParams(params);
            }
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
        android.animation.ValueAnimator spring = android.animation.ValueAnimator.ofFloat(0f, 1f);
        spring.setDuration(500);
        spring.setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL);
        spring.addUpdateListener(animator -> {
            float progress = (float) animator.getAnimatedValue();
            row.setTranslationY(targetTranslation + startOffset * (1f - progress));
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

    private void animateReminderRemoval(android.widget.LinearLayout rows,
            ArrayList<View> rowOrder, View row) {
        cancelReminderSpring(row);
        row.setEnabled(false);
        android.widget.LinearLayout.LayoutParams params =
                (android.widget.LinearLayout.LayoutParams) row.getLayoutParams();
        int startHeight = row.getHeight();
        int startBottomMargin = params.bottomMargin;
        android.animation.ValueAnimator collapse =
                android.animation.ValueAnimator.ofFloat(0f, 1f);
        collapse.setDuration(150);
        collapse.setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL);
        collapse.addUpdateListener(animation -> {
            float progress = (float) animation.getAnimatedValue();
            float collapseProgress = Math.min(1f,
                    animation.getCurrentPlayTime() / (float) animation.getDuration());
            float fadeProgress = EXPRESSIVE_DEFAULT_EFFECTS.getInterpolation(collapseProgress);
            params.height = Math.max(0,
                    Math.round(startHeight * (1f - collapseProgress)));
            params.bottomMargin = Math.max(0,
                    Math.round(startBottomMargin * (1f - collapseProgress)));
            row.setLayoutParams(params);
            row.setAlpha(1f - fadeProgress);
            row.setScaleX(1f - progress * 0.04f);
            row.setScaleY(1f - progress * 0.12f);
            row.setTranslationY(0f);
        });
        collapse.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                rows.removeView(row);
                rowOrder.remove(row);
                if (rows.getChildCount() == 0) {
                    rows.addView(createEmptyReminderView());
                } else {
                    updateReminderGroupShapes(rowOrder);
                }
            }
        });
        collapse.start();
    }

    private FrameLayout makeIconButton(int iconId, String description, Runnable action) {
        FrameLayout button = new FrameLayout(this);
        button.setContentDescription(description);
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(ignored -> action.run());
        MaterialCardView circle = new MaterialCardView(this);
        circle.setRadius(dp(12));
        circle.setCardElevation(0);
        circle.setCardBackgroundColor(themeColor(
                com.google.android.material.R.attr.colorSecondaryContainer));
        circle.setStrokeWidth(0);
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconId);
        icon.setColorFilter(themeColor(
                com.google.android.material.R.attr.colorOnSecondaryContainer));
        circle.addView(icon, new FrameLayout.LayoutParams(dp(24), dp(24),
                android.view.Gravity.CENTER));
        button.addView(circle, new FrameLayout.LayoutParams(-1, -1));
        return button;
    }

    private FrameLayout makeGroupedActionButton(int iconId, String description,
            boolean firstInGroup, Runnable action) {
        FrameLayout button = new FrameLayout(this);
        button.setContentDescription(description);
        button.setClickable(true);
        button.setFocusable(true);
        setGroupedActionButtonBackground(button, firstInGroup,
                themeColor(com.google.android.material.R.attr.colorSecondaryContainer));
        ImageView icon = new ImageView(this);
        icon.setImageResource(iconId);
        icon.setColorFilter(themeColor(
                com.google.android.material.R.attr.colorOnSecondaryContainer));
        button.addView(icon, new FrameLayout.LayoutParams(dp(24), dp(24),
                android.view.Gravity.CENTER));
        button.setOnClickListener(ignored -> action.run());
        return button;
    }

    private void setGroupedActionButtonBackground(FrameLayout button, boolean firstInGroup,
            int surface) {
        int outline = themeColor(com.google.android.material.R.attr.colorOutline);
        android.graphics.drawable.GradientDrawable background =
                new android.graphics.drawable.GradientDrawable();
        background.setColor(surface);
        float outer = dp(16);
        float inner = dp(4);
        background.setCornerRadii(firstInGroup
                ? new float[]{outer, outer, inner, inner, inner, inner, outer, outer}
                : new float[]{inner, inner, outer, outer, outer, outer, inner, inner});
        android.graphics.drawable.InsetDrawable inset = new android.graphics.drawable.InsetDrawable(
                background, 0, 0, firstInGroup ? dp(2) : 0, 0);
        button.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(
                        0x22000000 | (outline & 0x00ffffff)), inset, null));
    }

    private void setEditButtonStyle(FrameLayout editButton) {
        setGroupedActionButtonBackground(editButton, true,
                themeColor(com.google.android.material.R.attr.colorSecondary));
        if (editButton.getChildAt(0) instanceof ImageView) {
            ((ImageView) editButton.getChildAt(0)).setColorFilter(themeColor(
                    com.google.android.material.R.attr.colorOnSecondary));
        }
    }

    private void setDeleteButtonStyle(FrameLayout deleteButton) {
        setGroupedActionButtonBackground(deleteButton, false,
                themeColor(com.google.android.material.R.attr.colorSecondary));
        if (deleteButton.getChildAt(0) instanceof ImageView) {
            ((ImageView) deleteButton.getChildAt(0)).setColorFilter(themeColor(
                    com.google.android.material.R.attr.colorOnSecondary));
        }
    }

    private void showDeleteConfirmation(FrameLayout editButton, FrameLayout deleteButton,
            android.widget.LinearLayout actionGroup,
            android.widget.LinearLayout.LayoutParams editParams,
            android.widget.LinearLayout.LayoutParams deleteParams,
            android.widget.LinearLayout rowContent, android.widget.LinearLayout textColumn,
            android.widget.LinearLayout actions,
            android.widget.LinearLayout.LayoutParams actionsParams) {
        setDeleteConfirmationLayout(rowContent, textColumn, actions, actionsParams, true);
        editButton.setContentDescription(getString(R.string.cancel));
        editButton.removeAllViews();
        android.widget.LinearLayout cancelContent = new android.widget.LinearLayout(this);
        cancelContent.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        cancelContent.setGravity(android.view.Gravity.CENTER);
        TextView cancelLabel = new TextView(this);
        cancelLabel.setText(R.string.cancel);
        cancelLabel.setTextSize(14);
        cancelLabel.setTextColor(themeColor(com.google.android.material.R.attr.colorOnSecondary));
        cancelContent.addView(cancelLabel,
                new android.widget.LinearLayout.LayoutParams(-2, -2));
        ImageView close = new ImageView(this);
        close.setImageResource(R.drawable.ic_close);
        close.setColorFilter(themeColor(com.google.android.material.R.attr.colorOnSecondary));
        android.widget.LinearLayout.LayoutParams closeParams =
                new android.widget.LinearLayout.LayoutParams(dp(20), dp(20));
        closeParams.leftMargin = dp(8);
        cancelContent.addView(close, closeParams);
        editButton.addView(cancelContent, new FrameLayout.LayoutParams(-1, -1));
        setGroupedActionButtonBackground(editButton, true,
                themeColor(com.google.android.material.R.attr.colorSecondary));

        deleteButton.setContentDescription(getString(R.string.delete_confirmation));
        deleteButton.removeAllViews();
        android.widget.LinearLayout content = new android.widget.LinearLayout(this);
        content.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        content.setGravity(android.view.Gravity.CENTER);
        TextView label = new TextView(this);
        label.setText(R.string.delete_confirmation);
        label.setTextSize(14);
        label.setTextColor(themeColor(com.google.android.material.R.attr.colorOnError));
        content.addView(label, new android.widget.LinearLayout.LayoutParams(-2, -2));
        ImageView check = new ImageView(this);
        check.setImageResource(R.drawable.ic_check);
        check.setColorFilter(themeColor(com.google.android.material.R.attr.colorOnError));
        android.widget.LinearLayout.LayoutParams checkParams =
                new android.widget.LinearLayout.LayoutParams(dp(16), dp(16));
        checkParams.leftMargin = dp(8);
        content.addView(check, checkParams);
        deleteButton.addView(content, new FrameLayout.LayoutParams(-1, -1));
        setGroupedActionButtonBackground(deleteButton, false,
                themeColor(androidx.appcompat.R.attr.colorError));
        animateActionButtonWidths(actionGroup, editButton, editParams, dp(112),
                deleteButton, deleteParams, dp(112));
    }

    private void restoreDeleteButton(FrameLayout editButton, FrameLayout deleteButton,
            android.widget.LinearLayout actionGroup,
            android.widget.LinearLayout.LayoutParams editParams,
            android.widget.LinearLayout.LayoutParams deleteParams,
            android.widget.LinearLayout rowContent, android.widget.LinearLayout textColumn,
            android.widget.LinearLayout actions,
            android.widget.LinearLayout.LayoutParams actionsParams) {
        setDeleteConfirmationLayout(rowContent, textColumn, actions, actionsParams, false);
        editButton.setContentDescription(getString(R.string.edit));
        editButton.removeAllViews();
        ImageView editIcon = new ImageView(this);
        editIcon.setImageResource(R.drawable.ic_edit);
        editIcon.setColorFilter(themeColor(
                com.google.android.material.R.attr.colorOnSecondaryContainer));
        editButton.addView(editIcon, new FrameLayout.LayoutParams(dp(24), dp(24),
                android.view.Gravity.CENTER));
        setEditButtonStyle(editButton);

        deleteButton.setContentDescription(getString(R.string.delete));
        deleteButton.removeAllViews();
        ImageView icon = new ImageView(this);
        icon.setImageResource(R.drawable.ic_delete);
        icon.setColorFilter(themeColor(
                com.google.android.material.R.attr.colorOnSecondary));
        deleteButton.addView(icon, new FrameLayout.LayoutParams(dp(24), dp(24),
                android.view.Gravity.CENTER));
        setDeleteButtonStyle(deleteButton);
        animateActionButtonWidths(actionGroup, editButton, editParams, dp(49),
                deleteButton, deleteParams, dp(49));
    }

    private void setDeleteConfirmationLayout(android.widget.LinearLayout rowContent,
            android.widget.LinearLayout textColumn, android.widget.LinearLayout actions,
            android.widget.LinearLayout.LayoutParams actionsParams, boolean confirming) {
        android.widget.LinearLayout.LayoutParams textParams =
                (android.widget.LinearLayout.LayoutParams) textColumn.getLayoutParams();
        rowContent.setOrientation(confirming
                ? android.widget.LinearLayout.VERTICAL : android.widget.LinearLayout.HORIZONTAL);
        rowContent.setGravity(confirming
                ? android.view.Gravity.START : android.view.Gravity.CENTER_VERTICAL);
        textParams.width = confirming ? -1 : 0;
        textParams.weight = confirming ? 0f : 1f;
        textColumn.setLayoutParams(textParams);
        actionsParams.leftMargin = confirming ? 0 : dp(12);
        actionsParams.topMargin = confirming ? dp(12) : 0;
        actionsParams.gravity = confirming ? android.view.Gravity.END
                : android.view.Gravity.CENTER_VERTICAL;
        actions.setLayoutParams(actionsParams);
    }

    private void animateActionButtonWidths(android.widget.LinearLayout actionGroup,
            FrameLayout editButton,
            android.widget.LinearLayout.LayoutParams editParams, int targetEditWidth,
            FrameLayout deleteButton,
            android.widget.LinearLayout.LayoutParams deleteParams, int targetDeleteWidth) {
        Object previous = actionGroup.getTag();
        if (previous instanceof android.animation.ValueAnimator) {
            ((android.animation.ValueAnimator) previous).cancel();
        }
        int startEditWidth = editParams.width;
        int startDeleteWidth = deleteParams.width;
        int startGroupWidth = actionGroup.getLayoutParams().width;
        int targetGroupWidth = targetEditWidth + targetDeleteWidth;
        android.animation.ValueAnimator width =
                android.animation.ValueAnimator.ofFloat(0f, 1f);
        actionGroup.setTag(width);
        width.setDuration(220);
        width.setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL);
        width.addUpdateListener(animation -> {
            float progress = (float) animation.getAnimatedValue();
            editParams.width = Math.round(startEditWidth
                    + (targetEditWidth - startEditWidth) * progress);
            deleteParams.width = Math.round(startDeleteWidth
                    + (targetDeleteWidth - startDeleteWidth) * progress);
            ViewGroup.LayoutParams groupParams = actionGroup.getLayoutParams();
            groupParams.width = Math.round(startGroupWidth
                    + (targetGroupWidth - startGroupWidth) * progress);
            editButton.setLayoutParams(editParams);
            deleteButton.setLayoutParams(deleteParams);
            actionGroup.setLayoutParams(groupParams);
        });
        width.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                if (actionGroup.getTag() == width) actionGroup.setTag(null);
            }
        });
        width.start();
    }

    private void showMainScreen() {
        viewingReminderList = false;
        updateBackCallback();
        resetSaveButton();
        resetSnoozeButton();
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
        resetSaveButton();
        resetSnoozeButton();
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
                .scaleX(0.97f)
                .scaleY(0.97f)
                .setDuration(120)
                .setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL)
                .withEndAction(() -> {
                    screenRoot.removeAllViews();
                    screenRoot.addView(next,
                            new android.widget.LinearLayout.LayoutParams(-1, -2));
                    animateExpressiveEnter(next, forward ? dp(24) : -dp(24), dp(4),
                            () -> transitioning = false);
                })
                .start();
    }

    private void animateExpressiveEnter(View view, float startX, float startY,
            Runnable onEnd) {
        view.animate().cancel();
        view.setAlpha(0f);
        view.setTranslationX(startX);
        view.setTranslationY(startY);
        view.setScaleX(0.92f);
        view.setScaleY(0.92f);
        view.animate()
                .alpha(1f)
                .translationX(0f)
                .translationY(0f)
                .scaleX(1f)
                .scaleY(1f)
                .setDuration(420)
                .setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL)
                .withEndAction(() -> {
                    view.setTranslationX(0f);
                    view.setTranslationY(0f);
                    view.setScaleX(1f);
                    view.setScaleY(1f);
                    if (onEnd != null) onEnd.run();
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
            visiblePage.animate()
                    .alpha(0f)
                    .translationY(dp(8))
                    .scaleX(0.96f)
                    .scaleY(0.96f)
                    .setDuration(180)
                    .setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL)
                    .start();
        }
        float currentDim = getWindow().getAttributes().dimAmount;
        android.animation.ValueAnimator fadeOut =
                android.animation.ValueAnimator.ofFloat(currentDim, 0f);
        fadeOut.setDuration(180);
        fadeOut.setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL);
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
        if (pendingSnoozeAt > System.currentTimeMillis() && reminders.canScheduleExactAlarms()) {
            long whenMillis = pendingSnoozeAt;
            pendingSnoozeAt = 0;
            snoozeAt(whenMillis);
        }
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
            state.putBoolean("saveAfterNotificationPermission", saveAfterNotificationPermission);
            state.putBoolean("returnToReminders", returnToReminders);
            state.putLong("pendingSnoozeAt", pendingSnoozeAt);
            state.putBoolean("showSettings", settingsButton.getVisibility() == View.VISIBLE);
        }
    }

    @Override
    protected void onDestroy() {
        if (dialog != null) dialog.dismiss();
        super.onDestroy();
    }

    private void save() {
        if (saveConfirmationPending) return;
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
                saveAfterNotificationPermission = true;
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
            if (reminderId != null) {
                Toast.makeText(this, R.string.saved, Toast.LENGTH_SHORT).show();
                returnAfterConfirmation();
            } else {
                showSaveConfirmation();
            }
        } else {
            Toast.makeText(this, R.string.save_error, Toast.LENGTH_SHORT).show();
        }
    }

    private void showSaveConfirmation() {
        saveConfirmationPending = true;
        closing = true;
        saveButton.setEnabled(false);
        android.view.inputmethod.InputMethodManager keyboard =
                (android.view.inputmethod.InputMethodManager)
                        getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(saveButton.getWindowToken(), 0);

        int startWidth = saveButton.getWidth();
        android.widget.LinearLayout.LayoutParams buttonParams =
                (android.widget.LinearLayout.LayoutParams) saveButton.getLayoutParams();
        buttonParams.width = startWidth;
        buttonParams.weight = 0f;
        saveButton.setLayoutParams(buttonParams);
        saveButton.setText("");
        saveButton.setShapeAppearanceModel(buttonShape(dp(32), dp(32), dp(32), dp(32)));
        saveButton.animate().cancel();
        android.animation.ValueAnimator morph = android.animation.ValueAnimator.ofInt(
                startWidth, dp(64));
        morph.setDuration(190);
        morph.setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL);
        morph.addUpdateListener(animation -> {
            buttonParams.width = (int) animation.getAnimatedValue();
            saveButton.setLayoutParams(buttonParams);
        });
        morph.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                startSaveCircleJourney(saveButton);
            }
        });
        morph.start();
    }

    private void startSaveCircleJourney(View sourceButton) {
        ViewGroup overlayHost = findViewById(android.R.id.content);
        if (overlayHost == null || overlayHost.getWidth() == 0 || overlayHost.getHeight() == 0) {
            ReminderActivity.super.finish();
            return;
        }
        int buttonCircleSize = dp(64);
        int circleSize = dp(112);
        int[] buttonLocation = new int[2];
        int[] hostLocation = new int[2];
        sourceButton.getLocationOnScreen(buttonLocation);
        overlayHost.getLocationOnScreen(hostLocation);
        float startX = buttonLocation[0] - hostLocation[0]
                + sourceButton.getWidth() / 2f - circleSize / 2f;
        float startY = buttonLocation[1] - hostLocation[1]
                + sourceButton.getHeight() / 2f - circleSize / 2f;

        FrameLayout overlay = new FrameLayout(this);
        overlay.setClickable(false);
        overlay.setClipChildren(false);
        overlay.setClipToPadding(false);
        overlayHost.addView(overlay, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout circle = new FrameLayout(this);
        circle.setElevation(dp(4));
        circle.setClipChildren(false);
        circle.setClipToPadding(false);
        ExpressiveShapeView morphingShape = new ExpressiveShapeView(
                themeColor(com.google.android.material.R.attr.colorTertiary));
        float initialShapeScale = (float) buttonCircleSize / circleSize;
        morphingShape.setScaleX(initialShapeScale);
        morphingShape.setScaleY(initialShapeScale);
        circle.addView(morphingShape, new FrameLayout.LayoutParams(-1, -1));
        FrameLayout symbols = new FrameLayout(this);
        circle.addView(symbols, new FrameLayout.LayoutParams(-1, -1));

        ImageView hand = new ImageView(this);
        hand.setImageResource(R.drawable.ic_reminder);
        hand.setColorFilter(themeColor(com.google.android.material.R.attr.colorOnTertiary));
        hand.setAlpha(1f);
        hand.setScaleX(initialShapeScale);
        hand.setScaleY(initialShapeScale);
        symbols.addView(hand, new FrameLayout.LayoutParams(dp(56), dp(56),
                android.view.Gravity.CENTER));
        FrameLayout.LayoutParams circleParams = new FrameLayout.LayoutParams(
                circleSize, circleSize, android.view.Gravity.TOP | android.view.Gravity.START);
        overlay.addView(circle, circleParams);
        circle.setX(startX);
        circle.setY(startY);
        sourceButton.setAlpha(0f);

        float targetX = (overlayHost.getWidth() - circleSize) / 2f;
        float targetY = (overlayHost.getHeight() - circleSize) / 2f;
        overlayHost.setLayerType(View.LAYER_TYPE_HARDWARE, null);
        morphingShape.animate()
                .rotationBy(180f)
                .setDuration(1200)
                .setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL)
                .start();
        screenRoot.animate()
                .alpha(0f)
                .scaleX(0.96f)
                .scaleY(0.96f)
                .setDuration(360)
                .setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL)
                .start();
        animateWindowDimToZero(360);
        android.animation.ValueAnimator travel =
                android.animation.ValueAnimator.ofFloat(0f, 1f);
        travel.setDuration(520);
        travel.setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL);
        travel.addUpdateListener(animation -> {
            float progress = (float) animation.getAnimatedValue();
            circle.setX(startX + (targetX - startX) * progress);
            circle.setY(startY + (targetY - startY) * progress);
            float shapeProgress = Math.max(0f, Math.min(1f, progress));
            morphingShape.setProgress(shapeProgress);
            float shapeScale = initialShapeScale + (1f - initialShapeScale) * shapeProgress;
            morphingShape.setScaleX(shapeScale);
            morphingShape.setScaleY(shapeScale);
            hand.setScaleX(shapeScale);
            hand.setScaleY(shapeScale);
        });
        travel.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                morphingShape.setProgress(1f);
                finishSaveShape(overlayHost, overlay, circle, sourceButton);
            }
        });
        travel.start();
    }

    private void finishSaveShape(ViewGroup overlayHost, View overlay, View circle,
            View sourceButton) {
        circle.postDelayed(() -> circle.animate()
                        .alpha(0f)
                        .scaleX(0.7f)
                        .scaleY(0.7f)
                        .setDuration(220)
                        .setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL)
                        .withEndAction(() -> {
                            overlayHost.removeView(overlay);
                            if (sourceButton == snoozeButton) resetSnoozeButton();
                            if (returnToReminders) {
                                screenRoot.setAlpha(1f);
                                screenRoot.setScaleX(1f);
                                screenRoot.setScaleY(1f);
                                WindowManager.LayoutParams params = getWindow().getAttributes();
                                params.dimAmount = 0.5f;
                                getWindow().setAttributes(params);
                                returnAfterConfirmation();
                            } else {
                                ReminderActivity.super.finish();
                            }
                        })
                        .start(), 360);
    }

    private void animateWindowDimToZero(long duration) {
        float startDim = getWindow().getAttributes().dimAmount;
        android.animation.ValueAnimator dim = android.animation.ValueAnimator.ofFloat(startDim, 0f);
        dim.setDuration(duration);
        dim.setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL);
        dim.addUpdateListener(animation -> {
            WindowManager.LayoutParams params = getWindow().getAttributes();
            params.dimAmount = (float) animation.getAnimatedValue();
            getWindow().setAttributes(params);
        });
        dim.start();
    }

    private void resetSaveButton() {
        saveConfirmationPending = false;
        closing = false;
        saveButton.setEnabled(true);
        saveButton.setText(R.string.save);
        android.widget.LinearLayout.LayoutParams params =
                (android.widget.LinearLayout.LayoutParams) saveButton.getLayoutParams();
        params.width = 0;
        params.weight = 1.2f;
        saveButton.setLayoutParams(params);
        saveButton.setShapeAppearanceModel(buttonShape(dp(32), dp(32), dp(32), dp(32)));
        saveButton.setAlpha(1f);
        saveButton.setScaleX(1f);
        saveButton.setScaleY(1f);
    }

    private void resetSnoozeButton() {
        if (snoozeButton == null) return;
        snoozeButton.setEnabled(true);
        snoozeButton.setText(R.string.snooze);
        android.widget.LinearLayout.LayoutParams params =
                (android.widget.LinearLayout.LayoutParams) snoozeButton.getLayoutParams();
        params.width = 0;
        params.weight = 0.8f;
        snoozeButton.setLayoutParams(params);
        snoozeButton.setShapeAppearanceModel(buttonShape(dp(32), dp(32), dp(32), dp(32)));
        snoozeButton.setAlpha(1f);
        snoozeButton.setScaleX(1f);
        snoozeButton.setScaleY(1f);
    }

    private final class ExpressiveShapeView extends View {
        private final Morph morph = new Morph(
                com.google.android.material.shape.MaterialShapes.CIRCLE,
                com.google.android.material.shape.MaterialShapes.VERY_SUNNY);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final float[] bounds = morph.calculateBounds();
        private float progress;

        ExpressiveShapeView(int color) {
            super(ReminderActivity.this);
            fill.setColor(color);
            fill.setStyle(Paint.Style.FILL);
        }

        void setProgress(float value) {
            progress = value;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            Shapes_androidKt.toPath(morph, progress, path);
            Matrix transform = new Matrix();
            transform.setRectToRect(
                    new RectF(bounds[0], bounds[1], bounds[2], bounds[3]),
                    new RectF(0f, 0f, getWidth(), getHeight()),
                    Matrix.ScaleToFit.CENTER);
            path.transform(transform);
            canvas.drawPath(path, fill);
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == NOTIFICATION_REQUEST) {
            boolean continueSaving = saveAfterNotificationPermission;
            saveAfterNotificationPermission = false;
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                reminders.restore();
                if (continueSaving) save();
            } else if (continueSaving) {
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

    private void showSnoozeMenu(View originButton) {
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
        ArrayList<SnoozeChoice> choices = new ArrayList<>();
        choices.add(SnoozeChoice.header(getString(R.string.today)));
        // One hour from now, always offered.
        Calendar soon = (Calendar) now.clone();
        soon.add(Calendar.HOUR_OF_DAY, 1);
        choices.add(new SnoozeChoice(getString(R.string.for_an_hour, timeLabel(soon)),
                soon.getTimeInMillis(), "◷", false));
        addSlot(choices, now, 17, R.string.evening, "☼");
        addSlot(choices, now, 20, R.string.night, "☾");
        // Tomorrow morning.
        Calendar tomorrow = (Calendar) now.clone();
        tomorrow.add(Calendar.DAY_OF_YEAR, 1);
        tomorrow.set(Calendar.HOUR_OF_DAY, 9);
        tomorrow.set(Calendar.MINUTE, 0);
        tomorrow.set(Calendar.SECOND, 0);
        choices.add(SnoozeChoice.header(getString(R.string.tomorrow)));
        choices.add(new SnoozeChoice(getString(R.string.tomorrow_morning, timeLabel(tomorrow)),
                tomorrow.getTimeInMillis(), "☀", false));
        // Tomorrow's later slots are useful when the current day's slots have passed.
        addTomorrowSlot(choices, tomorrow, 13, R.string.tomorrow_afternoon, "◉");
        addTomorrowSlot(choices, tomorrow, 17, R.string.tomorrow_evening, "☼");
        addTomorrowSlot(choices, tomorrow, 20, R.string.tomorrow_night, "☾");
        // Free choice, always last.
        choices.add(SnoozeChoice.header(""));
        choices.add(new SnoozeChoice(getString(R.string.pick_date_time), null, "▦", false));
        long currentSnooze = reminderId == null ? 0 : getSharedPreferences("reminders", MODE_PRIVATE)
                .getLong("snoozedUntil:" + reminderId, 0);
        for (int i = 0; i < choices.size(); i++) {
            SnoozeChoice choice = choices.get(i);
            if (!choice.header && choice.at != null && choice.at == currentSnooze) {
                choices.set(i, new SnoozeChoice(choice.label, choice.at, choice.icon, true));
            }
        }
        int dialogSurface = themeColor(
                com.google.android.material.R.attr.colorSurfaceContainerLow);
        int dialogText = themeColor(com.google.android.material.R.attr.colorOnSurface);
        int rowSurface = themeColor(
                com.google.android.material.R.attr.colorSurfaceContainerHighest);
        int sectionText = themeColor(
                com.google.android.material.R.attr.colorOnSurfaceVariant);
        int secondaryContainer = themeColor(
                com.google.android.material.R.attr.colorSecondaryContainer);
        int onSecondaryContainer = themeColor(
                com.google.android.material.R.attr.colorOnSecondaryContainer);
        int saveButtonColor = themeColor(com.google.android.material.R.attr.colorTertiary);
        int onSaveButtonColor = themeColor(com.google.android.material.R.attr.colorOnTertiary);
        int outline = themeColor(com.google.android.material.R.attr.colorOutline);
        AlertDialog snoozeDialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.snooze_title)
                .setAdapter(new BaseAdapter() {
                    @Override public int getCount() { return choices.size(); }
                    @Override public Object getItem(int position) { return choices.get(position); }
                    @Override public long getItemId(int position) { return position; }
                    @Override public boolean isEnabled(int position) {
                        return !choices.get(position).header;
                    }
                    @Override public int getViewTypeCount() { return 2; }
                    @Override public int getItemViewType(int position) {
                        return choices.get(position).header ? 0 : 1;
                    }
                    @Override public View getView(int position, View convertView, ViewGroup parent) {
                        SnoozeChoice choice = choices.get(position);
                        boolean customChoice = !choice.header && choice.at == null;
                        if (choice.header) {
                            TextView header = convertView instanceof TextView
                                    ? (TextView) convertView : new TextView(ReminderActivity.this);
                            if (choice.label.isEmpty()) {
                                header.setText("");
                                header.setMinimumHeight(dp(24));
                                header.setPadding(0, 0, 0, 0);
                                return header;
                            }
                            header.setText(choice.label);
                            header.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_TitleSmall);
                            header.setTextColor(sectionText);
                            header.setPadding(dp(16), dp(14), dp(16), dp(6));
                            header.setGravity(android.view.Gravity.CENTER_VERTICAL);
                            return header;
                        }
                        android.widget.LinearLayout row = convertView instanceof android.widget.LinearLayout
                                ? (android.widget.LinearLayout) convertView
                                : new android.widget.LinearLayout(ReminderActivity.this);
                        row.setOrientation(android.widget.LinearLayout.HORIZONTAL);
                        row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                        row.setPadding(0, 0, dp(16), 0);
                        row.setMinimumHeight(dp(56));
                        android.graphics.drawable.GradientDrawable base =
                                new android.graphics.drawable.GradientDrawable();
                        base.setColor(choice.selected ? secondaryContainer
                                : customChoice ? saveButtonColor : rowSurface);
                        boolean firstInGroup = position == 0 || customChoice
                                || choices.get(position - 1).header;
                        boolean lastInGroup = position == choices.size() - 1
                                || choices.get(position + 1).header;
                        float top = customChoice || firstInGroup ? dp(32) : dp(8);
                        float bottom = customChoice || lastInGroup ? dp(32) : dp(8);
                        base.setCornerRadii(new float[]{top, top, top, top,
                                bottom, bottom, bottom, bottom});
                        android.content.res.ColorStateList ripple =
                                android.content.res.ColorStateList.valueOf(
                                        0x22000000 | (outline & 0x00ffffff));
                        android.graphics.drawable.InsetDrawable insetRow =
                                new android.graphics.drawable.InsetDrawable(
                                        base, 0, 0, 0, dp(2));
                        row.setBackground(new android.graphics.drawable.RippleDrawable(
                                ripple, insetRow, null));
                        row.removeAllViews();
                        String timeText = choiceTime(choice.label);
                        if (timeText.isEmpty()) {
                            FrameLayout iconSlot = new FrameLayout(ReminderActivity.this);
                            ImageView calendar = new ImageView(ReminderActivity.this);
                            calendar.setImageResource(R.drawable.ic_calendar_month);
                            calendar.setColorFilter(choice.selected ? onSecondaryContainer
                                    : customChoice ? onSaveButtonColor : dialogText);
                            FrameLayout.LayoutParams iconParams = new FrameLayout.LayoutParams(
                                    dp(32), dp(32), android.view.Gravity.START
                                            | android.view.Gravity.CENTER_VERTICAL);
                            iconParams.leftMargin = dp(20);
                            iconSlot.addView(calendar, iconParams);
                            row.addView(iconSlot, new android.widget.LinearLayout.LayoutParams(
                                    dp(96), dp(40)));
                        } else {
                            TextView leading = new TextView(ReminderActivity.this);
                            leading.setText(timeText);
                            leading.setTextSize(20);
                            leading.setTypeface(android.graphics.Typeface.create(
                                    "sans-serif-condensed", android.graphics.Typeface.BOLD));
                            leading.setFontVariationSettings("'wght' 900");
                            leading.setPadding(dp(20), 0, 0, 0);
                            leading.setGravity(android.view.Gravity.CENTER_VERTICAL
                                    | android.view.Gravity.START);
                            leading.setTextColor(choice.selected ? onSecondaryContainer
                                    : customChoice ? onSaveButtonColor : dialogText);
                            row.addView(leading, new android.widget.LinearLayout.LayoutParams(
                                    dp(96), dp(40)));
                        }
                        TextView label = new TextView(ReminderActivity.this);
                        label.setText(choiceTitle(choice.label));
                        label.setTextAppearance(com.google.android.material.R.style.TextAppearance_Material3_BodyLarge);
                        label.setTextColor(choice.selected ? onSecondaryContainer
                                : customChoice ? onSaveButtonColor : dialogText);
                        android.widget.LinearLayout.LayoutParams labelParams =
                                new android.widget.LinearLayout.LayoutParams(0, -2, 1f);
                        labelParams.leftMargin = dp(12);
                        row.addView(label, labelParams);
                        if (choice.selected) {
                            TextView check = new TextView(ReminderActivity.this);
                            check.setText("✓");
                            check.setTextSize(20);
                            check.setTextColor(onSecondaryContainer);
                            check.setGravity(android.view.Gravity.CENTER);
                            row.addView(check, new android.widget.LinearLayout.LayoutParams(dp(28), dp(40)));
                        }
                        ListView.LayoutParams rowParams = new ListView.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT, dp(56));
                        rowParams.height = dp(58);
                        row.setLayoutParams(rowParams);
                        return row;
                    }
                }, null)
                .setNegativeButton(android.R.string.cancel, null)
                .create();
        if (snoozeDialog.getWindow() != null) {
            snoozeDialog.getWindow().setWindowAnimations(0);
            snoozeDialog.getWindow().clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            snoozeDialog.getWindow().setDimAmount(0f);
        }
        snoozeDialog.show();
        snoozeDialogClosing = false;
        android.graphics.drawable.GradientDrawable dialogBackground =
                new android.graphics.drawable.GradientDrawable();
        dialogBackground.setColor(dialogSurface);
        dialogBackground.setCornerRadius(dp(32));
        if (snoozeDialog.getWindow() != null) {
            snoozeDialog.getWindow().setBackgroundDrawable(dialogBackground);
        }
        TextView title = snoozeDialog.findViewById(com.google.android.material.R.id.alertTitle);
        ListView list = snoozeDialog.findViewById(androidx.appcompat.R.id.select_dialog_listview);
        if (list != null && title != null) {
            applyExpressiveHeadline(title,
                    com.google.android.material.R.style.TextAppearance_Material3_HeadlineMedium_Emphasized);
            title.setGravity(android.view.Gravity.START | android.view.Gravity.CENTER_VERTICAL);
            title.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
            title.setPadding(0, dp(8), 0, dp(8));
            list.setDivider(null);
            list.setPadding(dp(24), 0, dp(24), dp(24));
            list.setOnItemClickListener((parent, view, which, id) -> {
                Long at = choices.get(which).at;
                closeSnoozeDialog(snoozeDialog, originButton, () -> {
                    if (at == null) pickDateTime();
                    else snoozeAt(at);
                });
            });
        }
        snoozeDialog.setCancelable(false);
        snoozeDialog.setCanceledOnTouchOutside(false);
        snoozeDialog.setOnKeyListener((ignored, keyCode, event) -> {
            if (keyCode != android.view.KeyEvent.KEYCODE_BACK) return false;
            if (event.getAction() == android.view.KeyEvent.ACTION_UP) {
                closeSnoozeDialog(snoozeDialog, originButton, null);
            }
            return true;
        });
        android.widget.Button cancel = snoozeDialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        if (cancel != null && title != null && title.getParent() instanceof android.widget.LinearLayout) {
            ViewGroup buttonBar = (ViewGroup) cancel.getParent();
            buttonBar.setVisibility(View.GONE);

            android.widget.LinearLayout titleRow =
                    (android.widget.LinearLayout) title.getParent();
            titleRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
            titleRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
            title.setLayoutParams(new android.widget.LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

            MaterialCardView cancelButton = new MaterialCardView(this);
            cancelButton.setRadius(dp(12));
            cancelButton.setCardElevation(0);
            cancelButton.setStrokeWidth(0);
            cancelButton.setCardBackgroundColor(secondaryContainer);
            cancelButton.setClickable(true);
            cancelButton.setFocusable(true);
            cancelButton.setContentDescription(getString(android.R.string.cancel));
            ImageView cancelIcon = new ImageView(this);
            cancelIcon.setImageResource(R.drawable.ic_arrow_back);
            cancelIcon.setColorFilter(onSecondaryContainer);
            cancelButton.addView(cancelIcon, new FrameLayout.LayoutParams(
                    dp(24), dp(24), android.view.Gravity.CENTER));
            cancelButton.setOnClickListener(ignored ->
                    closeSnoozeDialog(snoozeDialog, originButton, null));
            android.widget.LinearLayout.LayoutParams cancelParams =
                    new android.widget.LinearLayout.LayoutParams(dp(48), dp(48));
            cancelParams.leftMargin = dp(12);
            titleRow.addView(cancelButton, cancelParams);
        }
        animateDialogFromButton(snoozeDialog, originButton);
    }

    private void animateDialogFromButton(AlertDialog snoozeDialog, View originButton) {
        if (snoozeDialog.getWindow() != null) {
            snoozeDialog.getWindow().setWindowAnimations(0);
        }
        snoozeDialog.setOnDismissListener(ignored -> {
            if (snoozeDimOverlay != null) {
                android.view.ViewParent parent = snoozeDimOverlay.getParent();
                if (parent instanceof ViewGroup) {
                    ((ViewGroup) parent).removeView(snoozeDimOverlay);
                }
                snoozeDimOverlay = null;
            }
            originButton.animate().cancel();
            originButton.setAlpha(1f);
            originButton.setScaleX(1f);
            originButton.setScaleY(1f);
        });
        ViewGroup activityContent = findViewById(android.R.id.content);
        if (activityContent != null) {
            snoozeDimOverlay = new View(this);
            snoozeDimOverlay.setBackgroundColor(android.graphics.Color.BLACK);
            snoozeDimOverlay.setAlpha(0f);
            snoozeDimOverlay.setClickable(true);
            snoozeDimOverlay.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            activityContent.addView(snoozeDimOverlay,
                    new FrameLayout.LayoutParams(-1, -1));
            snoozeDimOverlay.animate()
                    .alpha(0.5f)
                    .setDuration(180)
                    .setInterpolator(EXPRESSIVE_DEFAULT_EFFECTS)
                    .start();
        }
        View decor = snoozeDialog.getWindow() == null
                ? null : snoozeDialog.getWindow().getDecorView();
        if (decor == null) return;
        decor.setAlpha(0f);
        decor.post(() -> {
            if (!snoozeDialog.isShowing() || decor.getWidth() == 0 || decor.getHeight() == 0) {
                return;
            }
            int[] originPosition = new int[2];
            int[] dialogPosition = new int[2];
            originButton.getLocationOnScreen(originPosition);
            decor.getLocationOnScreen(dialogPosition);
            float pivotX = originPosition[0] + originButton.getWidth() / 2f - dialogPosition[0];
            float pivotY = originPosition[1] + originButton.getHeight() / 2f - dialogPosition[1];
            decor.setPivotX(pivotX);
            decor.setPivotY(pivotY);
            decor.setScaleX(Math.max(0.1f, (float) originButton.getWidth() / decor.getWidth()));
            decor.setScaleY(Math.max(0.1f, (float) originButton.getHeight() / decor.getHeight()));
            decor.setAlpha(0f);
            decor.animate()
                    .scaleX(1f)
                    .scaleY(1f)
                    .alpha(1f)
                    .setDuration(550)
                    .setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL)
                    .start();
            originButton.animate()
                    .alpha(0f)
                    .setDuration(120)
                    .setInterpolator(EXPRESSIVE_DEFAULT_EFFECTS)
                    .start();
        });
    }

    private void closeSnoozeDialog(AlertDialog snoozeDialog, View originButton,
            Runnable afterClose) {
        if (snoozeDialogClosing || !snoozeDialog.isShowing()) return;
        snoozeDialogClosing = true;
        View decor = snoozeDialog.getWindow() == null
                ? null : snoozeDialog.getWindow().getDecorView();
        if (decor == null || decor.getWidth() == 0 || decor.getHeight() == 0) {
            snoozeDialog.dismiss();
            if (afterClose != null) afterClose.run();
            return;
        }
        int[] originPosition = new int[2];
        int[] dialogPosition = new int[2];
        originButton.getLocationOnScreen(originPosition);
        decor.getLocationOnScreen(dialogPosition);
        float pivotX = originPosition[0] + originButton.getWidth() / 2f - dialogPosition[0];
        float pivotY = originPosition[1] + originButton.getHeight() / 2f - dialogPosition[1];
        float targetScaleX = Math.max(0.1f, (float) originButton.getWidth() / decor.getWidth());
        float targetScaleY = Math.max(0.1f, (float) originButton.getHeight() / decor.getHeight());
        decor.animate().cancel();
        decor.setPivotX(pivotX);
        decor.setPivotY(pivotY);
        originButton.animate().cancel();
        originButton.setAlpha(0f);
        originButton.setScaleX(1f);
        originButton.setScaleY(1f);
        if (snoozeDimOverlay != null) {
            snoozeDimOverlay.animate().cancel();
            snoozeDimOverlay.animate()
                    .alpha(0f)
                    .setStartDelay(150)
                    .setDuration(100)
                    .setInterpolator(new android.view.animation.DecelerateInterpolator(1.8f))
                    .start();
        }
        decor.animate()
                .scaleX(targetScaleX)
                .scaleY(targetScaleY)
                .alpha(0f)
                .setDuration(250)
                .setInterpolator(new android.view.animation.DecelerateInterpolator(1.5f))
                .withEndAction(() -> {
                    decor.setScaleX(1f);
                    decor.setScaleY(1f);
                    decor.setAlpha(1f);
                    originButton.setAlpha(1f);
                    snoozeDialog.dismiss();
                    if (afterClose != null) afterClose.run();
                })
                .start();
        originButton.animate()
                .alpha(1f)
                .setDuration(220)
                .setInterpolator(EXPRESSIVE_DEFAULT_EFFECTS)
                .start();
    }

    private void addSlot(ArrayList<SnoozeChoice> choices,
            Calendar now, int hour, int label, String icon) {
        Calendar slot = (Calendar) now.clone();
        slot.set(Calendar.HOUR_OF_DAY, hour);
        slot.set(Calendar.MINUTE, 0);
        slot.set(Calendar.SECOND, 0);
        if (slot.getTimeInMillis() > now.getTimeInMillis()) {
            choices.add(new SnoozeChoice(getString(label, timeLabel(slot)),
                    slot.getTimeInMillis(), icon, false));
        }
    }

    private void addTomorrowSlot(ArrayList<SnoozeChoice> choices,
            Calendar tomorrow, int hour, int label, String icon) {
        Calendar slot = (Calendar) tomorrow.clone();
        slot.set(Calendar.HOUR_OF_DAY, hour);
        slot.set(Calendar.MINUTE, 0);
        slot.set(Calendar.SECOND, 0);
        choices.add(new SnoozeChoice(getString(label, timeLabel(slot)),
                slot.getTimeInMillis(), icon, false));
    }

    private static final class SnoozeChoice {
        final String label;
        final Long at;
        final String icon;
        final boolean header;
        final boolean selected;

        SnoozeChoice(String label, Long at, String icon, boolean selected) {
            this.label = label;
            this.at = at;
            this.icon = icon;
            this.header = false;
            this.selected = selected;
        }

        private SnoozeChoice(String label) {
            this.label = label;
            this.at = null;
            this.icon = "";
            this.header = true;
            this.selected = false;
        }

        static SnoozeChoice header(String label) { return new SnoozeChoice(label); }
    }

    private String timeLabel(Calendar calendar) {
        return android.text.format.DateFormat.getTimeFormat(this).format(calendar.getTime());
    }

    private String choiceTime(String label) {
        int start = label.lastIndexOf(" (");
        if (start < 0 || !label.endsWith(")")) return "";
        return label.substring(start + 2, label.length() - 1);
    }

    private String choiceTitle(String label) {
        int start = label.lastIndexOf(" (");
        return start < 0 || !label.endsWith(")") ? label : label.substring(0, start);
    }

    private void pickDateTime() {
        Calendar now = Calendar.getInstance();
        MaterialDatePicker<Long> datePicker = MaterialDatePicker.Builder.datePicker()
                .setTitleText(R.string.pick_date)
                .setSelection(MaterialDatePicker.todayInUtcMilliseconds())
                .build();
        datePicker.addOnPositiveButtonClickListener(selection -> {
            Calendar selectedDate = Calendar.getInstance(
                    java.util.TimeZone.getTimeZone("UTC"));
            selectedDate.setTimeInMillis(selection);
            MaterialTimePicker timePicker = new MaterialTimePicker.Builder()
                    .setTitleText(R.string.pick_time)
                    .setInputMode(MaterialTimePicker.INPUT_MODE_CLOCK)
                    .setTimeFormat(android.text.format.DateFormat.is24HourFormat(this)
                            ? TimeFormat.CLOCK_24H : TimeFormat.CLOCK_12H)
                    .setHour(now.get(Calendar.HOUR_OF_DAY))
                    .setMinute(now.get(Calendar.MINUTE))
                    .build();
            timePicker.addOnPositiveButtonClickListener(ignored -> {
                Calendar target = Calendar.getInstance();
                target.set(selectedDate.get(Calendar.YEAR), selectedDate.get(Calendar.MONTH),
                        selectedDate.get(Calendar.DAY_OF_MONTH), timePicker.getHour(),
                        timePicker.getMinute(), 0);
                target.set(Calendar.MILLISECOND, 0);
                snoozeAt(target.getTimeInMillis());
            });
            timePicker.show(getSupportFragmentManager(), "reminder_time_picker");
        });
        datePicker.show(getSupportFragmentManager(), "reminder_date_picker");
    }

    private void snoozeAt(long whenMillis) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
                && !reminders.canScheduleExactAlarms()) {
            pendingSnoozeAt = whenMillis;
            try {
                startActivity(new Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                        android.net.Uri.parse("package:" + getPackageName())));
            } catch (android.content.ActivityNotFoundException e) {
                pendingSnoozeAt = 0;
                Toast.makeText(this, R.string.save_error, Toast.LENGTH_SHORT).show();
            }
            return;
        }
        String text = input.getText().toString().trim();
        if (text.isEmpty()) {
            inputLayout.setError(getString(R.string.empty));
            return;
        }
        if (reminders.snooze(reminderId, text, whenMillis)) {
            showSnoozeConfirmation();
        } else {
            Toast.makeText(this, R.string.save_error, Toast.LENGTH_SHORT).show();
        }
    }

    private void showSnoozeConfirmation() {
        if (snoozeButton == null || snoozeButton.getWidth() == 0) {
            returnAfterConfirmation();
            return;
        }
        saveConfirmationPending = true;
        closing = true;
        snoozeButton.setEnabled(false);
        android.view.inputmethod.InputMethodManager keyboard =
                (android.view.inputmethod.InputMethodManager)
                        getSystemService(INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(snoozeButton.getWindowToken(), 0);
        int startWidth = snoozeButton.getWidth();
        android.widget.LinearLayout.LayoutParams buttonParams =
                (android.widget.LinearLayout.LayoutParams) snoozeButton.getLayoutParams();
        buttonParams.width = startWidth;
        buttonParams.weight = 0f;
        snoozeButton.setLayoutParams(buttonParams);
        snoozeButton.setText("");
        snoozeButton.setShapeAppearanceModel(buttonShape(dp(32), dp(32), dp(32), dp(32)));
        android.animation.ValueAnimator morph = android.animation.ValueAnimator.ofInt(
                startWidth, dp(64));
        morph.setDuration(190);
        morph.setInterpolator(EXPRESSIVE_DEFAULT_SPATIAL);
        morph.addUpdateListener(animation -> {
            buttonParams.width = (int) animation.getAnimatedValue();
            snoozeButton.setLayoutParams(buttonParams);
        });
        morph.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override
            public void onAnimationEnd(android.animation.Animator animation) {
                startSaveCircleJourney(snoozeButton);
            }
        });
        morph.start();
    }
}
