package com.example.finalproject;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.LinearLayout;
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
import java.util.Locale;
import java.util.Map;

public class ManagerConstraintsFragment extends Fragment {

    private FirebaseFirestore db;
    private String selectedDate = "";
    private CheckBox cbFullDayClosed;
    private LinearLayout shiftsContainer, blockedContainer;
    private TextView tvDateTitle;
    private MaterialButton btnDelete;

    // Separate lists for working hours and blocked ranges
    private List<WeeklyScheduleFragment.Shift> customShifts = new ArrayList<>();
    private List<WeeklyScheduleFragment.Shift> blockedRanges = new ArrayList<>();

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_manager_constraints, container, false);
        db = FirebaseFirestore.getInstance();

        // Initialize UI components
        cbFullDayClosed = view.findViewById(R.id.cbFullDayClosed);
        shiftsContainer = view.findViewById(R.id.layoutShiftsContainer);
        blockedContainer = view.findViewById(R.id.layoutBlockedContainer);
        tvDateTitle = view.findViewById(R.id.tvSelectedDateTitle);
        btnDelete = view.findViewById(R.id.btnDeleteConstraint);
        android.widget.CalendarView calendar = view.findViewById(R.id.calendarConstraints);

        calendar.setOnDateChangeListener((v, year, month, dayOfMonth) -> {
            selectedDate = String.format("%04d-%02d-%02d", year, month + 1, dayOfMonth);
            tvDateTitle.setText("Settings for: " + selectedDate);
            loadConstraintForDate(inflater);
        });

        // Add Working Shift (Blue logic)
        view.findViewById(R.id.btnAddShift).setOnClickListener(v ->
                addShiftRow(inflater, "09:00", "14:00", false));

        // Add Blocked Range (Red logic)
        view.findViewById(R.id.btnBlockTime).setOnClickListener(v ->
                addShiftRow(inflater, "12:00", "13:00", true));

        view.findViewById(R.id.btnSaveConstraint).setOnClickListener(v -> saveConstraint());
        btnDelete.setOnClickListener(v -> deleteConstraint());
        view.findViewById(R.id.btnBackHome).setOnClickListener(v -> Navigation.findNavController(v).popBackStack());

        return view;
    }

    // Unified function to add a row for either Working hours or Blocked hours
    private void addShiftRow(LayoutInflater inflater, String start, String end, boolean isBlocked) {
        View row = inflater.inflate(R.layout.item_shift_row, null);
        TextView tvStart = row.findViewById(R.id.tvShiftStart);
        TextView tvEnd = row.findViewById(R.id.tvShiftEnd);

        WeeklyScheduleFragment.Shift shift = new WeeklyScheduleFragment.Shift(start, end);

        if (isBlocked) {
            blockedRanges.add(shift);
            tvStart.setText("Block From: " + start);
            tvEnd.setText("Until: " + end);
        } else {
            customShifts.add(shift);
            tvStart.setText("From: " + start);
            tvEnd.setText("To: " + end);
        }

        // Time selection listeners
        tvStart.setOnClickListener(v -> showTimePicker(time -> {
            shift.startTime = time;
            tvStart.setText((isBlocked ? "Block From: " : "From: ") + time);
        }));

        tvEnd.setOnClickListener(v -> showTimePicker(time -> {
            shift.endTime = time;
            tvEnd.setText((isBlocked ? "Until: " : "To: ") + time);
        }));

        row.findViewById(R.id.btnRemoveShift).setOnClickListener(v -> {
            if (isBlocked) {
                blockedContainer.removeView(row);
                blockedRanges.remove(shift);
            } else {
                shiftsContainer.removeView(row);
                customShifts.remove(shift);
            }
        });

        if (isBlocked) blockedContainer.addView(row);
        else shiftsContainer.addView(row);
    }

    private void loadConstraintForDate(LayoutInflater inflater) {
        db.collection("Closures").document(selectedDate).get().addOnSuccessListener(doc -> {
            shiftsContainer.removeAllViews();
            blockedContainer.removeAllViews();
            customShifts.clear();
            blockedRanges.clear();

            if (doc.exists()) {
                cbFullDayClosed.setChecked(doc.getBoolean("isClosedFullDay") != null && doc.getBoolean("isClosedFullDay"));

                // Load working shifts
                List<Map<String, String>> shifts = (List<Map<String, String>>) doc.get("shifts");
                if (shifts != null) {
                    for (Map<String, String> s : shifts) addShiftRow(inflater, s.get("startTime"), s.get("endTime"), false);
                }

                // Load blocked ranges (breaks)
                List<Map<String, String>> blocked = (List<Map<String, String>>) doc.get("blockedRanges");
                if (blocked != null) {
                    for (Map<String, String> b : blocked) addShiftRow(inflater, b.get("startTime"), b.get("endTime"), true);
                }
                btnDelete.setVisibility(View.VISIBLE);
            } else {
                cbFullDayClosed.setChecked(false);
                btnDelete.setVisibility(View.GONE);
            }
        });
    }

    private void saveConstraint() {
        if (selectedDate.isEmpty()) return;
        Map<String, Object> data = new HashMap<>();
        data.put("isClosedFullDay", cbFullDayClosed.isChecked());
        data.put("shifts", customShifts);
        data.put("blockedRanges", blockedRanges); // Save both lists to Firestore

        db.collection("Closures").document(selectedDate).set(data)
                .addOnSuccessListener(a -> Toast.makeText(getContext(), "Saved Successfully!", Toast.LENGTH_SHORT).show());
    }

    private void deleteConstraint() {
        db.collection("Closures").document(selectedDate).delete().addOnSuccessListener(a -> {
            Toast.makeText(getContext(), "Reset to default", Toast.LENGTH_SHORT).show();
            loadConstraintForDate(getLayoutInflater());
        });
    }

    private void showTimePicker(TimeCallback callback) {
        new android.app.TimePickerDialog(getContext(), (view, hour, minute) ->
                callback.onTimeSelected(String.format(Locale.getDefault(), "%02d:%02d", hour, minute)), 9, 0, true).show();
    }

    interface TimeCallback { void onTimeSelected(String time); }
}