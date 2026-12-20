package com.example.umrenthub;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.ComponentActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;

public class LoginActivity extends ComponentActivity {

    private FirebaseAuth auth;
    private EditText etEmail, etPassword;
    private Button btnLogin, btnRegister;
    private ProgressBar progress;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        auth = FirebaseAuth.getInstance();

        // FR1.3: if already signed in and verified, skip the login screen
        FirebaseUser current = auth.getCurrentUser();
        if (current != null && current.isEmailVerified()) {
            new UserRepository().ensureProfile(current); // NEW: make sure users/{uid} exists
            openMarketplace();
            return;
        }

        setContentView(R.layout.activity_login);
        etEmail = findViewById(R.id.etEmail);
        etPassword = findViewById(R.id.etPassword);
        btnLogin = findViewById(R.id.btnLogin);
        btnRegister = findViewById(R.id.btnRegister);
        progress = findViewById(R.id.progress);
        TextView tvForgot = findViewById(R.id.tvForgot);

        btnLogin.setOnClickListener(v -> login());
        btnRegister.setOnClickListener(v -> register());
        tvForgot.setOnClickListener(v -> resetPassword());
    }

    // FR1.1 + NFR2: only @siswa.um.edu.my emails are accepted.
    // Reuses the Kotlin SecurityGuard object (Kotlin objects are called via INSTANCE from Java).
    private boolean isUmEmail(String email) {
        if (!SecurityGuard.INSTANCE.isValidUmEmail(email)) {
            etEmail.setError("Please use your @siswa.um.edu.my email");
            return false;
        }
        return true;
    }

    private boolean isValidPassword(String password) {
        if (password.length() < 6) {
            etPassword.setError("At least 6 characters");
            return false;
        }
        return true;
    }

    private void register() {
        String email = text(etEmail);
        String password = text(etPassword);
        if (!isUmEmail(email) || !isValidPassword(password)) return;

        setLoading(true);
        auth.createUserWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> {
                    FirebaseUser user = result.getUser();
                    if (user == null) { setLoading(false); return; }
                    // Proves the student really owns this UM email
                    user.sendEmailVerification().addOnCompleteListener(task -> {
                        auth.signOut();
                        setLoading(false);
                        toast("Account created! Check your Siswa inbox and click the verification link, then log in.");
                    });
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    toast("Sign-up failed: " + e.getMessage());
                });
    }

    private void login() {
        String email = text(etEmail);
        String password = text(etPassword);
        if (!isUmEmail(email) || !isValidPassword(password)) return;

        setLoading(true);
        auth.signInWithEmailAndPassword(email, password)
                .addOnSuccessListener(result -> {
                    FirebaseUser user = result.getUser();
                    if (user != null && user.isEmailVerified()) {
                        // NEW: create the Firestore profile on first login, then open the app
                        new UserRepository().ensureProfile(user)
                                .addOnCompleteListener(t -> {
                                    if (!t.isSuccessful()) {
                                        toast("Profile could not be saved: " + t.getException().getMessage());
                                    }
                                    openMarketplace();
                                });
                    } else {
                        // NEW: resend the verification link
                        if (user != null) {
                            user.sendEmailVerification();
                        }
                        auth.signOut();
                        setLoading(false);
                        toast("Please verify your UM email first. We've sent the link again — check Inbox and Junk.");
                    }
                })
                .addOnFailureListener(e -> {
                    setLoading(false);
                    toast("Login failed: " + e.getMessage());
                });
    }

    // FR1.2: password reset by email
    private void resetPassword() {
        String email = text(etEmail);
        if (!isUmEmail(email)) return;

        setLoading(true);
        auth.sendPasswordResetEmail(email)
                .addOnCompleteListener(task -> {
                    setLoading(false);
                    toast(task.isSuccessful()
                            ? "Password reset link sent to " + email
                            : "Could not send reset email: " + task.getException().getMessage());
                });
    }

    private void openMarketplace() {
        startActivity(new Intent(this, MainActivity.class));
        finish(); // pressing Back won't return to the login screen
    }

    private void setLoading(boolean loading) {
        progress.setVisibility(loading ? View.VISIBLE : View.GONE);
        btnLogin.setEnabled(!loading);
        btnRegister.setEnabled(!loading);
    }

    private String text(EditText field) {
        return field.getText().toString().trim();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}