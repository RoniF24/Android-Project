package com.example.finalproject;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.button.MaterialButtonToggleGroup;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.DocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class MyListFragment extends Fragment {

    private FirebaseFirestore db;
    private FirebaseAuth auth;
    private LinearLayout appointmentsContainer;
    private TextView tvEmptyList;
    private MaterialButtonToggleGroup toggleGroup;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_my_list, container, false);

        db = FirebaseFirestore.getInstance();
        auth = FirebaseAuth.getInstance();
        appointmentsContainer = view.findViewById(R.id.layoutAppointmentsContainer);
        tvEmptyList = view.findViewById(R.id.tvEmptyList);
        toggleGroup = view.findViewById(R.id.toggleGroup);

        MaterialButton btnBack = view.findViewById(R.id.btnBackHome);
        btnBack.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_myListFragment_to_homeFragment));

        toggleGroup.addOnButtonCheckedListener((group, checkedId, isChecked) -> {
            if (isChecked) {
                loadAppointments(inflater);
            }
        });

        loadAppointments(inflater);
        return view;
    }

    private void loadAppointments(LayoutInflater inflater) {
        if (auth.getCurrentUser() == null) return;
        String uid = auth.getCurrentUser().getUid();

        db.collection("Appointments")
                .whereEqualTo("userId", uid)
                .get()
                .addOnSuccessListener(queryDocumentSnapshots -> {
                    appointmentsContainer.removeAllViews();
                    if (queryDocumentSnapshots.isEmpty()) {
                        tvEmptyList.setVisibility(View.VISIBLE);
                        tvEmptyList.setText("No appointments found.");
                        return;
                    }

                    List<DocumentSnapshot> docs = new ArrayList<>(queryDocumentSnapshots.getDocuments());

                    Collections.sort(docs, (d1, d2) -> {
                        try {
                            SimpleDateFormat sdf = new SimpleDateFormat("d/M/yyyy HH:mm", Locale.ENGLISH);
                            Date date1 = sdf.parse(d1.getString("date") + " " + d1.getString("time"));
                            Date date2 = sdf.parse(d2.getString("date") + " " + d2.getString("time"));
                            return date1.compareTo(date2);
                        } catch (Exception e) { return 0; }
                    });

                    Date now = new Date();
                    boolean hasItemsInCurrentTab = false;
                    int checkedId = toggleGroup.getCheckedButtonId();

                    for (DocumentSnapshot doc : docs) {
                        try {
                            SimpleDateFormat sdf = new SimpleDateFormat("d/M/yyyy HH:mm", Locale.ENGLISH);
                            Date appDate = sdf.parse(doc.getString("date") + " " + doc.getString("time"));
                            String status = doc.getString("status");

                            boolean shouldShow = false;

                            // לוגיקת סינון לפי הלשונית שנבחרה
                            if (checkedId == R.id.btnUpcoming) {
                                // תורים עתידיים שטרם בוטלו
                                shouldShow = "Confirmed".equals(status) && appDate.after(now);
                            } else if (checkedId == R.id.btnCancelled) {
                                // לשונית ביטולים: מציגה את כל מה שבוטל
                                shouldShow = "Cancelled".equals(status);
                            } else {
                                // היסטוריה: תורים מהעבר שאושרו
                                shouldShow = "Confirmed".equals(status) && appDate.before(now);
                            }

                            if (shouldShow) {
                                hasItemsInCurrentTab = true;
                                View itemView = inflater.inflate(R.layout.item_appointment, null);
                                setupAppointmentItem(itemView, doc, status, (checkedId == R.id.btnUpcoming));
                                appointmentsContainer.addView(itemView);
                            }
                        } catch (Exception e) { e.printStackTrace(); }
                    }

                    tvEmptyList.setVisibility(hasItemsInCurrentTab ? View.GONE : View.VISIBLE);
                    updateEmptyStateText(checkedId);

                }).addOnFailureListener(e -> Toast.makeText(getContext(), "Error loading list", Toast.LENGTH_SHORT).show());
    }

    private void updateEmptyStateText(int checkedId) {
        if (checkedId == R.id.btnUpcoming) tvEmptyList.setText("No upcoming appointments.");
        else if (checkedId == R.id.btnCancelled) tvEmptyList.setText("No cancelled appointments.");
        else tvEmptyList.setText("No appointment history found.");
    }

    private void setupAppointmentItem(View itemView, DocumentSnapshot doc, String status, boolean isUpcomingTab) {
        TextView tvDetails = itemView.findViewById(R.id.tvAppointmentDetails);
        MaterialButton btnEdit = itemView.findViewById(R.id.btnEditAppointment);
        MaterialButton btnCancel = itemView.findViewById(R.id.btnCancelAppointment);

        StringBuilder info = new StringBuilder(doc.getString("date") + " at " + doc.getString("time"));

        // הצגת סיבת הביטול אם הסטטוס הוא Cancelled
        if ("Cancelled".equals(status)) {
            String reason = doc.getString("cancelReason");
            info.append("\n❌ Status: Cancelled");
            info.append("\n⚠️ Reason: ").append(reason != null ? reason : "Not specified");
            tvDetails.setTextColor(android.graphics.Color.RED);
        } else {
            tvDetails.setTextColor(android.graphics.Color.parseColor("#1F2A44"));
        }

        tvDetails.setText(info.toString());

        // כפתורי ניהול מופיעים רק בלשונית Upcoming
        if (!isUpcomingTab) {
            btnEdit.setVisibility(View.GONE);
            btnCancel.setVisibility(View.GONE);
        } else {
            btnEdit.setVisibility(View.VISIBLE);
            btnCancel.setVisibility(View.VISIBLE);

            btnEdit.setOnClickListener(v -> {
                Bundle b = new Bundle();
                b.putString("appointmentId", doc.getId());
                Navigation.findNavController(v).navigate(R.id.action_myListFragment_to_bookingFragment, b);
            });

            btnCancel.setOnClickListener(v -> showCancelDialog(doc.getId()));
        }
    }

    private void showCancelDialog(String docId) {
        View dialogView = getLayoutInflater().inflate(R.layout.dialog_cancel, null);
        android.widget.Spinner spinner = dialogView.findViewById(R.id.spinnerReasons);
        android.widget.EditText etOther = dialogView.findViewById(R.id.etOtherReason);

        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override
            public void onItemSelected(android.widget.AdapterView<?> parent, View view, int position, long id) {
                etOther.setVisibility(position == 2 ? View.VISIBLE : View.GONE);
            }
            @Override
            public void onNothingSelected(android.widget.AdapterView<?> parent) {}
        });

        new android.app.AlertDialog.Builder(getContext())
                .setTitle("Cancel Appointment")
                .setView(dialogView)
                .setPositiveButton("Confirm", (dialog, which) -> {
                    String selectedReason = spinner.getSelectedItem().toString();
                    String finalReason = (spinner.getSelectedItemPosition() == 2) ? etOther.getText().toString() : selectedReason;

                    if (finalReason.isEmpty()) {
                        Toast.makeText(getContext(), "Please provide a reason", Toast.LENGTH_SHORT).show();
                        return;
                    }

                    Map<String, Object> updates = new HashMap<>();
                    updates.put("status", "Cancelled");
                    updates.put("cancelReason", finalReason); // שמירת סיבת הביטול

                    db.collection("Appointments").document(docId).update(updates)
                            .addOnSuccessListener(aVoid -> {
                                Toast.makeText(getContext(), "Appointment cancelled", Toast.LENGTH_SHORT).show();
                                loadAppointments(getLayoutInflater());
                            });
                })
                .setNegativeButton("Back", null)
                .show();
    }
}