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

import java.util.UUID;

final class Reminders {
    static final String EDIT = "app.remembro.EDIT";
    static final String DONE = "app.remembro.DONE";
    static final String SNOOZE = "app.remembro.SNOOZE";
    private static final String CHANNEL = "reminders_default";
    private static final int NOTIFICATION_ID = 1;

    private final Context context;
    private final NotificationManager notifications;
    private final SharedPreferences reminders;

    Reminders(Context context) {
        this.context = context;
        notifications = context.getSystemService(NotificationManager.class);
        reminders = context.getSharedPreferences("reminders", Context.MODE_PRIVATE);
    }

    String get(String id) {
        return reminders.getString(id, null);
    }

    boolean canNotify() {
        notifications.createNotificationChannel(new NotificationChannel(
                CHANNEL, context.getString(R.string.channel_name),
                NotificationManager.IMPORTANCE_DEFAULT));
        return notifications.areNotificationsEnabled()
                && notifications.getNotificationChannel(CHANNEL).getImportance()
                   != NotificationManager.IMPORTANCE_NONE;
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
        post(id, text);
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
        scheduleAlarm(id, whenMillis);
        notifications.cancel(id, NOTIFICATION_ID);
        return true;
    }

    /** Called when a snooze alarm fires: post the reminder again. */
    void wake(String id) {
        String text = get(id);
        if (text != null) {
            reminders.edit().remove("snoozedUntil:" + id).commit();
            if (canNotify()) {
                post(id, text);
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
                    post(key, (String) value);
                }
            } else {
                // Still snoozed after a reboot: re-arm the alarm.
                scheduleAlarm(key, until);
            }
        });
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

    private void post(String id, String text) {
        Uri data = uriFor(id);
        Intent edit = new Intent(context, ReminderActivity.class).setAction(EDIT).setData(data);
        Intent done = new Intent(context, ReminderReceiver.class).setAction(DONE).setData(data);
        PendingIntent openEditor = PendingIntent.getActivity(
                context, 0, edit, PendingIntent.FLAG_IMMUTABLE);
        PendingIntent finishReminder = PendingIntent.getBroadcast(
                context, 0, done, PendingIntent.FLAG_IMMUTABLE);
        PendingIntent deleteReminder = PendingIntent.getBroadcast(
                context, 2, done, PendingIntent.FLAG_IMMUTABLE);
        Notification notification = new Notification.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.ic_reminder)
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(openEditor)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setLocalOnly(true)
                .setVisibility(Notification.VISIBILITY_PRIVATE)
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
