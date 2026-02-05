package com.example.finalproject;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.Base64;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;

import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;

public class ProfileFragment extends Fragment {

    private FirebaseAuth auth;
    private FirebaseFirestore db;
    private EditText etFullName, etEmail, etPhone;
    private ImageView imgProfile;
    private ProgressBar progressBar;
    private MaterialButton btnUpdate;
    private Uri newImageUri;

    private final ActivityResultLauncher<String> pickImageLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    newImageUri = uri;
                    imgProfile.setImageURI(uri);
                }
            });

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_profile, container, false);

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // Initialize UI
        etFullName = view.findViewById(R.id.etFullName);
        etEmail = view.findViewById(R.id.etEmail);
        etPhone = view.findViewById(R.id.etPhone);
        imgProfile = view.findViewById(R.id.imgProfile);
        progressBar = view.findViewById(R.id.progressBar);
        btnUpdate = view.findViewById(R.id.btnUpdateProfile);

        MaterialButton btnBack = view.findViewById(R.id.btnBack);
        MaterialButton btnChangeImage = view.findViewById(R.id.btnChangeImage);
        MaterialButton btnResetPassword = view.findViewById(R.id.btnResetPassword);

        // Lock email field as it shouldn't be edited here
        etEmail.setEnabled(false);

        loadUserData();

        btnChangeImage.setOnClickListener(v -> pickImageLauncher.launch("image/*"));
        btnUpdate.setOnClickListener(v -> updateProfileData());
        btnBack.setOnClickListener(v -> Navigation.findNavController(v).popBackStack());
        btnResetPassword.setOnClickListener(v -> sendPasswordReset());

        return view;
    }

    private void loadUserData() {
        if (auth.getCurrentUser() == null) return;
        String uid = auth.getCurrentUser().getUid();

        db.collection("Users").document(uid).get().addOnSuccessListener(doc -> {
            if (doc.exists()) {
                etFullName.setText(doc.getString("fullName"));
                etEmail.setText(doc.getString("email"));
                etPhone.setText(doc.getString("phone"));

                String photoUrl = doc.getString("photoUrl");
                if (photoUrl != null && !photoUrl.isEmpty()) {
                    try {
                        byte[] decodedString = Base64.decode(photoUrl, Base64.DEFAULT);
                        Bitmap bitmap = BitmapFactory.decodeByteArray(decodedString, 0, decodedString.length);
                        imgProfile.setImageBitmap(bitmap);
                    } catch (Exception e) {
                        imgProfile.setImageResource(android.R.drawable.ic_menu_gallery);
                    }
                }
            }
        });
    }

    // Check if user input is valid
    private boolean isInputValid() {
        String name = etFullName.getText().toString().trim();
        String phone = etPhone.getText().toString().trim();
        boolean isValid = true;

        if (name.isEmpty()) {
            etFullName.setError("Name is required");
            isValid = false;
        } else if (!name.contains(" ")) {
            etFullName.setError("Enter full name (First and Last)");
            isValid = false;
        }

        if (phone.isEmpty()) {
            etPhone.setError("Phone is required");
            isValid = false;
        } else if (!phone.matches("^0[0-9]{9}$")) {
            etPhone.setError("Enter a valid 10-digit phone number");
            isValid = false;
        }

        return isValid;
    }

    private void updateProfileData() {
        // Clear errors before check
        etFullName.setError(null);
        etPhone.setError(null);

        if (!isInputValid()) return;

        FirebaseUser user = auth.getCurrentUser();
        if (user == null) return;

        // UI Feedback: Show loading and disable button
        progressBar.setVisibility(View.VISIBLE);
        btnUpdate.setEnabled(false);

        Map<String, Object> updates = new HashMap<>();
        updates.put("fullName", etFullName.getText().toString().trim());
        updates.put("phone", etPhone.getText().toString().trim());

        if (newImageUri != null) {
            updates.put("photoUrl", imageUriToBase64(newImageUri));
        }

        // Save to Firestore
        db.collection("Users").document(user.getUid()).update(updates)
                .addOnSuccessListener(aVoid -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(getContext(), "Profile updated!", Toast.LENGTH_SHORT).show();
                    Navigation.findNavController(getView()).navigate(R.id.action_profileFragment_to_homeFragment);
                })
                .addOnFailureListener(e -> {
                    progressBar.setVisibility(View.GONE);
                    btnUpdate.setEnabled(true);
                    Toast.makeText(getContext(), "Update failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
                });
    }

    private void sendPasswordReset() {
        String email = etEmail.getText().toString().trim();
        if (email.isEmpty()) return;
        auth.sendPasswordResetEmail(email).addOnSuccessListener(aVoid ->
                Toast.makeText(getContext(), "Reset link sent!", Toast.LENGTH_SHORT).show());
    }

    private String imageUriToBase64(Uri uri) {
        try {
            Bitmap bitmap = MediaStore.Images.Media.getBitmap(requireContext().getContentResolver(), uri);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            // Compress for performance
            bitmap.compress(Bitmap.CompressFormat.JPEG, 25, out);
            return Base64.encodeToString(out.toByteArray(), Base64.DEFAULT);
        } catch (Exception e) { return ""; }
    }
}