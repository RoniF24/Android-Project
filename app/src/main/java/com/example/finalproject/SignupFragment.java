package com.example.finalproject;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.util.Log;
import android.util.Patterns;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.RadioGroup;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.Navigation;

import com.google.android.material.button.MaterialButton;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.firestore.FirebaseFirestore;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;

public class SignupFragment extends Fragment {
    private static final String TAG = "SignupFragment";
    private ImageView ivProfile;
    private ProgressBar progressBar;
    private MaterialButton btnSignup;
    private EditText etFullName, etEmail, etPhone, etPassword;
    private RadioGroup rgGender;
    private CheckBox cbIsManager;
    private Uri selectedImageUri;
    private FirebaseAuth auth;
    private FirebaseFirestore db;

    private final ActivityResultLauncher<String> pickImageLauncher =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) {
                    selectedImageUri = uri;
                    ivProfile.setImageURI(uri);
                }
            });

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_signup, container, false);

        auth = FirebaseAuth.getInstance();
        db = FirebaseFirestore.getInstance();

        // Init UI components
        ivProfile = view.findViewById(R.id.ivProfile);
        progressBar = view.findViewById(R.id.progressBar);
        btnSignup = view.findViewById(R.id.btnSignup);
        etFullName = view.findViewById(R.id.etFullName);
        etEmail = view.findViewById(R.id.etEmail);
        etPhone = view.findViewById(R.id.etPhone);
        etPassword = view.findViewById(R.id.etPassword);
        rgGender = view.findViewById(R.id.rgGender);
        cbIsManager = view.findViewById(R.id.cbIsManager);

        MaterialButton btnChooseImage = view.findViewById(R.id.btnChooseImage);
        MaterialButton btnRemoveImage = view.findViewById(R.id.btnRemoveImage);
        TextView tvGoToLogin = view.findViewById(R.id.tvGoToLogin);

        btnChooseImage.setOnClickListener(v -> pickImageLauncher.launch("image/*"));
        btnRemoveImage.setOnClickListener(v -> {
            selectedImageUri = null;
            ivProfile.setImageResource(android.R.drawable.ic_menu_gallery);
        });

        tvGoToLogin.setOnClickListener(v ->
                Navigation.findNavController(view).navigate(R.id.action_signupFragment_to_loginFragment));

        btnSignup.setOnClickListener(v -> handleSignup());

        return view;
    }

    // Comprehensive validation logic
    private boolean validateInputs() {
        String name = etFullName.getText().toString().trim();
        String email = etEmail.getText().toString().trim();
        String phone = etPhone.getText().toString().trim();
        String pass = etPassword.getText().toString().trim();

        if (name.isEmpty() || !name.contains(" ")) {
            etFullName.setError("Enter full name (First & Last)");
            return false;
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(email).matches()) {
            etEmail.setError("Enter a valid email");
            return false;
        }
        if (!phone.matches("^0[0-9]{9}$")) {
            etPhone.setError("Enter valid 10-digit phone");
            return false;
        }
        if (pass.length() < 6) {
            etPassword.setError("Password must be 6+ chars");
            return false;
        }
        if (rgGender.getCheckedRadioButtonId() == -1) {
            Toast.makeText(getContext(), "Please select gender", Toast.LENGTH_SHORT).show();
            return false;
        }
        return true;
    }

    private void handleSignup() {
        if (!validateInputs()) return;

        // Feedback: Start loading
        progressBar.setVisibility(View.VISIBLE);
        btnSignup.setEnabled(false);

        String email = etEmail.getText().toString().trim();
        String password = etPassword.getText().toString().trim();

        auth.createUserWithEmailAndPassword(email, password)
                .addOnCompleteListener(task -> {
                    if (task.isSuccessful()) {
                        saveUserToFirestore();
                    } else {
                        progressBar.setVisibility(View.GONE);
                        btnSignup.setEnabled(true);
                        if (task.getException() instanceof FirebaseAuthUserCollisionException) {
                            etEmail.setError("Email already exists");
                        }
                    }
                });
    }

    private void saveUserToFirestore() {
        String uid = auth.getCurrentUser().getUid();
        String gender = (rgGender.getCheckedRadioButtonId() == R.id.rbFemale) ? "Female" : "Male";

        String base64Image = (selectedImageUri != null) ? imageUriToBase64(selectedImageUri) : "";

        User newUser = new User(uid, etFullName.getText().toString().trim(),
                etEmail.getText().toString().trim(),
                etPhone.getText().toString().trim(),
                gender, cbIsManager.isChecked());
        newUser.setPhotoUrl(base64Image);

        db.collection("Users").document(uid).set(newUser)
                .addOnSuccessListener(aVoid -> {
                    progressBar.setVisibility(View.GONE);
                    Toast.makeText(getContext(), "Success!", Toast.LENGTH_SHORT).show();
                    Navigation.findNavController(getView()).navigate(R.id.action_signupFragment_to_loginFragment);
                })
                .addOnFailureListener(e -> {
                    progressBar.setVisibility(View.GONE);
                    btnSignup.setEnabled(true);
                    Toast.makeText(getContext(), "Save failed", Toast.LENGTH_SHORT).show();
                });
    }

    private String imageUriToBase64(Uri uri) {
        try {
            InputStream is = requireContext().getContentResolver().openInputStream(uri);
            Bitmap bitmap = BitmapFactory.decodeStream(is);
            // Resize for Firestore
            Bitmap resized = Bitmap.createScaledBitmap(bitmap, 400, (int)(400.0/bitmap.getWidth()*bitmap.getHeight()), true);
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            resized.compress(Bitmap.CompressFormat.JPEG, 70, bos);
            return Base64.encodeToString(bos.toByteArray(), Base64.DEFAULT);
        } catch (Exception e) { return ""; }
    }
}