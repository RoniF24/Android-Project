package com.example.finalproject;

import android.app.AlertDialog;
import android.os.Bundle;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CalendarView;
import android.widget.GridLayout;
import android.widget.TextView;
import android.widget.Toast;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class BookingFragment extends Fragment {

    private List<String> servicesNames = new ArrayList<>();
    private List<Integer> servicesDurations = new ArrayList<>();
    private String[] servicesArray;

    private int totalMinutes = 0;
    private boolean[] checkedItems;
    private String selectedDate = "";
    private String selectedTime = "";
    private FirebaseFirestore db;
    private String editingAppointmentId = null;
    private MaterialButton lastSelectedButton = null;
    private TextView tvSelectedServicesList;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_booking, container, false);
        db = FirebaseFirestore.getInstance();

        loadDynamicServices();

        MaterialButton btnSelectServices = view.findViewById(R.id.btnSelectServices);
        tvSelectedServicesList = view.findViewById(R.id.tvSelectedServicesList);
        TextView tvTotalDuration = view.findViewById(R.id.tvTotalDuration);
        CalendarView calendarView = view.findViewById(R.id.calendarView);
        GridLayout gridTimeSlots = view.findViewById(R.id.gridTimeSlots);
        MaterialButton btnConfirm = view.findViewById(R.id.btnConfirmBooking);
        MaterialButton btnBack = view.findViewById(R.id.btnBackHome);

        calendarView.setMinDate(System.currentTimeMillis());

        if (getArguments() != null && getArguments().containsKey("appointmentId")) {
            editingAppointmentId = getArguments().getString("appointmentId");
            btnSelectServices.setEnabled(false);
            btnSelectServices.setText("Services Locked (Edit Mode)");
            loadExistingAppointmentData(tvSelectedServicesList, tvTotalDuration);
        }

        btnSelectServices.setOnClickListener(v -> {
            if (servicesArray == null || servicesArray.length == 0) {
                Toast.makeText(getContext(), "Loading services...", Toast.LENGTH_SHORT).show();
                return;
            }

            AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
            builder.setTitle("Choose Services");
            builder.setMultiChoiceItems(servicesArray, checkedItems, (dialog, which, isChecked) -> checkedItems[which] = isChecked);
            builder.setPositiveButton("OK", (dialog, which) -> {
                StringBuilder selectedNames = new StringBuilder();
                totalMinutes = 0;
                for (int i = 0; i < checkedItems.length; i++) {
                    if (checkedItems[i]) {
                        selectedNames.append("• ").append(servicesArray[i]).append("\n");
                        totalMinutes += servicesDurations.get(i);
                    }
                }
                tvSelectedServicesList.setText(selectedNames.length() > 0 ? selectedNames.toString() : "No services selected yet");
                tvTotalDuration.setText("Total Time: " + totalMinutes + " minutes");
                if (!selectedDate.isEmpty()) refreshAvailableSlots(gridTimeSlots, getDayNameFromDate(selectedDate));
            });
            builder.setNegativeButton("Cancel", null);
            builder.show();
        });

        calendarView.setOnDateChangeListener((v, year, month, dayOfMonth) -> {
            selectedDate = dayOfMonth + "/" + (month + 1) + "/" + year;
            refreshAvailableSlots(gridTimeSlots, getDayName(year, month, dayOfMonth));
        });

        btnConfirm.setOnClickListener(v -> {
            if (selectedDate.isEmpty() || selectedTime.isEmpty() || totalMinutes == 0) {
                Toast.makeText(getContext(), "Please complete all selections", Toast.LENGTH_SHORT).show();
            } else {
                if (editingAppointmentId != null) updateAppointmentInFirebase();
                else createNewAppointmentInFirebase();
            }
        });

        btnBack.setOnClickListener(v -> {
            if (editingAppointmentId != null) Navigation.findNavController(v).navigate(R.id.action_bookingFragment_to_myListFragment);
            else Navigation.findNavController(v).navigate(R.id.action_bookingFragment_to_homeFragment);
        });

        return view;
    }

    private void loadDynamicServices() {
        db.collection("Services").get().addOnSuccessListener(querySnapshot -> {
            servicesNames.clear();
            servicesDurations.clear();
            for (QueryDocumentSnapshot doc : querySnapshot) {
                servicesNames.add(doc.getString("name"));
                servicesDurations.add(doc.getLong("duration").intValue());
            }
            servicesArray = servicesNames.toArray(new String[0]);
            checkedItems = new boolean[servicesArray.length];
        });
    }

    private void refreshAvailableSlots(GridLayout grid, String dayName) {
        grid.removeAllViews();
        if (totalMinutes == 0 || selectedDate.isEmpty()) return;

        String closureKey = formatToClosureKey(selectedDate);

        // 1. בדיקת החרגות (Closures) בעדיפות ראשונה
        db.collection("Closures").document(closureKey).get().addOnSuccessListener(closureDoc -> {

            // מקרה שבו היום סגור לחלוטין
            if (closureDoc.exists() && closureDoc.getBoolean("isClosedFullDay") != null && closureDoc.getBoolean("isClosedFullDay")) {
                showClosedStatusOnGrid(grid, "Sorry, we are closed on this date (Holiday/Vacation) 🌸");
                return;
            }

            List<Map<String, String>> specialShifts = null;
            List<Map<String, String>> blockedRanges = null;

            if (closureDoc.exists()) {
                specialShifts = (List<Map<String, String>>) closureDoc.get("shifts");
                blockedRanges = (List<Map<String, String>>) closureDoc.get("blockedRanges");
            }

            final List<Map<String, String>> finalBlocked = blockedRanges;

            // 2. קביעת שעות העבודה הבסיסיות: מיוחדות או רגילות
            if (specialShifts != null && !specialShifts.isEmpty()) {
                // יש שעות עבודה מיוחדות להיום
                fetchBookedAndGenerate(specialShifts, finalBlocked, grid);
            } else {
                // אין שעות מיוחדות - נשתמש בלו"ז השבועי הרגיל
                db.collection("BusinessSettings").document("weekly_regular").get().addOnSuccessListener(doc -> {
                    if (doc.exists()) {
                        Map<String, Object> dayData = (Map<String, Object>) doc.get(dayName);
                        if (dayData != null && (boolean) dayData.get("isEnabled")) {
                            List<Map<String, String>> shifts = (List<Map<String, String>>) dayData.get("shifts");
                            fetchBookedAndGenerate(shifts, finalBlocked, grid);
                        } else {
                            showClosedStatusOnGrid(grid, "The business is closed on " + dayName + "s 📅");
                        }
                    }
                });
            }
        });
    }

    private void showClosedStatusOnGrid(GridLayout grid, String message) {
        grid.removeAllViews();
        TextView tvClosed = new TextView(getContext());
        tvClosed.setText(message);
        tvClosed.setTextColor(0xFFFF4081);
        tvClosed.setTextSize(18);
        tvClosed.setGravity(android.view.Gravity.CENTER);
        tvClosed.setPadding(20, 60, 20, 60);

        GridLayout.LayoutParams params = new GridLayout.LayoutParams();
        params.width = GridLayout.LayoutParams.MATCH_PARENT;
        params.columnSpec = GridLayout.spec(0, 2);
        tvClosed.setLayoutParams(params);
        grid.addView(tvClosed);
    }

    private void fetchBookedAndGenerate(List<Map<String, String>> shifts, List<Map<String, String>> blockedRanges, GridLayout grid) {
        db.collection("Appointments").whereEqualTo("date", selectedDate).whereEqualTo("status", "Confirmed").get()
                .addOnSuccessListener(query -> {
                    List<String> booked = new ArrayList<>();
                    for (QueryDocumentSnapshot doc : query) {
                        if (editingAppointmentId != null && doc.getId().equals(editingAppointmentId)) continue;
                        booked.add(doc.getString("time"));
                    }
                    generateTimeSlots(shifts, blockedRanges, grid, booked);
                });
    }

    private void generateTimeSlots(List<Map<String, String>> shifts, List<Map<String, String>> blockedRanges, GridLayout grid, List<String> bookedTimes) {
        Calendar now = Calendar.getInstance();
        int currentTimeTotalMins = (now.get(Calendar.HOUR_OF_DAY) * 60) + now.get(Calendar.MINUTE);
        String todayDate = now.get(Calendar.DAY_OF_MONTH) + "/" + (now.get(Calendar.MONTH) + 1) + "/" + now.get(Calendar.YEAR);

        for (Map<String, String> shift : shifts) {
            int startMins = timeToMinutes(shift.get("startTime"));
            int endMins = timeToMinutes(shift.get("endTime"));

            for (int current = startMins; current + totalMinutes <= endMins; current += 30) {
                if (selectedDate.equals(todayDate) && current <= currentTimeTotalMins) continue;
                String timeLabel = minutesToTime(current);
                int currentEnd = current + totalMinutes;

                // 1. סינון תורים תפוסים
                if (bookedTimes.contains(timeLabel)) continue;

                // 2. סינון תורים שחופפים לטווח חסום (הפסקה)
                boolean isBlocked = false;
                if (blockedRanges != null) {
                    for (Map<String, String> range : blockedRanges) {
                        int bStart = timeToMinutes(range.get("startTime"));
                        int bEnd = timeToMinutes(range.get("endTime"));
                        // בדיקת חפיפה: האם התור מתחיל לפני סוף החסימה ומסתיים אחרי תחילתה?
                        if (current < bEnd && currentEnd > bStart) {
                            isBlocked = true;
                            break;
                        }
                    }
                }
                if (isBlocked) continue;

                MaterialButton timeBtn = new MaterialButton(requireContext());
                timeBtn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#2D6CB4")));
                timeBtn.setTextColor(android.graphics.Color.WHITE);
                GridLayout.LayoutParams params = new GridLayout.LayoutParams();
                params.setMargins(8, 8, 8, 8);
                timeBtn.setLayoutParams(params);
                timeBtn.setText(timeLabel);

                timeBtn.setOnClickListener(v -> {
                    if (lastSelectedButton != null) lastSelectedButton.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#2D6CB4")));
                    timeBtn.setBackgroundTintList(android.content.res.ColorStateList.valueOf(android.graphics.Color.parseColor("#1F2A44")));
                    lastSelectedButton = timeBtn;
                    selectedTime = timeLabel;
                });
                grid.addView(timeBtn);
            }
        }
    }

    private String formatToClosureKey(String date) {
        try {
            SimpleDateFormat in = new SimpleDateFormat("d/M/yyyy", Locale.ENGLISH);
            SimpleDateFormat out = new SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH);
            return out.format(in.parse(date));
        } catch (Exception e) { return date; }
    }

    private void loadExistingAppointmentData(TextView tvS, TextView tvD) {
        db.collection("Appointments").document(editingAppointmentId).get().addOnSuccessListener(doc -> {
            if (doc.exists()) {
                totalMinutes = doc.getLong("duration").intValue();
                tvS.setText("Original services selected");
                tvD.setText("Total Time: " + totalMinutes + " minutes");
            }
        });
    }

    private void createNewAppointmentInFirebase() {
        String uid = com.google.firebase.auth.FirebaseAuth.getInstance().getCurrentUser().getUid();
        Map<String, Object> appointment = new HashMap<>();
        appointment.put("userId", uid);
        appointment.put("date", selectedDate);
        appointment.put("time", selectedTime);
        appointment.put("duration", totalMinutes);
        appointment.put("status", "Confirmed");
        appointment.put("services", tvSelectedServicesList.getText().toString());
        db.collection("Appointments").add(appointment).addOnSuccessListener(ref -> {
            Toast.makeText(getContext(), "Booking Confirmed!", Toast.LENGTH_LONG).show();
            Navigation.findNavController(getView()).navigate(R.id.action_bookingFragment_to_homeFragment);
        });
    }

    private void updateAppointmentInFirebase() {
        Map<String, Object> updates = new HashMap<>();
        updates.put("date", selectedDate);
        updates.put("time", selectedTime);
        db.collection("Appointments").document(editingAppointmentId).update(updates).addOnSuccessListener(a -> {
            Toast.makeText(getContext(), "Updated!", Toast.LENGTH_LONG).show();
            Navigation.findNavController(getView()).navigate(R.id.action_bookingFragment_to_myListFragment);
        });
    }

    private String getDayName(int y, int m, int d) {
        Calendar c = Calendar.getInstance();
        c.set(y, m, d);
        return new SimpleDateFormat("EEEE", Locale.ENGLISH).format(c.getTime());
    }

    private String getDayNameFromDate(String s) {
        try {
            Calendar c = Calendar.getInstance();
            c.setTime(new SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).parse(s));
            return new SimpleDateFormat("EEEE", Locale.ENGLISH).format(c.getTime());
        } catch (Exception e) { return ""; }
    }

    private int timeToMinutes(String t) {
        String[] p = t.split(":");
        return Integer.parseInt(p[0]) * 60 + Integer.parseInt(p[1]);
    }

    private String minutesToTime(int m) {
        return String.format(Locale.getDefault(), "%02d:%02d", m / 60, m % 60);
    }
}