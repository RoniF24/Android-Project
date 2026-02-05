package com.example.finalproject;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;
import com.google.android.material.button.MaterialButton;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.QueryDocumentSnapshot;
import java.util.HashMap;
import java.util.Map;

public class ManageServicesFragment extends Fragment {

    private FirebaseFirestore db;
    private LinearLayout layoutServicesContainer;
    private EditText etName, etDuration;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_manage_services, container, false);

        db = FirebaseFirestore.getInstance();
        layoutServicesContainer = view.findViewById(R.id.layoutServicesContainer);
        etName = view.findViewById(R.id.etServiceName);
        etDuration = view.findViewById(R.id.etServiceDuration);

        MaterialButton btnAdd = view.findViewById(R.id.btnAddService);
        MaterialButton btnBack = view.findViewById(R.id.btnBackHome);

        // 1. Back navigation
        btnBack.setOnClickListener(v ->
                Navigation.findNavController(v).navigate(R.id.action_manageServicesFragment_to_homeFragment));

        // 2. Add service button
        btnAdd.setOnClickListener(v -> addNewService());

        // 3. Initial load of services from Firestore
        loadServices();

        return view;
    }

    private void addNewService() {
        String name = etName.getText().toString().trim();
        String durationStr = etDuration.getText().toString().trim();

        if (name.isEmpty() || durationStr.isEmpty()) {
            Toast.makeText(getContext(), "Please fill all fields", Toast.LENGTH_SHORT).show();
            return;
        }

        int duration = Integer.parseInt(durationStr);

        // Prepare service data for Firestore
        Map<String, Object> service = new HashMap<>();
        service.put("name", name);
        service.put("duration", duration);

        db.collection("Services").add(service)
                .addOnSuccessListener(documentReference -> {
                    Toast.makeText(getContext(), "Service Added!", Toast.LENGTH_SHORT).show();
                    etName.setText(""); // Clear input
                    etDuration.setText(""); // Clear input
                    loadServices(); // Refresh list
                })
                .addOnFailureListener(e -> Toast.makeText(getContext(), "Error saving service", Toast.LENGTH_SHORT).show());
    }

    private void loadServices() {
        db.collection("Services").get().addOnSuccessListener(querySnapshot -> {
            layoutServicesContainer.removeAllViews(); // Clear current UI list

            for (QueryDocumentSnapshot doc : querySnapshot) {
                // Inflate the custom row layout
                View itemView = getLayoutInflater().inflate(R.layout.item_service_manage, null);

                TextView tvInfo = itemView.findViewById(R.id.tvServiceInfo);
                MaterialButton btnDelete = itemView.findViewById(R.id.btnDeleteService);

                String name = doc.getString("name");
                long duration = doc.getLong("duration");
                tvInfo.setText(name + " (" + duration + " min)");

                // Delete logic from Firestore
                btnDelete.setOnClickListener(v -> {
                    db.collection("Services").document(doc.getId()).delete()
                            .addOnSuccessListener(aVoid -> loadServices()); // Refresh after delete
                });

                layoutServicesContainer.addView(itemView);
            }
        });
    }
}