package projects.medicationtracker.Dialogs;

import android.app.Dialog;
import android.app.NotificationManager;
import android.content.Context;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import android.view.MenuItem;

import androidx.annotation.NonNull;
import androidx.fragment.app.DialogFragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import projects.medicationtracker.Helpers.DBHelper;
import projects.medicationtracker.Helpers.NativeDbHelper;
import projects.medicationtracker.Utils.NotificationUtils;
import projects.medicationtracker.R;
import projects.medicationtracker.Models.Medication;
import projects.medicationtracker.Workers.NotificationWorker;

import static projects.medicationtracker.Utils.NotificationUtils.MEDICATION_ID;

public class PauseResumeDialog extends DialogFragment {
    private final Medication medication;
    private DBHelper db;
    private NativeDbHelper nativeDb;
    private final MenuItem pauseButton;
    private final MenuItem resumeButton;

    public PauseResumeDialog(Medication medication, MenuItem pause_button, MenuItem resume_button) {
        this.medication = medication;
        pauseButton = pause_button;
        resumeButton = resume_button;
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(Bundle savedInstances) {
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(getActivity());

        db = new DBHelper(getActivity());
        nativeDb = new NativeDbHelper(getActivity());

        boolean isActive = db.isMedicationActive(medication);

        String title = isActive ?
                getString(R.string.pause_medication) : getString(R.string.resume_medication);
        String message = isActive ?
                getString(R.string.pause_message, medication.getName()) :
                getString(R.string.resume_message, medication.getName());

        builder.setTitle(title);
        builder.setMessage(message);

        builder.setPositiveButton(R.string.yes, (dialog, which) ->
        {
            db.pauseResumeMedication(medication, !isActive);
            db.close();

            if (isActive) {
                resumeButton.setVisible(true);
                pauseButton.setVisible(false);
                nativeDb.deleteNotificationByMedicationId(medication.getId());

                NotificationManager manager = (NotificationManager) getActivity().getSystemService(
                        Context.NOTIFICATION_SERVICE
                );
                StatusBarNotification[] openNotifications = manager.getActiveNotifications();

                for (StatusBarNotification notification : openNotifications) {
                    Bundle notificationExtras = notification.getNotification().extras;

                    if (notificationExtras != null
                            && notificationExtras.getLong(MEDICATION_ID, -1) == medication.getId()) {
                        manager.cancel(notification.getId());
                    }
                }

                NotificationWorker.ensureReminderSummaryState(getActivity(), manager);

                NotificationUtils.clearPendingNotifications(medication, getActivity());
            } else {
                resumeButton.setVisible(false);
                pauseButton.setVisible(true);

                if (NotificationUtils.canScheduleNotifications(medication, getActivity())) {
                    NotificationUtils.createNotifications(medication, getActivity());
                }
            }

            dismiss();
        });
        builder.setNegativeButton(R.string.no, (dialog, which) ->
        {
            db.close();
            dismiss();
        });

        return builder.create();
    }

    @Override
    public void onDestroyView() {
        if (db != null) {
            db.close();
        }
        super.onDestroyView();
    }
}
