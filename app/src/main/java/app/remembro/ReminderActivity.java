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
        int outline = themeColor(com.google.android.material.R.attr.colorOutline);
        int primary = themeColor(androidx.appcompat.R.attr.colorPrimary);
        int onPrimary = themeColor(com.google.android.material.R.attr.colorOnPrimary);
        int strokeWidth = dp(1);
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
        mainCard.setRadius(dp(28));
        mainCard.setCardElevation(0);
        mainCard.setCardBackgroundColor(surface);
        mainCard.setStrokeWidth(strokeWidth);
        mainCard.setStrokeColor(android.content.res.ColorStateList.valueOf(outline));
        mainCard.setRippleColor(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.TRANSPARENT));
        mainCard.setClickable(true);
        mainCard.setOnClickListener(ignored -> { });
        android.widget.LinearLayout content = new android.widget.LinearLayout(this);
        content.setOrientation(android.widget.LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(24), dp(20), dp(24));
        mainCard.addView(content);

        android.widget.LinearLayout headingRow = new android.widget.LinearLayout(this);
        headingRow.setGravity(android.view.Gravity.CENTER_VERTICAL);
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
        listCircle.setRadius(dp(24));
        listCircle.setCardElevation(0);
        listCircle.setCardBackgroundColor(surface);
        listCircle.setStrokeWidth(strokeWidth);
        listCircle.setStrokeColor(android.content.res.ColorStateList.valueOf(outline));
        mainMenuIcon = new ImageView(this);
        mainMenuIcon.setImageResource(R.drawable.ic_list);
        mainMenuIcon.setColorFilter(onSurface);
        listCircle.addView(mainMenuIcon, new FrameLayout.LayoutParams(dp(24), dp(24),
                android.view.Gravity.CENTER));
        mainMenuButton.addView(listCircle, new FrameLayout.LayoutParams(-1, -1));
        headingRow.addView(mainMenuButton, new android.widget.LinearLayout.LayoutParams(dp(48), dp(48)));
        content.addView(headingRow);

        android.widget.LinearLayout.LayoutParams fieldParams =
                new android.widget.LinearLayout.LayoutParams(-1, -2);
        fieldParams.topMargin = dp(24);
        inputLayout = new TextInputLayout(this);
        inputLayout.setHintEnabled(false);
        inputLayout.setBoxBackgroundMode(TextInputLayout.BOX_BACKGROUND_OUTLINE);
        inputLayout.setBoxBackgroundColor(surface);
        inputLayout.setBoxCornerRadii(dp(24), dp(24), dp(24), dp(24));
        inputLayout.setBoxStrokeWidth(strokeWidth);
        inputLayout.setBoxStrokeWidthFocused(strokeWidth);
        inputLayout.setBoxStrokeColor(outline);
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
        snoozeButton.setStrokeColor(android.content.res.ColorStateList.valueOf(outline));
        snoozeButton.setStrokeWidth(strokeWidth);
        snoozeButton.setRippleColor(android.content.res.ColorStateList.valueOf(
                android.graphics.Color.TRANSPARENT));
        snoozeButton.setCornerRadius(dp(24));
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
        int onSurface = themeColor(com.google.android.material.R.attr.colorOnSurface);
        int outline = themeColor(com.google.android.material.R.attr.colorOutline);
        int strokeWidth = dp(1);
        MaterialCardView page = new MaterialCardView(this);
        page.setRadius(dp(28));
        page.setCardElevation(0);
        page.setCardBackgroundColor(surface);
        page.setStrokeWidth(strokeWidth);
        page.setStrokeColor(android.content.res.ColorStateList.valueOf(outline));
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
                this::showMainScreen, surface, onSurface, outline, strokeWidth),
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

        int count = 0;
        for (java.util.Map.Entry<String, ?> entry : stored.entrySet()) {
            if (!(entry.getValue() instanceof String)) continue;
            count++;
            String id = entry.getKey();
            String text = (String) entry.getValue();
            MaterialCardView row = new MaterialCardView(this);
            row.setRadius(dp(24));
            row.setCardElevation(0);
            row.setCardBackgroundColor(surface);
            row.setStrokeWidth(strokeWidth);
            row.setStrokeColor(android.content.res.ColorStateList.valueOf(outline));
            android.widget.LinearLayout.LayoutParams rowParams =
                    new android.widget.LinearLayout.LayoutParams(-1, -2);
            rowParams.bottomMargin = dp(12);
            rows.addView(row, rowParams);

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
                snoozed.setCompoundDrawablesWithIntrinsicBounds(R.drawable.ic_snooze, 0, 0, 0);
                android.graphics.drawable.Drawable snoozeIcon = snoozed.getCompoundDrawables()[0];
                if (snoozeIcon != null) snoozeIcon.setTint(onSurface);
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
            }, surface, onSurface, outline, strokeWidth),
                    new android.widget.LinearLayout.LayoutParams(dp(48), dp(48)));
            android.widget.LinearLayout.LayoutParams deleteParams =
                    new android.widget.LinearLayout.LayoutParams(dp(48), dp(48));
            deleteParams.leftMargin = dp(12);
            actions.addView(makeIconButton(R.drawable.ic_delete, getString(R.string.delete), () -> {
                if (reminders.done(id)) showReminderList();
                else Toast.makeText(this, R.string.done_error, Toast.LENGTH_SHORT).show();
            }, surface, onSurface, outline, strokeWidth), deleteParams);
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

    private FrameLayout makeIconButton(int iconId, String description, Runnable action,
            int surface, int onSurface, int outline, int strokeWidth) {
        FrameLayout button = new FrameLayout(this);
        button.setContentDescription(description);
        button.setClickable(true);
        button.setFocusable(true);
        button.setOnClickListener(ignored -> action.run());
        MaterialCardView circle = new MaterialCardView(this);
        circle.setRadius(dp(24));
        circle.setCardElevation(0);
        circle.setCardBackgroundColor(surface);
        circle.setStrokeWidth(strokeWidth);
        circle.setStrokeColor(android.content.res.ColorStateList.valueOf(outline));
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
        // Match the option text to the title colour, which adapts to light/dark.
        TextView title = snoozeDialog.findViewById(com.google.android.material.R.id.alertTitle);
        ListView list = snoozeDialog.findViewById(androidx.appcompat.R.id.select_dialog_listview);
        if (list != null && title != null && list.getAdapter() != null) {
            final int titleColor = title.getTextColors().getDefaultColor();
            // The title's inset lives on its container, not the title view itself.
            View titleBar = title.getParent() instanceof View ? (View) title.getParent() : title;
            final int titleInset = titleBar.getPaddingLeft();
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
                        item.setTextColor(titleColor);
                        // Align the text with the title's inset.
                        item.setPadding(titleInset, item.getPaddingTop(),
                                item.getPaddingRight(), item.getPaddingBottom());
                    }
                    return view;
                }
            });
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
