package com.example.finalproject;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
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

    private TextView tvBusinessAddressHome, tvBusinessPhoneHome;
    private MaterialCardView cardBusinessInfo;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_home, container, false);

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        MaterialCardView cardProfileHeader = view.findViewById(R.id.cardProfileHeader);
        TextView tvProfileName = view.findViewById(R.id.tvProfileName);
        ImageView imgProfileHome = view.findViewById(R.id.imgProfileHome);
        TextView tvWelcome = view.findViewById(R.id.tvWelcome);
        TextView tvNextAppointmentInfo = view.findViewById(R.id.tvNextAppointmentInfo);
        TextView tvBookNowLabel = view.findViewById(R.id.tvBookNowLabel);
        TextView tvMyAppointmentsLabel = view.findViewById(R.id.tvMyAppointmentsLabel);

        tvBusinessAddressHome = view.findViewById(R.id.tvBusinessAddressHome);
        tvBusinessPhoneHome = view.findViewById(R.id.tvBusinessPhoneHome);
        cardBusinessInfo = view.findViewById(R.id.cardBusinessInfo);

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
                    String photoUrlBase64 = doc.getString("photoUrl");

                    tvWelcome.setText("Hello, " + fullName + "!");
                    tvProfileName.setText(fullName != null ? fullName : "User");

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

                    if (isManager) {
                        cardUpcoming.setVisibility(View.GONE);
                        cardBusinessInfo.setVisibility(View.GONE);
                        cardConstraints.setVisibility(View.VISIBLE);
                        cardManageServices.setVisibility(View.VISIBLE);
                        tvBookNowLabel.setText("Weekly Schedule");
                        tvMyAppointmentsLabel.setText("All Appointments");
                    } else {
                        cardConstraints.setVisibility(View.GONE);
                        cardManageServices.setVisibility(View.GONE);
                        checkUpcomingAppointment(tvNextAppointmentInfo, cardUpcoming);
                        loadBusinessDetails();
                        tvBookNowLabel.setText("Book Now");
                        tvMyAppointmentsLabel.setText("My List");
                    }
                }
            });
        }

        tvBusinessPhoneHome.setOnClickListener(v -> {
            String phone = tvBusinessPhoneHome.getText().toString();
            if (!phone.isEmpty() && !phone.contains("set") && !phone.contains("Loading")) {
                Intent intent = new Intent(Intent.ACTION_DIAL);
                intent.setData(Uri.parse("tel:" + phone));
                startActivity(intent);
            }
        });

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

    private void loadBusinessDetails() {
        db.collection("Users")
                .whereEqualTo("isManager", true)
                .limit(1)
                .get()
                .addOnSuccessListener(querySnapshot -> {
                    if (!querySnapshot.isEmpty()) {
                        DocumentSnapshot managerDoc = querySnapshot.getDocuments().get(0);

                        // Sync: Keys must match ProfileFragment updates
                        String address = managerDoc.getString("businessAddress");
                        String phone = managerDoc.getString("businessPhone");

                        tvBusinessAddressHome.setText(address != null && !address.isEmpty() ? address : "Address not set");
                        tvBusinessPhoneHome.setText(phone != null && !phone.isEmpty() ? phone : "Phone not set");
                        cardBusinessInfo.setVisibility(View.VISIBLE);
                    } else {
                        cardBusinessInfo.setVisibility(View.GONE);
                    }
                });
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