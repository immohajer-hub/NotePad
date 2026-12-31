package com.notepadclassic.app;

import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import org.json.JSONArray;
import org.json.JSONObject;

/** Shows the reminder notification of a task, and re-creates alarms after a phone restart. */
public class TaskReceiver extends BroadcastReceiver {
    static final String ACTION = "com.notepadclassic.app.TASK_ALARM";
    static final String CHANNEL = "tasks";

    @Override
    public void onReceive(Context c, Intent i) {
        if (Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())) {
            rescheduleAll(c);
            return;
        }
        long id = i.getLongExtra("id", 0);
        String text = i.getStringExtra("text");
        if (text == null) text = "";
        NotificationManager nm = (NotificationManager) c.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (Build.VERSION.SDK_INT >= 26) {
            NotificationChannel ch = new NotificationChannel(CHANNEL,
                    c.getString(R.string.tasks_title), NotificationManager.IMPORTANCE_HIGH);
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(c, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, code(id), open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        Notification.Builder b = Build.VERSION.SDK_INT >= 26
                ? new Notification.Builder(c, CHANNEL) : new Notification.Builder(c);
        b.setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle(c.getString(R.string.task_notif_title))
                .setContentText(text)
                .setStyle(new Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true);
        if (Build.VERSION.SDK_INT < 26) b.setPriority(Notification.PRIORITY_HIGH);
        try {
            nm.notify(code(id), b.build());
        } catch (Exception ignored) {
        }
    }

    static int code(long id) {
        return (int) (id ^ (id >>> 32));
    }

    private static PendingIntent alarmIntent(Context c, long id, String text) {
        Intent in = new Intent(c, TaskReceiver.class);
        in.setAction(ACTION);
        in.setData(Uri.parse("task://" + id));
        in.putExtra("id", id);
        in.putExtra("text", text);
        return PendingIntent.getBroadcast(c, code(id), in,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    static void schedule(Context c, long id, String text, long when) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null || when <= System.currentTimeMillis()) return;
        PendingIntent p = alarmIntent(c, id, text);
        try {
            if (Build.VERSION.SDK_INT >= 31 && !am.canScheduleExactAlarms()) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
            } else if (Build.VERSION.SDK_INT >= 23) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, when, p);
            } else {
                am.setExact(AlarmManager.RTC_WAKEUP, when, p);
            }
        } catch (SecurityException e) {
            am.set(AlarmManager.RTC_WAKEUP, when, p);
        }
    }

    static void cancel(Context c, long id) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        am.cancel(alarmIntent(c, id, ""));
    }

    static void rescheduleAll(Context c) {
        try {
            String s = c.getSharedPreferences("notepad", Context.MODE_PRIVATE).getString("tasks", "[]");
            JSONArray a = new JSONArray(s);
            for (int k = 0; k < a.length(); k++) {
                JSONObject o = a.getJSONObject(k);
                if (!o.optBoolean("done") && o.optLong("remind") > System.currentTimeMillis()) {
                    schedule(c, o.getLong("id"), o.optString("text"), o.getLong("remind"));
                }
            }
        } catch (Exception ignored) {
        }
    }
}
