package com.example.finalproject;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.util.Base64;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.DocumentSnapshot;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class HomeFragment extends Fragment {
    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private boolean isManager = false;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_home, container, false);

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // Initialize UI components
        MaterialCardView cardProfileHeader = view.findViewById(R.id.cardProfileHeader);
        TextView tvProfileName = view.findViewById(R.id.tvProfileName);
        ImageView imgProfileHome = view.findViewById(R.id.imgProfileHome);
        TextView tvWelcome = view.findViewById(R.id.tvWelcome);
        TextView tvNextAppointmentInfo = view.findViewById(R.id.tvNextAppointmentInfo);
        TextView tvBookNowLabel = view.findViewById(R.id.tvBookNowLabel);
        TextView tvMyAppointmentsLabel = view.findViewById(R.id.tvMyAppointmentsLabel);

        MaterialCardView cardBookNow = view.findViewById(R.id.cardBookNow);
        MaterialCardView cardMyAppointments = view.findViewById(R.id.cardMyAppointments);
        MaterialCardView cardConstraints = view.findViewById(R.id.cardConstraints);
        MaterialCardView cardManageServices = view.findViewById(R.id.cardManageServices);
        MaterialCardView cardUpcoming = view.findViewById(R.id.cardUpcomingAppointment);
        MaterialButton btnLogout = view.findViewById(R.id.btnLogout);

        if (auth.getCurrentUser() != null) {
            String uid = auth.getCurrentUser().getUid();

            db.collection("Users").document(uid).get().addOnSuccessListener(doc -> {
                if (doc.exists()) {
                    String fullName = doc.getString("fullName");
                    String photoUrlBase64 = doc.getString("photoUrl"); // Get Base64 string

                    tvWelcome.setText("Hello, " + fullName + "!");
                    tvProfileName.setText(fullName != null ? fullName : "User");

                    // Decode and set profile image
                    if (photoUrlBase64 != null && !photoUrlBase64.isEmpty()) {
                        try {
                            byte[] decodedString = Base64.decode(photoUrlBase64, Base64.DEFAULT);
                            Bitmap decodedByte = BitmapFactory.decodeByteArray(decodedString, 0, decodedString.length);
                            imgProfileHome.setImageBitmap(decodedByte);
                        } catch (Exception e) {
                            imgProfileHome.setImageResource(android.R.drawable.ic_menu_gallery);
                        }
                    }

                    Boolean managerFlag = doc.getBoolean("isManager");
                    isManager = (managerFlag != null && managerFlag);

                    // Manager UI Logic
                    if (isManager) {
                        cardUpcoming.setVisibility(View.GONE);
                        cardConstraints.setVisibility(View.VISIBLE);
                        cardManageServices.setVisibility(View.VISIBLE);
                        tvBookNowLabel.setText("Weekly Schedule");
                        tvMyAppointmentsLabel.setText("All Appointments");
                    } else {
                        cardConstraints.setVisibility(View.GONE);
                        cardManageServices.setVisibility(View.GONE);
                        checkUpcomingAppointment(tvNextAppointmentInfo, cardUpcoming);
                        tvBookNowLabel.setText("Book Now");
                        tvMyAppointmentsLabel.setText("My List");
                    }
                }
            });
        }

        // Navigation Listeners
        cardProfileHeader.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_homeFragment_to_profileFragment));

        cardBookNow.setOnClickListener(v -> {
            if (isManager)
                Navigation.findNavController(v).navigate(R.id.action_homeFragment_to_weeklyScheduleFragment);
            else
                Navigation.findNavController(v).navigate(R.id.action_homeFragment_to_bookingFragment);
        });

        cardMyAppointments.setOnClickListener(v -> {
            if (isManager)
                Navigation.findNavController(v).navigate(R.id.action_homeFragment_to_appointmentsListFragment);
            else
                Navigation.findNavController(v).navigate(R.id.action_homeFragment_to_myListFragment);
        });

        cardConstraints.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_homeFragment_to_managerConstraintsFragment));

        cardManageServices.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_homeFragment_to_manageServicesFragment));

        if (cardUpcoming != null) {
            cardUpcoming.setOnClickListener(v ->
                    Navigation.findNavController(v).navigate(R.id.action_homeFragment_to_myListFragment));
        }

        btnLogout.setOnClickListener(v -> {
            auth.signOut();
            Navigation.findNavController(v).navigate(R.id.action_homeFragment_to_loginFragment);
        });

        return view;
    }

    private void checkUpcomingAppointment(TextView tvInfo, View card) {
        if (auth.getCurrentUser() == null) return;
        String uid = auth.getCurrentUser().getUid();

        db.collection("Appointments")
                .whereEqualTo("userId", uid)
                .whereEqualTo("status", "Confirmed")
                .get()
                .addOnSuccessListener(query -> {
                    if (!query.isEmpty()) {
                        List<DocumentSnapshot> docs = new ArrayList<>(query.getDocuments());
                        Collections.sort(docs, (d1, d2) -> {
                            try {
                                SimpleDateFormat sdf = new SimpleDateFormat("d/M/yyyy HH:mm", Locale.ENGLISH);
                                Date date1 = sdf.parse(d1.getString("date") + " " + d1.getString("time"));
                                Date date2 = sdf.parse(d2.getString("date") + " " + d2.getString("time"));
                                return date1.compareTo(date2);
                            } catch (Exception e) { return 0; }
                        });

                        Date now = new Date();
                        DocumentSnapshot closest = null;
                        for (DocumentSnapshot d : docs) {
                            try {
                                SimpleDateFormat sdf = new SimpleDateFormat("d/M/yyyy HH:mm", Locale.ENGLISH);
                                Date appDate = sdf.parse(d.getString("date") + " " + d.getString("time"));
                                if (appDate.after(now)) {
                                    closest = d;
                                    break;
                                }
                            } catch (Exception e) {}
                        }

                        if (closest != null) {
                            tvInfo.setText("Next: " + closest.getString("date") + " at " + closest.getString("time"));
                            card.setVisibility(View.VISIBLE);
                        } else {
                            card.setVisibility(View.GONE);
                        }
                    } else {
                        card.setVisibility(View.GONE);
                    }
                });
    }
}