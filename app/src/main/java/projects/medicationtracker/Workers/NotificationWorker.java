package projects.medicationtracker.Workers;

import static android.os.Build.VERSION.SDK_INT;
import static projects.medicationtracker.Utils.NotificationUtils.MED_REMINDER_CHANNEL_ID;
import static projects.medicationtracker.Utils.NotificationUtils.DOSE_TIME;
import static projects.medicationtracker.Utils.NotificationUtils.GROUP_KEY;
import static projects.medicationtracker.Utils.NotificationUtils.MEDICATION_ID;
import static projects.medicationtracker.Utils.NotificationUtils.MESSAGE;
import static projects.medicationtracker.Utils.NotificationUtils.NOTIFICATION_ID;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.TaskStackBuilder;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.Arrays;

import projects.medicationtracker.Helpers.NativeDbHelper;
import projects.medicationtracker.MainActivity;
import projects.medicationtracker.Models.Medication;
import projects.medicationtracker.R;
import projects.medicationtracker.Receivers.EventReceiver;

public class NotificationWorker extends Worker {
    private final Context context;
    private NotificationManager notificationManager;
    public static final int SUMMARY_ID = Integer.MAX_VALUE;
    public static String MARK_AS_TAKEN_ACTION = "markSingleAsTaken";
    public static String SNOOZE_ACTION = "snooze15";
    public static String TAKE_ALL_ACTION = "markAllAsTaken";
    public static String DISMISSED_ACTION = "dismissed";

    public NotificationWorker(Context context, WorkerParameters params) {
        super(context, params);

        this.context = context;
    }

    @SuppressLint("RestrictedApi")
    @NonNull
    @Override
    public Result doWork() {
        notificationManager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        final String message = getInputData().getString(MESSAGE);
        final String doseTime = getInputData().getString(DOSE_TIME);
        final long notificationId = getInputData().getLong(
                NOTIFICATION_ID, (int) System.currentTimeMillis()
        );
        final long medId = getInputData().getLong(MEDICATION_ID, -1);
        final StatusBarNotification[] openNotes = notificationManager.getActiveNotifications();
        final NativeDbHelper db = new NativeDbHelper(context);
        final Medication med = db.getMedicationById(medId);

        if (!projects.medicationtracker.Utils.NotificationUtils.canScheduleNotifications(med, context)) {
            db.deleteNotification(notificationId);

            return Result.success();
        }

        try {
            Notification notification = createNotification(
                    context, notificationManager, message, doseTime, notificationId, medId
            );

            // Only fire notification if no other active notification has the same ID
            if (Arrays.stream(openNotes).noneMatch(n -> n.getId() == notificationId)) {
                String doseTimeDb = doseTime.replace("T", " ") + ":00";

                projects.medicationtracker.Models.Notification alert
                        = new projects.medicationtracker.Models.Notification(
                        -1, medId, notificationId, doseTimeDb
                );

                db.stashNotification(alert);
                notificationManager.notify((int) notificationId, notification);
            }

            ensureReminderSummaryState(context, notificationManager);
        } catch (Exception e) {
            Log.e("NotificationWorker:CreateNotification", e.getMessage());

            return Result.failure();
        }

        return Result.success();
    }

    public static void ensureReminderSummaryState(Context context, NotificationManager notificationManager) {
        ensureReminderSummaryState(context, notificationManager, java.util.Collections.emptySet());
    }

    /**
     * @param excludedNotificationIds IDs of notifications that were just cancelled by the
     *                                caller (e.g. EventReceiver's takeAll()) and must be
     *                                treated as gone even if the system hasn't yet reflected
     *                                that in getActiveNotifications().
     */
    public static void ensureReminderSummaryState(
            Context context,
            NotificationManager notificationManager,
            java.util.Set<Integer> excludedNotificationIds
    ) {
        StatusBarNotification[] reminderChildren = Arrays.stream(
                notificationManager.getActiveNotifications()
        ).filter(
                n -> n.getId() != SUMMARY_ID
                        && !excludedNotificationIds.contains(n.getId())
                        && n.getNotification().getChannelId().equals(MED_REMINDER_CHANNEL_ID)
                        && GROUP_KEY.equals(n.getNotification().getGroup())
        ).toArray(StatusBarNotification[]::new);

        boolean summaryExists = Arrays.stream(notificationManager.getActiveNotifications()).anyMatch(
                n -> n.getId() == SUMMARY_ID
                        && n.getNotification().getChannelId().equals(MED_REMINDER_CHANNEL_ID)
                        && GROUP_KEY.equals(n.getNotification().getGroup())
        );

        boolean showTakeAll = reminderChildren.length > 1;

        for (StatusBarNotification sbn : reminderChildren) {
            boolean hasTakeAll = sbn.getNotification().actions != null && Arrays.stream(sbn.getNotification().actions)
                    .anyMatch(a -> a.title != null && a.title.equals(context.getString(R.string.take_all)));

            if (hasTakeAll != showTakeAll) {
                Bundle extras = sbn.getNotification().extras;
                long medId = extras.getLong(MEDICATION_ID);
                long notificationId = extras.getLong(NOTIFICATION_ID);
                String doseTime = extras.getString(DOSE_TIME);
                String message = extras.getString(MESSAGE);

                if (message != null && doseTime != null) {
                    Notification updatedNote = createNotification(
                            context, notificationManager, message, doseTime, notificationId, medId
                    );

                    notificationManager.notify((int) notificationId, updatedNote);
                }
            }
        }

        if (reminderChildren.length > 1 && !summaryExists) {
            Notification notificationSummary = new NotificationCompat.Builder(context, MED_REMINDER_CHANNEL_ID)
                    .setContentTitle(context.getString(R.string.app_name))
                    .setContentText(context.getString(R.string.my_medications))
                    .setSmallIcon(R.drawable.pill)
                    .setGroup(GROUP_KEY)
                    .setSilent(true)
                    .setGroupAlertBehavior(NotificationCompat.GROUP_ALERT_CHILDREN)
                    .setGroupSummary(true)
                    .setAutoCancel(true)
                    .build();

            notificationManager.notify(SUMMARY_ID, notificationSummary);
        } else if (reminderChildren.length == 0 && summaryExists) {
            notificationManager.cancel(SUMMARY_ID);
        }
    }

    public static Notification createNotification(
            Context context,
            NotificationManager notificationManager,
            String message,
            String doseTime,
            long notificationId,
            long medId
    ) {
        Intent markTakenIntent = new Intent(context, EventReceiver.class);
        Intent snoozeIntent = new Intent(context, EventReceiver.class);
        Intent deletedIntent = new Intent(context, EventReceiver.class);

        markTakenIntent.removeExtra(DOSE_TIME);

        markTakenIntent.setAction(MARK_AS_TAKEN_ACTION);
        markTakenIntent.putExtra(MEDICATION_ID, medId);
        markTakenIntent.putExtra(NOTIFICATION_ID, notificationId);
        markTakenIntent.putExtra(DOSE_TIME, doseTime);

        snoozeIntent.setAction(SNOOZE_ACTION);
        snoozeIntent.putExtra(MEDICATION_ID, medId);
        snoozeIntent.putExtra(NOTIFICATION_ID, notificationId);
        snoozeIntent.putExtra(DOSE_TIME, doseTime);

        deletedIntent.setAction(DISMISSED_ACTION);
        deletedIntent.putExtra(MEDICATION_ID, medId);
        deletedIntent.putExtra(NOTIFICATION_ID, notificationId);
        deletedIntent.putExtra(DOSE_TIME, doseTime);

        // PendingIntent identity is request code + intent action/data/type/class/categories;
        // extras are NOT part of it. The notification ID is used as the request code so each
        // reminder's buttons keep their own extras instead of sharing one PendingIntent whose
        // extras FLAG_UPDATE_CURRENT would overwrite with the last-built reminder's values.
        PendingIntent markAsTakenPendingIntent =
                PendingIntent.getBroadcast(
                        context,
                        (int) notificationId,
                        markTakenIntent,
                        SDK_INT >= Build.VERSION_CODES.S ?
                                PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
                                : PendingIntent.FLAG_UPDATE_CURRENT
                );

        PendingIntent snoozePendingIntent =
                PendingIntent.getBroadcast(
                        context,
                        (int) notificationId,
                        snoozeIntent,
                        SDK_INT >= Build.VERSION_CODES.S ?
                                PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
                                : PendingIntent.FLAG_UPDATE_CURRENT
                );

        PendingIntent deleteIntent =
                PendingIntent.getBroadcast(
                        context,
                        (int) notificationId,
                        deletedIntent,
                        SDK_INT >= Build.VERSION_CODES.S ?
                                PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
                                : PendingIntent.FLAG_UPDATE_CURRENT
                );

        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(context, MED_REMINDER_CHANNEL_ID)
                        .setContentTitle(context.getString(R.string.app_name))
                        .setContentText(message)
                        .setSmallIcon(R.drawable.pill)
                        .setGroup(GROUP_KEY)
                        .setAutoCancel(false)
                        .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                        .setStyle(new NotificationCompat.BigTextStyle())
                        .addAction(
                                0,
                                context.getString(R.string.mark_as_taken),
                                markAsTakenPendingIntent
                        )
                        .addAction(
                                0,
                                context.getString(R.string.snooze_message),
                                snoozePendingIntent
                        )
                        .setDeleteIntent(deleteIntent);

        Bundle extras = new Bundle();
        extras.putLong(MEDICATION_ID, medId);
        extras.putLong(NOTIFICATION_ID, notificationId);
        extras.putString(DOSE_TIME, doseTime);
        extras.putString(MESSAGE, message);
        builder.addExtras(extras);

        long activeReminderChildren = Arrays.stream(notificationManager.getActiveNotifications())
                .filter(n -> n.getId() != SUMMARY_ID
                        && n.getId() != (int) notificationId
                        && n.getNotification().getChannelId().equals(MED_REMINDER_CHANNEL_ID)
                        && GROUP_KEY.equals(n.getNotification().getGroup()))
                .count();

        if (activeReminderChildren >= 1) {
            builder.addAction(
                    0,
                    context.getString(R.string.take_all),
                    createTakeAllIntent(context, medId, notificationId, doseTime)
            );
        }

        Intent resIntent = new Intent(context, MainActivity.class);

        TaskStackBuilder stackBuilder = TaskStackBuilder.create(context);
        stackBuilder.addParentStack(MainActivity.class);
        stackBuilder.addNextIntent(resIntent);

        PendingIntent resPendingIntent =
                stackBuilder.getPendingIntent(
                        0,
                        SDK_INT >= Build.VERSION_CODES.S ?
                                PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
                                : PendingIntent.FLAG_UPDATE_CURRENT
                );
        builder.setContentIntent(resPendingIntent);

        return builder.build();
    }

    private static PendingIntent createTakeAllIntent(Context context, long medId, long notificationId, String doseTime) {
        Intent takeAllIntent = new Intent(context, EventReceiver.class);

        takeAllIntent.setAction(TAKE_ALL_ACTION);
        takeAllIntent.putExtra(MEDICATION_ID, medId);
        takeAllIntent.putExtra(NOTIFICATION_ID, notificationId);
        takeAllIntent.putExtra(DOSE_TIME, doseTime);

        return PendingIntent.getBroadcast(
                context,
                (int) notificationId,
                takeAllIntent,
                SDK_INT >= Build.VERSION_CODES.S ?
                        PendingIntent.FLAG_MUTABLE | PendingIntent.FLAG_UPDATE_CURRENT
                        : PendingIntent.FLAG_UPDATE_CURRENT
        );
    }
}
