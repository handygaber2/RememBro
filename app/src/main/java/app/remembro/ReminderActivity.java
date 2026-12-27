package app.remembro;

import android.Manifest;
import android.app.Activity;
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
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.ListAdapter;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Locale;

public final class ReminderActivity extends AppCompatActivity {
    private static final int NOTIFICATION_REQUEST = 1;
    private static final int MAX_LENGTH = 1000;

    private Reminders reminders;
    private AlertDialog dialog;
    private EditText input;
    private String reminderId;
    private boolean permissionRequested;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        reminders = new Reminders(this);
        boolean editing = Reminders.EDIT.equals(getIntent().getAction());
        reminderId = editing ? Reminders.idFrom(getIntent()) : null;
        String existing = reminderId == null ? null : reminders.get(reminderId);
        if (editing && existing == null) {
            finish();
            return;
        }

        permissionRequested = state != null && state.getBoolean("permissionRequested");
        AlertDialog.Builder builder = new MaterialAlertDialogBuilder(this,
                R.style.DialogButtonsOverlay)
                .setTitle(editing ? R.string.edit_title : R.string.new_title)
                .setPositiveButton(R.string.save, null)
                .setNegativeButton(R.string.snooze, null)
                .setNeutralButton(R.string.settings, null)
                .setOnDismissListener(ignored -> finish());
        FrameLayout body = new FrameLayout(builder.getContext());
        int inset = Math.round(24 * getResources().getDisplayMetrics().density);
        body.setPaddingRelative(inset, 0, inset, 0);
        input = new EditText(builder.getContext());
        input.setHint(R.string.hint);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        input.setMaxLines(5);
        input.setFilters(new InputFilter[] { new InputFilter.LengthFilter(MAX_LENGTH) });
        input.setText(state == null ? existing : state.getString("draft"));
        input.setSelection(input.length());
        body.addView(input, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT));

        dialog = builder.setView(body).create();
        dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        input.requestFocus();
        dialog.show();
        // Save is a filled Material3 button via the theme overlay above.
        View saveButton = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        addButtonIcon((TextView) saveButton, R.drawable.ic_check);
        // Give Save some breathing room from Snooze.
        LinearLayout.LayoutParams saveParams =
                (LinearLayout.LayoutParams) saveButton.getLayoutParams();
        saveParams.setMargins(Math.round(16 * getResources().getDisplayMetrics().density),
                0, 0, 0);
        saveButton.setLayoutParams(saveParams);
        saveButton.setOnClickListener(ignored -> save());
        TextView snoozeButton = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        addButtonIcon(snoozeButton, R.drawable.ic_snooze);
        snoozeButton.setOnClickListener(ignored -> showSnoozeMenu());
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(ignored -> openSettings());
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(View.GONE);
        if (state != null && state.getBoolean("showSettings")) {
            showSettings();
        }
    }

    private void addButtonIcon(TextView button, int drawableId) {
        android.graphics.drawable.Drawable icon = getDrawable(drawableId);
        if (icon != null) {
            icon.setTintList(button.getTextColors());
            button.setCompoundDrawablesWithIntrinsicBounds(icon, null, null, null);
            button.setCompoundDrawablePadding(Math.round(8 * getResources().getDisplayMetrics().density));
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (dialog != null && dialog.getButton(AlertDialog.BUTTON_NEUTRAL).isShown()
                && reminders.canNotify()) {
            input.setError(null);
            dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(View.GONE);
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        if (input != null) {
            state.putString("draft", input.getText().toString());
            state.putBoolean("permissionRequested", permissionRequested);
            state.putBoolean("showSettings",
                    dialog.getButton(AlertDialog.BUTTON_NEUTRAL).getVisibility() == View.VISIBLE);
        }
    }

    @Override
    protected void onDestroy() {
        if (dialog != null) {
            dialog.setOnDismissListener(null);
            dialog.dismiss();
        }
        super.onDestroy();
    }

    private void save() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) {
            input.setError(getString(R.string.empty));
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
            dialog.dismiss();
        } else if (reminders.save(reminderId, text)) {
            dialog.dismiss();
        } else {
            Toast.makeText(this, R.string.save_error, Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == NOTIFICATION_REQUEST && dialog != null && dialog.isShowing()) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                reminders.restore();
                save();
            } else {
                showSettings();
            }
        }
    }

    private void showSettings() {
        input.setError(getString(R.string.disabled));
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setVisibility(View.VISIBLE);
    }

    private void openSettings() {
        startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()));
    }

    private void showSnoozeMenu() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) {
            input.setError(getString(R.string.empty));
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
        return new SimpleDateFormat("HH:mm", Locale.getDefault()).format(calendar.getTime());
    }

    private void pickDateTime() {
        Calendar now = Calendar.getInstance();
        new DatePickerDialog(this, (view, year, month, day) ->
                new TimePickerDialog(this, (view2, hour, minute) -> {
                    Calendar target = Calendar.getInstance();
                    target.set(year, month, day, hour, minute, 0);
                    target.set(Calendar.MILLISECOND, 0);
                    snoozeAt(target.getTimeInMillis());
                }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true).show(),
                now.get(Calendar.YEAR), now.get(Calendar.MONTH),
                now.get(Calendar.DAY_OF_MONTH)).show();
    }

    private void snoozeAt(long whenMillis) {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) {
            input.setError(getString(R.string.empty));
            return;
        }
        if (reminders.snooze(reminderId, text, whenMillis)) {
            dialog.dismiss();
        } else {
            Toast.makeText(this, R.string.save_error, Toast.LENGTH_SHORT).show();
        }
    }
}
