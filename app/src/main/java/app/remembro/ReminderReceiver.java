package app.remembro;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.widget.Toast;

public final class ReminderReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        Reminders reminders = new Reminders(context);
        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            reminders.restore();
        } else if (Reminders.DONE.equals(intent.getAction())) {
            String id = Reminders.idFrom(intent);
            if (id != null && !reminders.done(id)) {
                Toast.makeText(context, R.string.done_error, Toast.LENGTH_SHORT).show();
            }
        } else if (Reminders.SNOOZE.equals(intent.getAction())) {
            String id = Reminders.idFrom(intent);
            if (id != null) {
                reminders.wake(id);
            }
        }
    }
}
