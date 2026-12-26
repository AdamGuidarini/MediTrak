package projects.medicationtracker;

import static android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM;
import static projects.medicationtracker.Fragments.MedicationScheduleFragment.DAY_IN_CURRENT_WEEK;
import static projects.medicationtracker.Fragments.MedicationScheduleFragment.DAY_NUMBER;
import static projects.medicationtracker.Fragments.MedicationScheduleFragment.DAY_OF_WEEK;
import static projects.medicationtracker.Fragments.MedicationScheduleFragment.MEDICATIONS;
import static projects.medicationtracker.Helpers.DBHelper.AGREED_TO_TERMS;
import static projects.medicationtracker.Helpers.DBHelper.DARK;
import static projects.medicationtracker.Helpers.DBHelper.EXPORT_FREQUENCY;
import static projects.medicationtracker.Helpers.DBHelper.EXPORT_START;
import static projects.medicationtracker.Helpers.DBHelper.LIGHT;
import static projects.medicationtracker.Helpers.DBHelper.SEEN_NOTIFICATION_REQUEST;
import static projects.medicationtracker.Helpers.DBHelper.SEEN_SCHEDULE_EXACT_REQUEST;
import static projects.medicationtracker.Helpers.DBHelper.THEME;
import static projects.medicationtracker.Receivers.ExportReceiver.EXPORT_ID;

import android.app.AlarmManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.service.notification.StatusBarNotification;
import android.text.Editable;
import android.text.TextWatcher;
import android.util.Pair;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.fragment.app.FragmentContainerView;

import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.android.material.textfield.TextInputLayout;
import com.google.android.material.textview.MaterialTextView;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Objects;
import java.util.function.Consumer;

import projects.medicationtracker.Dialogs.ConfirmationDialog;
import projects.medicationtracker.Dialogs.OpenNotificationsDialog;
import projects.medicationtracker.Dialogs.WelcomeDialog;
import projects.medicationtracker.Fragments.MedicationScheduleFragment;
import projects.medicationtracker.Helpers.DBHelper;
import projects.medicationtracker.Helpers.NativeDbHelper;
import projects.medicationtracker.Utils.DataExportUtils;
import projects.medicationtracker.Utils.NotificationUtils;
import projects.medicationtracker.Utils.TimeFormatting;
import projects.medicationtracker.Interfaces.IDialogCloseListener;
import projects.medicationtracker.Models.Dose;
import projects.medicationtracker.Models.Medication;
import projects.medicationtracker.Models.Notification;
import projects.medicationtracker.Views.StandardCardView;

public class MainActivity extends projects.medicationtracker.BaseActivity implements IDialogCloseListener {
    public static Bundle preferences;
    private final DBHelper db = new DBHelper(this);
    private LinearLayout scheduleLayout;
    private LocalDate aDayThisWeek;
    private NativeDbHelper nativeDb;
    private TextInputLayout namesLayout;
    private final ActivityResultLauncher<String> notificationPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            isGranted -> db.seenPermissionRequest(SEEN_NOTIFICATION_REQUEST)
    );
    private ArrayList<Medication> allMeds;

    /**
     * Runs at start of activity, builds MainActivity
     *
     * @param savedInstanceState Stored instance of activity
     */
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        nativeDb = new NativeDbHelper(getApplicationContext());
        nativeDb.create();
        allMeds = nativeDb.getAllMedications();
        preferences = nativeDb.getSettings();

        String theme = preferences.getString(THEME);

        switch (Objects.requireNonNull(theme)) {
            case DARK:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES);
                break;
            case LIGHT:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
                break;
            default:
                AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM);
        }

        aDayThisWeek = LocalDate.now();
        scheduleLayout = findViewById(R.id.scheduleLayout);

        Objects.requireNonNull(getSupportActionBar()).setTitle(getString(R.string.med_schedule));

        NotificationUtils.createNotificationChannels(this);
        prepareNotifications();
        prepareScheduledExport();

        if (!preferences.getBoolean(AGREED_TO_TERMS)) {
            WelcomeDialog welcomeDialog = new WelcomeDialog();
            welcomeDialog.setCancelable(false);
            welcomeDialog.show(getSupportFragmentManager(), null);
        }

        if (
                Build.VERSION.SDK_INT >= 33 && !preferences.getBoolean(SEEN_NOTIFICATION_REQUEST)
                && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)
                        != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS);
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !preferences.getBoolean(SEEN_SCHEDULE_EXACT_REQUEST)) {
            AlarmManager alarmManager = (AlarmManager) getSystemService(Context.ALARM_SERVICE);

            if (!alarmManager.canScheduleExactAlarms()) {
                Consumer<Boolean> acceptAction = (Boolean accepted) -> {
                    preferences.putBoolean(SEEN_SCHEDULE_EXACT_REQUEST, true);
                    nativeDb.updateSettings(preferences);

                    if (accepted) {
                        Intent intent = new Intent(ACTION_REQUEST_SCHEDULE_EXACT_ALARM);
                        intent.setData(Uri.parse("package:" + getPackageName()));
                        startActivity(intent);
                    }
                };

                new ConfirmationDialog(
                        getString(R.string.permission_needed),
                        getString(R.string.exact_alarm_permission_request),
                        acceptAction,
                        getString(R.string.ok),
                        getString(R.string.close)
                ).show(getSupportFragmentManager(), null);
            }
        }

        namesLayout = findViewById(R.id.names_layout_main);

        createMainActivityViews();
    }

    @Override
    public void onResume() {
        super.onResume();

        scheduleLayout.removeAllViews();
        createMainActivityViews();

        NotificationManager manager = (NotificationManager) getSystemService(
                Context.NOTIFICATION_SERVICE
        );
        StatusBarNotification[] openNotifications = manager.getActiveNotifications();

        if (openNotifications.length > 0 && (openNotifications.length != 1 && openNotifications[0].getId() != EXPORT_ID)) {
            OpenNotificationsDialog notificationsDialog = new OpenNotificationsDialog(
                    openNotifications, allMeds
            );
            notificationsDialog.show(getSupportFragmentManager(), null);
        }
    }

    @Override
    protected void onDestroy() {
        db.close();
        super.onDestroy();
    }

    /**
     * Creates option menu
     *
     * @param menu Menu containing selections for user
     */
    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);

        return super.onCreateOptionsMenu(menu);
    }

    /**
     * Launches MyMedications.java when "My Medications" option is selected
     *
     * @param item the "My Medications" menu option
     */
    public void onMyMedicationsClick(MenuItem item) {
        Intent intent = new Intent(this, MyMedications.class);
        startActivity(intent);
    }

    /**
     * Launches AddMedication.java when "Add Medication" option is selected
     *
     * @param item The "Add Medication" option
     */
    public void onAddMedicationClick(MenuItem item) {
        Intent intent = new Intent(this, AddMedication.class);
        startActivity(intent);
    }

    /**
     * Launches Settings.java when "Settings" option is selected
     *
     * @param item The "Settings" menu option
     */
    public void onSettingsClick(MenuItem item) {
        Intent intent = new Intent(this, Settings.class);
        startActivity(intent);
    }

    /**
     * Creates CardViews for MainActivity
     */
    public void createMainActivityViews() {
        MaterialTextView noMeds = findViewById(R.id.noMeds);
        ScrollView scheduleScrollView = findViewById(R.id.scheduleScrollView);
        MaterialAutoCompleteTextView patientNames = findViewById(R.id.patientSpinner);
        final String you = getString(R.string.you);

        // Exit if there are no patients in DB
        if (allMeds.isEmpty()) {
            noMeds.setVisibility(View.VISIBLE);
            scheduleScrollView.setVisibility(View.GONE);
            namesLayout.setVisibility(View.GONE);
            this.findViewById(R.id.navButtonLayout).setVisibility(View.GONE);

            return;
        }

        ArrayList<Medication> medications = medicationsForThisWeek();
        ArrayList<String> names = db.getPatients();

        // Load contents into spinner, or print results for only patient
        if (db.getPatients().size() == 1) {
            namesLayout.setVisibility(View.GONE);

            createMedicationSchedule(medications, names.get(0));
        } else {
            patientNames.setVisibility(View.VISIBLE);

            if (names.contains("ME!")) {
                names.set(names.indexOf("ME!"), you);
            }

            ArrayAdapter<String> patientAdapter = new ArrayAdapter<>(
                    this,
                    android.R.layout.simple_dropdown_item_1line,
                    names
            );
            patientNames.setAdapter(patientAdapter);

            patientNames.addTextChangedListener(new TextWatcher() {
                @Override
                public void beforeTextChanged(CharSequence s, int start, int count, int after) {
                }

                @Override
                public void onTextChanged(CharSequence s, int start, int before, int count) {
                }

                @Override
                public void afterTextChanged(Editable s) {
                    scheduleLayout.removeAllViews();

                    String name = s.toString();

                    if (name.equals(you)) {
                        name = "ME!";
                    }

                    createMedicationSchedule(medications, name);
                    patientNames.clearFocus();
                }
            });

            if (names.contains(you)) {
                patientNames.setText(you, false);
            } else {
                patientNames.setText(names.get((0)), false);
            }
        }
    }

    /**
     * Creates an ArrayList of Medications to be taken this week
     *
     * @return List of all Medications for this week
     */
    public ArrayList<Medication> medicationsForThisWeek() {
        ArrayList<LocalDateTime> validTimes;
        ArrayList<Medication> medications = nativeDb.getAllMedications();
        // Add times to custom frequency
        LocalDate thisSunday = TimeFormatting.whenIsSunday(aDayThisWeek);

        medications.forEach(med -> {
            if (med.getEndDate() != null && med.getRemainingDosesCount() > 0) {
                LocalDateTime calculatedEndDate;
                if (med.getFrequency() == 1440) {
                    int dosesPerDay = med.getTimes().length;

                    if (dosesPerDay == 0) {
                        return;
                    }

                    int doseLimit = med.getRemainingDosesCount();
                    int daysToAdd = (doseLimit - 1) / dosesPerDay;
                    int finalDoseIndex = (doseLimit - 1) % dosesPerDay;

                    LocalDate finalDate = med.getStartDate().toLocalDate().plusDays(daysToAdd);
                    LocalTime finalTime = med.getTimes()[finalDoseIndex].toLocalTime();

                    calculatedEndDate = LocalDateTime.of(finalDate, finalTime);
                } else {
                    long frequencyInMinutes = med.getFrequency();
                    long totalDurationInMinutes = frequencyInMinutes * (med.getRemainingDosesCount() - 1);
                    calculatedEndDate = med.getStartDate().plusMinutes(totalDurationInMinutes);
                }

                med.setEndDate(calculatedEndDate);
            }
        });

        // Look at each medication
        for (final Medication med : medications) {
            LocalDateTime[] timeArr;
            ArrayList<Pair<LocalDateTime, LocalDateTime>> pausedIntervals =
                    db.getPauseResumePeriods(med);


            // Skip as needed meds
            if (med.getFrequency() == 0) {
                med.setTimes(db.getMedicationDoses(med));

                continue;
            }

            // If a medication is taken once per day
            if (med.getTimes().length == 1
                    && med.getFrequency() == 1440
            ) {
                // if the Medication is taken once per day just add the start of each date to
                timeArr = new LocalDateTime[7];
                LocalTime localtime = med.getTimes()[0].toLocalTime();

                for (int j = 0; j < 7; j++)
                    timeArr[j] =
                            LocalDateTime.of(LocalDate.from(thisSunday.plusDays(j)), localtime);
            }
            // If a medication is taken multiple times per day
            else if (med.getTimes().length > 1
                    && med.getFrequency() == 1440
            ) {
                int numberOfTimes = med.getTimes().length;
                int index = 0;

                timeArr = new LocalDateTime[numberOfTimes * 7];
                LocalTime[] drugTimes = new LocalTime[numberOfTimes];

                for (int j = 0; j < numberOfTimes; j++)
                    drugTimes[j] = med.getTimes()[j].toLocalTime();

                for (int j = 0; j < 7; j++) {
                    for (int y = 0; y < numberOfTimes; y++) {
                        timeArr[index] =
                                LocalDateTime.of(
                                        LocalDate.from(thisSunday.plusDays(j)), drugTimes[y]
                                );
                        index++;
                    }
                }
            }
            // If a medication has a custom frequency, take its start date and calculate times for
            // for this week
            else {
                LocalDateTime timeToCheck = med.getStartDate();
                ArrayList<LocalDateTime> times = new ArrayList<>();
                long frequency = med.getFrequency();

                while (timeToCheck.toLocalDate().isBefore(thisSunday))
                    timeToCheck = timeToCheck.plusMinutes(frequency);

                while (timeToCheck.toLocalDate().isBefore(thisSunday.plusDays(7))) {
                    times.add(timeToCheck);
                    timeToCheck = timeToCheck.plusMinutes(frequency);
                }

                timeArr = new LocalDateTime[times.size()];

                for (int j = 0; j < times.size(); j++)
                    timeArr[j] = times.get(j);

            }

            validTimes = new ArrayList<>(Arrays.asList(timeArr));

            validTimes.removeIf(
                    (time) ->
                    {
                        if (med.getRemainingDosesCount() > 0 && med.getEndDate() != null) {
                            LocalDateTime calculatedEndDate;
                            if (med.getFrequency() == 1440) {
                                int dosesPerDay = med.getTimes().length;

                                if (dosesPerDay == 0) {
                                    return false;
                                }

                                int doseLimit = med.getRemainingDosesCount();
                                int daysToAdd = (doseLimit - 1) / dosesPerDay;
                                int finalDoseIndex = (doseLimit - 1) % dosesPerDay;

                                LocalDate finalDate = med.getStartDate().toLocalDate().plusDays(daysToAdd);
                                LocalTime finalTime = med.getTimes()[finalDoseIndex].toLocalTime();

                                calculatedEndDate = LocalDateTime.of(finalDate, finalTime);
                            } else {
                                long frequencyInMinutes = med.getFrequency();
                                long totalDurationInMinutes = frequencyInMinutes * (med.getRemainingDosesCount() - 1);
                                calculatedEndDate = med.getStartDate().plusMinutes(totalDurationInMinutes);
                            }

                            return time.isAfter(calculatedEndDate);
                        }


                        if (med.getEndDate() != null && time.toLocalDate().isAfter(med.getEndDate().toLocalDate())) {
                            return true;
                        }

                        for (Pair<LocalDateTime, LocalDateTime> pausedInterval : pausedIntervals) {
                            if (pausedInterval.first == null) {
                                return time.isBefore(pausedInterval.second);
                            } else if (time.isAfter(pausedInterval.first) && pausedInterval.second == null) {
                                return true;
                            } else if (
                                    time.isAfter(pausedInterval.first)
                                            && time.isBefore(pausedInterval.second)
                            ) {
                                return true;
                            }
                        }

                        return false;
                    }
            );

            timeArr = new LocalDateTime[validTimes.size()];
            timeArr = validTimes.toArray(timeArr);

            med.setTimes(timeArr);
        }

        return medications;
    }

    /**
     * Creates a schedule for the given patient's medications
     *
     * @param medications An ArrayList of Medications. Will be searched for
     *                    Medications where patientName equals name passed to method.
     * @param name        The name of the patient whose Medications should be displayed
     */
    public void createMedicationSchedule(ArrayList<Medication> medications, String name) {
        ArrayList<Medication> medicationsForThisPatient = new ArrayList<>();

        for (final Medication med : medications) {
            if (med.getPatientName().equals(name))
                medicationsForThisPatient.add(med);
        }

        String[] days = {
                getString(R.string.sunday),
                getString(R.string.monday),
                getString(R.string.tuesday),
                getString(R.string.wednesday),
                getString(R.string.thursday),
                getString(R.string.friday),
                getString(R.string.saturday)
        };

        for (int i = 0; i < 7; i++) {
            createDayOfWeekCards(
                    days[i],
                    i,
                    medicationsForThisPatient,
                    scheduleLayout
            );
        }
    }

    /**
     * Creates a CardView for each day of the week containing information
     * on the medications to be taken that day
     *
     * @param dayOfWeek   String for the name of the day
     * @param day         The number representing the day of the week
     *                    - Sunday = 0
     *                    - Monday = 1
     *                    - Tuesday = 2
     *                    - Wednesday = 3
     *                    - Thursday = 4
     *                    - Friday = 5
     *                    - Saturday = 6
     * @param medications The list of medications to be taken on the given day
     * @param layout      The LinearLayout in which to place the CardView
     */
    public void createDayOfWeekCards(
            String dayOfWeek,
            int day,
            ArrayList<Medication> medications,
            LinearLayout layout
    ) {
        StandardCardView thisDayCard = new StandardCardView(this);
        FragmentContainerView fragmentContainer = new FragmentContainerView(this);
        int viewId = day == 0 ? 7 : day;
        LocalDate thisSunday = TimeFormatting.whenIsSunday(aDayThisWeek);
        LocalDate targetDate = thisSunday.plusDays(day);
        ArrayList<Medication> medsForDay = buildDayMedicationPayload(medications, targetDate);

        Bundle bundle = new Bundle();
        bundle.putParcelableArrayList(MEDICATIONS, medsForDay);
        bundle.putString(DAY_OF_WEEK + "_" + viewId, dayOfWeek);
        bundle.putLong(DAY_IN_CURRENT_WEEK + "_" + viewId, aDayThisWeek.toEpochDay());
        bundle.putInt(DAY_NUMBER + "_" + viewId, day);

        thisDayCard.addView(fragmentContainer);

        fragmentContainer.setId(day == 0 ? 7 : day);
        layout.addView(thisDayCard);

        getSupportFragmentManager().beginTransaction()
                .setReorderingAllowed(true)
                .replace(
                        viewId,
                        MedicationScheduleFragment.class,
                        bundle,
                        "schedule_day_" + viewId
                )
                .commit();
    }

    /**
     * Creates a minimal payload for one day so Fragment arguments stay small.
     */
    private ArrayList<Medication> buildDayMedicationPayload(ArrayList<Medication> medications, LocalDate targetDate) {
        ArrayList<Medication> payload = new ArrayList<>();

        for (Medication medication : medications) {
            LocalDateTime[] dayTimes = Arrays.stream(medication.getTimes())
                    .filter(time -> time.toLocalDate().isEqual(targetDate))
                    .toArray(LocalDateTime[]::new);

            boolean includeMedication = medication.getFrequency() == 0 || dayTimes.length > 0;

            if (!includeMedication) {
                continue;
            }

            try {
                Medication copy = (Medication) medication.clone();
                copy.setTimes(dayTimes);
                copy.setDoses(new Dose[]{});
                payload.add(copy);
            } catch (CloneNotSupportedException ignored) {
                // Medication implements Cloneable; skip entry only if cloning unexpectedly fails.
            }
        }

        return payload;
    }

    /**
     * Prepares pending intents for notifications, useful if app is force stopped
     * Clears all open notifications as well
     */
    private void prepareNotifications() {
        final ArrayList<Notification> notifications = nativeDb.getNotifications();

        allMeds.forEach(m -> {
            NotificationUtils.clearPendingNotifications(m, this);
            if (NotificationUtils.canScheduleNotifications(m, this)) {
                NotificationUtils.createNotifications(m, this);
            }
        });

        for (final Notification n : notifications) {
            Medication med = allMeds.stream()
                    .filter(m -> m.getId() == n.getMedId())
                    .findFirst()
                    .orElse(null);

            if (!NotificationUtils.canScheduleNotifications(med, this)) {
                nativeDb.deleteNotification(n.getNotificationId());
                continue;
            }

            NotificationUtils.scheduleNotification(
                    this,
                    med,
                    n.getDoseTime(),
                    n.getNotificationId()
            );
        }
    }

    /**
     * Prepare export PendingIntent on app start
     */
    public void prepareScheduledExport() {
        String expStart = Objects.requireNonNull(preferences.getString(EXPORT_START));

        if (expStart.isEmpty()) {
            return;
        }

        LocalDateTime exportStart = TimeFormatting.stringToLocalDateTime(expStart);
        int frequency = preferences.getInt(EXPORT_FREQUENCY);

        DataExportUtils.scheduleExport(this, exportStart, frequency);
    }

    /**
     * Navigates one week back from the currently viewed week
     */
    public void onLeftClick(View view) {
        aDayThisWeek = aDayThisWeek.minusWeeks(1);

        scheduleLayout.removeAllViews();

        createMainActivityViews();
    }

    /**
     * Navigates to the current week
     */
    public void onTodayClick(View view) {
        aDayThisWeek = LocalDate.now();

        scheduleLayout.removeAllViews();

        createMainActivityViews();
    }

    /**
     * Navigates one week forward from the currently viewed week
     */
    public void onRightClick(View view) {
        aDayThisWeek = aDayThisWeek.plusWeeks(1);

        scheduleLayout.removeAllViews();

        createMainActivityViews();
    }

    /**
     * Handles closing of notification dialog
     *
     * @param action Action performed in dialog
     * @param data   Object returned by dialog
     */
    @Override
    public void handleDialogClose(Action action, Object data) {
        scheduleLayout.removeAllViews();
        createMainActivityViews();
    }
}
