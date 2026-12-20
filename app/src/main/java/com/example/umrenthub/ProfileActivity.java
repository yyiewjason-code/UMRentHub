package com.example.umrenthub;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class ProfileActivity extends ComponentActivity {

    private final UserRepository repo = new UserRepository();
    private FirebaseUser user;

    private EditText etName;
    private Spinner spFaculty, spCollege;
    private TextView tvEmail, tvMatric;
    private Button btnSave;
    private ProgressBar progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        // FR1.3: no profile screen without a signed-in user
        user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            goToLogin();
            return;
        }

        setContentView(R.layout.activity_profile);
        etName = findViewById(R.id.etName);
        spFaculty = findViewById(R.id.spFaculty);
        spCollege = findViewById(R.id.spCollege);
        tvEmail = findViewById(R.id.tvEmail);
        tvMatric = findViewById(R.id.tvMatric);
        btnSave = findViewById(R.id.btnSave);
        progress = findViewById(R.id.progress);
        Button btnSignOut = findViewById(R.id.btnSignOut);

        btnSave.setOnClickListener(v -> save());
        btnSignOut.setOnClickListener(v -> {
            FirebaseAuth.getInstance().signOut();
            goToLogin();
        });

        loadProfile();
    }

    private void loadProfile() {
        setLoading(true);
        repo.getProfile(user.getUid())
                .addOnSuccessListener(doc -> {
                    setLoading(false);
                    tvEmail.setText(user.getEmail());
                    tvMatric.setText("Matric: " + valueOr(doc.getString("matric"), "-"));
                    etName.setText(valueOr(doc.getString("name"), ""));
                    selectItem(spFaculty, R.array.faculties, doc.getString("faculty"));
                    selectItem(spCollege, R.array.colleges, doc.getString("college"));
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    toast("Could not load profile: " + e.getMessage());
                });
    }

    private void save() {
        String name = etName.getText().toString().trim();
        if (name.isEmpty()) {
            etName.setError("Please enter your name");
            return;
        }
        // Position 0 is the "Select ..." placeholder
        if (spFaculty.getSelectedItemPosition() == 0 || spCollege.getSelectedItemPosition() == 0) {
            toast("Please choose your faculty and college");
            return;
        }
        String faculty = spFaculty.getSelectedItem().toString();
        String college = spCollege.getSelectedItem().toString();

        setLoading(true);
        repo.updateProfile(user.getUid(), name, faculty, college)
                .addOnSuccessListener(v -> {
                    setLoading(false);
                    toast("Profile saved");
                    finish();
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    toast("Save failed: " + e.getMessage());
                });
    }

    private void selectItem(Spinner spinner, int arrayRes, String value) {
        if (value == null || value.isEmpty()) return;
        String[] items = getResources().getStringArray(arrayRes);
        for (int i = 0; i < items.length; i++) {
            if (items[i].equals(value)) {
                spinner.setSelection(i);
                return;
            }
        }
    }

    private void goToLogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        // Clear the back stack so Back can't return to the marketplace after signing out
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnSave.setEnabled(!loading);
    }

    private String valueOr(String value, String fallback) {
        return (value == null || value.isEmpty()) ? fallback : value;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}