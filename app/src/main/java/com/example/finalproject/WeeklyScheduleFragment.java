package com.example.finalproject;

import android.app.TimePickerDialog;
import android.os.Bundle;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TableLayout;
import android.widget.TableRow;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.FirebaseFirestore;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class WeeklyScheduleFragment extends Fragment {

    private FirebaseFirestore db;
    private final String[] daysOfWeek = {"Sunday", "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday"};
    private final Map<String, DaySettings> weeklySettings = new HashMap<>();
    private TableLayout tableSummary;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_weekly_schedule, container, false);
        db = FirebaseFirestore.getInstance();
        tableSummary = view.findViewById(R.id.tableSummary); //
        LinearLayout containerLayout = view.findViewById(R.id.layoutWeeklyDaysContainer);
        MaterialButton btnSave = view.findViewById(R.id.btnSaveWeeklySettings);
        MaterialButton btnBack = view.findViewById(R.id.btnBackHome);

        // שלב 1: משיכת הנתונים מ-Firebase לפני בניית התצוגה
        db.collection("BusinessSettings").document("weekly_regular").get()
                .addOnSuccessListener(documentSnapshot -> {
                    Map<String, Object> savedData = documentSnapshot.exists() ? documentSnapshot.getData() : new HashMap<>();

                    // שלב 2: בניית שורות העריכה לכל יום
                    for (String day : daysOfWeek) {
                        View dayRow = inflater.inflate(R.layout.item_day_schedule, null); //
                        CheckBox cbEnabled = dayRow.findViewById(R.id.cbDayEnabled);
                        TextView tvDayName = dayRow.findViewById(R.id.tvDayName);
                        LinearLayout shiftsContainer = dayRow.findViewById(R.id.layoutShiftsContainer);
                        MaterialButton btnAddShift = dayRow.findViewById(R.id.btnAddShift);

                        tvDayName.setText(day);
                        DaySettings settings = new DaySettings();
                        weeklySettings.put(day, settings);

                        // בדיקה אם יש נתונים שמורים ליום הזה וטעינתם
                        if (savedData != null && savedData.containsKey(day)) {
                            Map<String, Object> dayData = (Map<String, Object>) savedData.get(day);
                            boolean isEnabled = (boolean) dayData.get("isEnabled");

                            cbEnabled.setChecked(isEnabled);
                            settings.isEnabled = isEnabled;
                            btnAddShift.setVisibility(isEnabled ? View.VISIBLE : View.GONE);

                            List<Map<String, String>> savedShifts = (List<Map<String, String>>) dayData.get("shifts");
                            if (savedShifts != null && isEnabled) {
                                for (Map<String, String> s : savedShifts) {
                                    // הוספת שורת משמרת עם הזמנים השמורים
                                    addShiftRow(inflater, shiftsContainer, settings, s.get("startTime"), s.get("endTime"));
                                }
                            }
                        }

                        // מאזין לשינוי במצב היום (פעיל/לא פעיל)
                        cbEnabled.setOnCheckedChangeListener((buttonView, isChecked) -> {
                            settings.isEnabled = isChecked;
                            btnAddShift.setVisibility(isChecked ? View.VISIBLE : View.GONE);
                            if (!isChecked) {
                                shiftsContainer.removeAllViews();
                                settings.shifts.clear();
                            }
                        });

                        // הוספת משמרת חדשה (ריקה) בלחיצה
                        btnAddShift.setOnClickListener(v -> addShiftRow(inflater, shiftsContainer, settings, "09:00", "14:00"));

                        containerLayout.addView(dayRow);
                    }

                    // עדכון טבלת הסיכום למעלה בטעינה הראשונית
                    updateSummaryTable(savedData);
                });

        btnBack.setOnClickListener(v -> Navigation.findNavController(v).navigate(R.id.action_weeklyScheduleFragment_to_homeFragment));
        btnSave.setOnClickListener(v -> saveToFirebase());

        return view;
    }

    // פונקציית עזר להוספת שורת משמרת (עריכה)
    private void addShiftRow(LayoutInflater inflater, LinearLayout container, DaySettings settings, String start, String end) {
        View shiftView = inflater.inflate(R.layout.item_shift_row, null);
        TextView tvStart = shiftView.findViewById(R.id.tvShiftStart);
        TextView tvEnd = shiftView.findViewById(R.id.tvShiftEnd);
        View btnRemove = shiftView.findViewById(R.id.btnRemoveShift);

        tvStart.setText("From: " + start);
        tvEnd.setText("To: " + end);

        Shift shift = new Shift(start, end);
        settings.shifts.add(shift);

        tvStart.setOnClickListener(v -> showTimePicker(time -> {
            shift.startTime = time;
            tvStart.setText("From: " + time);
        }));

        tvEnd.setOnClickListener(v -> showTimePicker(time -> {
            shift.endTime = time;
            tvEnd.setText("To: " + time);
        }));

        btnRemove.setOnClickListener(v -> {
            container.removeView(shiftView);
            settings.shifts.remove(shift);
        });

        container.addView(shiftView);
    }

    // עדכון טבלת הסיכום הוויזואלית בראש הדף
    private void updateSummaryTable(Map<String, Object> data) {
        if (tableSummary == null) return;

        int rowCount = tableSummary.getChildCount();
        if (rowCount > 1) tableSummary.removeViews(1, rowCount - 1);

        for (String day : daysOfWeek) {
            if (data != null && data.containsKey(day)) {
                Map<String, Object> dayData = (Map<String, Object>) data.get(day);
                if ((boolean) dayData.get("isEnabled")) {
                    TableRow row = new TableRow(getContext());
                    row.setPadding(0, 10, 0, 10);

                    TextView tvDay = new TextView(getContext());
                    tvDay.setText(day);
                    tvDay.setTextColor(0xFF1F2A44);
                    row.addView(tvDay);

                    List<Map<String, String>> shifts = (List<Map<String, String>>) dayData.get("shifts");
                    if (shifts != null) {
                        for (Map<String, String> s : shifts) {
                            TextView tvShift = new TextView(getContext());
                            tvShift.setText(s.get("startTime") + "-" + s.get("endTime"));
                            tvShift.setPadding(24, 0, 0, 0);
                            tvShift.setGravity(Gravity.CENTER);
                            row.addView(tvShift);
                        }
                    }
                    tableSummary.addView(row);
                }
            }
        }
    }

    private void saveToFirebase() {
        db.collection("BusinessSettings").document("weekly_regular")
                .set(weeklySettings)
                .addOnSuccessListener(a -> {
                    Toast.makeText(getContext(), "Schedule Saved!", Toast.LENGTH_SHORT).show();
                    // רענון הטבלה עם הנתונים החדשים
                    db.collection("BusinessSettings").document("weekly_regular").get()
                            .addOnSuccessListener(doc -> updateSummaryTable(doc.getData()));
                });
    }

    private void showTimePicker(TimeCallback callback) {
        TimePickerDialog picker = new TimePickerDialog(getContext(), (tp, hour, minute) ->
                callback.onTimeSelected(String.format("%02d:%02d", hour, minute)), 9, 0, true);
        picker.show();
    }

    interface TimeCallback { void onTimeSelected(String time); }

    public static class DaySettings {
        public boolean isEnabled = false;
        public List<Shift> shifts = new ArrayList<>();
    }

    public static class Shift {
        public String startTime, endTime;
        public Shift(String s, String e) { this.startTime = s; this.endTime = e; }
    }
}