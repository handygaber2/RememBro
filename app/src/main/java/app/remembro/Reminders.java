package app.remembro;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.drawable.Icon;
import android.net.Uri;
import android.media.AudioAttributes;
import android.provider.Settings;

import java.util.UUID;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

final class Reminders {
    static final String EDIT = "app.remembro.EDIT";
    static final String DONE = "app.remembro.DONE";
    static final String SNOOZE = "app.remembro.SNOOZE";
    static final String OPEN_LIST = "app.remembro.OPEN_LIST";
    private static final String CHANNEL = "reminders_default_v2";
    private static final String LEGACY_CHANNEL = "reminders_default";
    private static final String LEGACY_SNOOZE_CHANNEL = "reminders_snooze_alert";
    private static final String SNOOZE_CHANNEL = "reminders_snooze_alert_v2";
    private static final String GROUP = "app.remembro.REMINDERS";
    private static final int NOTIFICATION_ID = 1;

    private final Context context;
    private final NotificationManager notifications;
    private final SharedPreferences reminders;
    private final SharedPreferences orderPreferences;

    Reminders(Context context) {
        this.context = context;
        notifications = context.getSystemService(NotificationManager.class);
        reminders = context.getSharedPreferences("reminders", Context.MODE_PRIVATE);
        orderPreferences = context.getSharedPreferences("reminder_order", Context.MODE_PRIVATE);
    }

    List<String> orderedIds() {
        Set<String> storedIds = new LinkedHashSet<>();
        reminders.getAll().forEach((key, value) -> {
            if (value instanceof String) storedIds.add(key);
        });
        ArrayList<String> result = new ArrayList<>();
        String encoded = orderPreferences.getString("ids", "");
        if (!encoded.isEmpty()) {
            for (String id : encoded.split("\\n")) {
                if (storedIds.remove(id)) result.add(id);
            }
        }
        result.addAll(storedIds);
        return result;
    }

    void setOrder(List<String> ids) {
        StringBuilder encoded = new StringBuilder();
        for (String id : ids) {
            if (get(id) == null) continue;
            if (encoded.length() > 0) encoded.append('\n');
            encoded.append(id);
        }
        orderPreferences.edit().putString("ids", encoded.toString()).apply();
        refreshNotificationOrder();
    }

    String get(String id) {
        return reminders.getString(id, null);
    }

    boolean canNotify() {
        notifications.deleteNotificationChannel(LEGACY_SNOOZE_CHANNEL);
        notifications.deleteNotificationChannel(LEGACY_CHANNEL);
        NotificationChannel reminderChannel = new NotificationChannel(
                CHANNEL, context.getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_DEFAULT);
        reminderChannel.setSound(null, null);
        notifications.createNotificationChannel(reminderChannel);
        NotificationChannel snoozeChannel = new NotificationChannel(
                SNOOZE_CHANNEL, context.getString(R.string.snoozed_reminders_channel_name),
                NotificationManager.IMPORTANCE_DEFAULT);
        snoozeChannel.setSound(Settings.System.DEFAULT_NOTIFICATION_URI,
                new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build());
        snoozeChannel.enableVibration(true);
        notifications.createNotificationChannel(snoozeChannel);
        return notifications.areNotificationsEnabled()
                && notifications.getNotificationChannel(CHANNEL).getImportance()
                   != NotificationManager.IMPORTANCE_NONE;
    }

    boolean canScheduleExactAlarms() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) return true;
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        return alarms != null && alarms.canScheduleExactAlarms();
    }

    boolean save(String id, String text) {
        if (id == null) {
            id = UUID.randomUUID().toString();
        } else if (get(id) == null) {
            return false;
        }
        // Persist before posting so the notification can be restored after a reboot.
        if (!reminders.edit().putString(id, text).commit()) {
            return false;
        }
        ensureInOrder(id);
        refreshNotificationOrder();
        return true;
    }

    /** Store the reminder and hide its notification until [whenMillis]. */
    boolean snooze(String id, String text, long whenMillis) {
        if (id == null) {
            id = UUID.randomUUID().toString();
        } else if (get(id) == null) {
            return false;
        }
        // Persist before scheduling so the snooze survives a reboot.
        if (!reminders.edit().putString(id, text)
                .putLong("snoozedUntil:" + id, whenMillis).commit()) {
            return false;
        }
        ensureInOrder(id);
        scheduleAlarm(id, whenMillis);
        notifications.cancel(id, NOTIFICATION_ID);
        refreshNotificationOrder();
        return true;
    }

    /** Called when a snooze alarm fires: post the reminder again. */
    void wake(String id) {
        String text = get(id);
        if (text != null) {
            reminders.edit().remove("snoozedUntil:" + id).commit();
            if (canNotify()) {
                refreshNotificationOrder(id);
            }
        }
    }

    private void scheduleAlarm(String id, long whenMillis) {
        AlarmManager alarms = (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarms == null) {
            return;
        }
        PendingIntent alarm = PendingIntent.getBroadcast(context, id.hashCode(),
                new Intent(context, ReminderReceiver.class)
                        .setAction(SNOOZE).setData(uriFor(id)),
                PendingIntent.FLAG_IMMUTABLE);
        try {
            alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, whenMillis, alarm);
        } catch (SecurityException e) {
            // Without SCHEDULE_EXACT_ALARM fall back to an inexact alarm.
            alarms.set(AlarmManager.RTC_WAKEUP, whenMillis, alarm);
        }
    }

    boolean done(String id) {
        // Remove the stored reminder before canceling its notification.
        if (!reminders.edit().remove(id).remove("snoozedUntil:" + id).commit()) {
            return false;
        }
        notifications.cancel(id, NOTIFICATION_ID);
        refreshNotificationOrder();
        return true;
    }

    void restore() {
        reminders.getAll().forEach((key, value) -> {
            if (!(value instanceof String)) {
                return;
            }
            long until = reminders.getLong("snoozedUntil:" + key, 0);
            if (until == 0 || until <= System.currentTimeMillis()) {
                if (canNotify()) {
                    ensureInOrder(key);
                }
            } else {
                // Still snoozed after a reboot: re-arm the alarm.
                scheduleAlarm(key, until);
            }
        });
        if (canNotify()) refreshNotificationOrder();
    }

    private void ensureInOrder(String id) {
        List<String> ids = orderedIds();
        if (!ids.contains(id)) {
            ids.add(id);
            setOrder(ids);
        }
    }

    private void refreshNotificationOrder() {
        refreshNotificationOrder(null);
    }

    private void refreshNotificationOrder(String alertId) {
        if (!canNotify()) return;
        List<String> ids = orderedIds();
        int activeCount = 0;
        for (String id : ids) {
            String text = get(id);
            long until = reminders.getLong("snoozedUntil:" + id, 0);
            if (text == null || until > System.currentTimeMillis()) continue;
            post(id, text, activeCount++, id.equals(alertId) ? SNOOZE_CHANNEL : CHANNEL);
        }
        if (activeCount == 0) {
            notifications.cancel("reminders-summary", NOTIFICATION_ID);
            return;
        }
        Notification.InboxStyle inbox = new Notification.InboxStyle();
        for (String id : ids) {
            String text = get(id);
            long until = reminders.getLong("snoozedUntil:" + id, 0);
            if (text != null && until <= System.currentTimeMillis()) inbox.addLine(text);
        }
        Intent openList = new Intent(context, ReminderActivity.class).setAction(OPEN_LIST);
        PendingIntent openReminderList = PendingIntent.getActivity(
                context, 1, openList,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification summary = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_reminder)
                .setContentTitle(context.getString(R.string.reminders))
                .setContentText(context.getResources().getQuantityString(
                        R.plurals.reminder_count, activeCount, activeCount))
                .setStyle(inbox.setSummaryText(context.getResources().getQuantityString(
                        R.plurals.reminder_count, activeCount, activeCount)))
                .setContentIntent(openReminderList)
                .setGroup(GROUP)
                .setGroupAlertBehavior(Notification.GROUP_ALERT_CHILDREN)
                .setGroupSummary(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setLocalOnly(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .build();
        notifications.notify("reminders-summary", NOTIFICATION_ID, summary);
    }

    static String idFrom(Intent intent) {
        Uri data = intent.getData();
        if (data == null || !"remember".equals(data.getScheme())
                || !"reminder".equals(data.getAuthority())) {
            return null;
        }
        return data.getLastPathSegment();
    }

    static Uri uriFor(String id) {
        return new Uri.Builder().scheme("remember").authority("reminder")
                .appendPath(id).build();
    }

    private void post(String id, String text, int order, String channel) {
        Uri data = uriFor(id);
        Intent edit = new Intent(context, ReminderActivity.class).setAction(EDIT).setData(data);
        Intent done = new Intent(context, ReminderReceiver.class).setAction(DONE).setData(data);
        PendingIntent openEditor = PendingIntent.getActivity(
                context, 0, edit, PendingIntent.FLAG_IMMUTABLE);
        PendingIntent finishReminder = PendingIntent.getBroadcast(
                context, 0, done, PendingIntent.FLAG_IMMUTABLE);
        PendingIntent deleteReminder = PendingIntent.getBroadcast(
                context, 2, done, PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(context, channel)
                .setSmallIcon(R.drawable.ic_reminder)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(openEditor)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setLocalOnly(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setGroup(GROUP)
                .setGroupAlertBehavior(Notification.GROUP_ALERT_CHILDREN)
                .setSortKey(String.format(java.util.Locale.ROOT, "%08d", order))
                // Swiping the notification away marks the reminder done.
                .setDeleteIntent(deleteReminder)
                .addAction(new Notification.Action.Builder((Icon) null,
                        context.getString(R.string.edit), openEditor).build())
                .addAction(new Notification.Action.Builder((Icon) null,
                        context.getString(R.string.done), finishReminder).build())
                .build();
        notifications.notify(id, NOTIFICATION_ID, notification);
    }
}
