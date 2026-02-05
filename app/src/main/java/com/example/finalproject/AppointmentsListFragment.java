package com.example.finalproject;

import android.os.Bundle;
import android.text.Html;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CalendarView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

public class AppointmentsListFragment extends Fragment {

    private FirebaseFirestore db;
    private TextView tvSummary;
    private TextView tvDailyTitle;
    private String specialStatusNote = ""; // Store special opening/closure notes

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_appointments_list, container, false);

        db = FirebaseFirestore.getInstance();
        tvSummary = view.findViewById(R.id.tvSummary);
        tvDailyTitle = view.findViewById(R.id.tvDailyTitle);
        CalendarView calendarView = view.findViewById(R.id.calendarList);
        MaterialButton btnBack = view.findViewById(R.id.btnBackHome);

        btnBack.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_appointmentsListFragment_to_homeFragment));

        calendarView.setOnDateChangeListener((v, year, month, dayOfMonth) -> {
            String selectedDate = dayOfMonth + "/" + (month + 1) + "/" + year;
            tvDailyTitle.setText("Appointments for: " + selectedDate);
            loadAppointmentsForDate(selectedDate);
        });

        return view;
    }

    private void loadAppointmentsForDate(String date) {
        tvSummary.setText("Loading...");
        tvSummary.setTextColor(0xFF1F2A44);
        specialStatusNote = ""; // Reset special note for new date

        String closureKey = formatToClosureKey(date);
        String dayName = getDayNameFromDate(date);

        // 1. Check Closures (Priority 1)
        db.collection("Closures").document(closureKey).get().addOnSuccessListener(closureDoc -> {
            if (closureDoc.exists()) {
                boolean isClosedFullDay = closureDoc.getBoolean("isClosedFullDay") != null && closureDoc.getBoolean("isClosedFullDay");

                if (isClosedFullDay) {
                    tvSummary.setText("🌸 SHOP IS CLOSED TODAY (Vacation/Holiday)");
                    tvSummary.setTextColor(0xFFFF4081);
                } else {
                    // Special opening note
                    specialStatusNote = "<b>🟠 SPECIAL HOURS ACTIVE TODAY</b><br>";
                    fetchActualAppointments(date);
                }
            } else {
                // 2. Check Regular Schedule
                db.collection("BusinessSettings").document("weekly_regular").get().addOnSuccessListener(weeklyDoc -> {
                    if (weeklyDoc.exists()) {
                        Map<String, Object> dayData = (Map<String, Object>) weeklyDoc.get(dayName);
                        if (dayData != null && !(boolean) dayData.get("isEnabled")) {
                            tvSummary.setText("📅 CLOSED (Regular Weekly Schedule)");
                            tvSummary.setTextColor(0xFF5A6B86);
                        } else {
                            fetchActualAppointments(date);
                        }
                    } else {
                        fetchActualAppointments(date);
                    }
                });
            }
        });
    }

    private void fetchActualAppointments(String date) {
        db.collection("Appointments")
                .whereEqualTo("date", date)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (querySnapshot.isEmpty()) {
                        // Display status note and "No appointments" message separately
                        String emptyMessage = specialStatusNote + "<b>No appointments yet</b>";
                        tvSummary.setText(Html.fromHtml(emptyMessage));
                        return;
                    }

                    StringBuilder confirmedList = new StringBuilder();
                    StringBuilder cancelledList = new StringBuilder();

                    AtomicInteger confirmedCount = new AtomicInteger(0);
                    AtomicInteger cancelledCount = new AtomicInteger(0);
                    AtomicInteger pendingTasks = new AtomicInteger(querySnapshot.size());

                    for (QueryDocumentSnapshot doc : querySnapshot) {
                        String userId = doc.getString("userId");
                        if (userId == null) {
                            if (pendingTasks.decrementAndGet() == 0) updateFinalUI(confirmedCount.get(), confirmedList, cancelledCount.get(), cancelledList);
                            continue;
                        }

                        db.collection("Users").document(userId).get().addOnSuccessListener(userDoc -> {
                            if (userDoc.exists()) {
                                String name = userDoc.getString("fullName");
                                String phone = userDoc.getString("phone");
                                String status = doc.getString("status");
                                String time = doc.getString("time");
                                String services = doc.getString("services");
                                String cancelReason = doc.getString("cancelReason");

                                if ("Cancelled".equals(status)) {
                                    cancelledCount.incrementAndGet();
                                    cancelledList.append("❌ ").append(time).append(" - ").append(name).append("\n");
                                    cancelledList.append("📞 Phone: ").append(phone).append("\n");
                                    cancelledList.append("⚠️ Reason: ").append(cancelReason != null ? cancelReason : "No reason").append("\n");
                                    cancelledList.append("---------------------------\n");
                                } else {
                                    confirmedCount.incrementAndGet();
                                    confirmedList.append("⏰ ").append(time).append(" - ").append(name).append("\n");
                                    confirmedList.append("📞 Phone: ").append(phone).append("\n");
                                    confirmedList.append("✂️ Services: ").append(services != null ? services : "None").append("\n");
                                    confirmedList.append("---------------------------\n");
                                }
                            }

                            if (pendingTasks.decrementAndGet() == 0) {
                                updateFinalUI(confirmedCount.get(), confirmedList, cancelledCount.get(), cancelledList);
                            }
                        });
                    }
                });
    }

    private void updateFinalUI(int confCount, StringBuilder confList, int cancCount, StringBuilder cancList) {
        StringBuilder finalOutput = new StringBuilder();

        // Include special status note at the top if it exists
        if (!specialStatusNote.isEmpty()) {
            finalOutput.append(specialStatusNote).append("<br>");
        }

        // Section 1: Confirmed Appointments
        if (confCount == 0) {
            finalOutput.append("<b>No appointments yet</b><br><br>");
        } else {
            finalOutput.append("✅ --- Confirmed Appointments ---<br><br>");
            finalOutput.append(confList.toString().replace("\n", "<br>"));
        }

        // Section 2: Cancelled (Shown only if they exist)
        if (cancCount > 0) {
            finalOutput.append("<br>❌ --- Cancelled Appointments ---<br><br>");
            finalOutput.append(cancList.toString().replace("\n", "<br>"));
        }

        tvSummary.setText(Html.fromHtml(finalOutput.toString()));
    }

    private String formatToClosureKey(String date) {
        try {
            SimpleDateFormat in = new SimpleDateFormat("d/M/yyyy", Locale.ENGLISH);
            SimpleDateFormat out = new SimpleDateFormat("yyyy-MM-dd", Locale.ENGLISH);
            return out.format(in.parse(date));
        } catch (Exception e) { return date; }
    }

    private String getDayNameFromDate(String dateStr) {
        try {
            Calendar cal = Calendar.getInstance();
            cal.setTime(new SimpleDateFormat("dd/MM/yyyy", Locale.ENGLISH).parse(dateStr));
            return new SimpleDateFormat("EEEE", Locale.ENGLISH).format(cal.getTime());
        } catch (Exception e) { return ""; }
    }
}