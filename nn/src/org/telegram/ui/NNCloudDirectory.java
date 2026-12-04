package org.telegram.ui;

import android.content.Context;

import org.telegram.messenger.BuildVars;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.TaskCompletionSource;
import com.google.firebase.auth.AuthResult;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.QuerySnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.functions.FirebaseFunctions;
import com.google.firebase.functions.HttpsCallableResult;

import java.util.HashMap;
import java.util.Map;

/**
 * NN cloud directory. Firebase identity is installation-scoped until a user
 * upgrades it to a permanent Firebase sign-in method.
 */
public final class NNCloudDirectory {
    private NNCloudDirectory() {
    }

    private static <T> Task<T> cloudUnavailable() {
        TaskCompletionSource<T> source = new TaskCompletionSource<>();
        source.setException(new IllegalStateException("NN Cloud is not configured in this build."));
        return source.getTask();
    }

    public static Task<AuthResult> ensureSignedIn(Context context) {
        if (!BuildVars.NN_CLOUD_ENABLED) {
            return cloudUnavailable();
        }
        FirebaseAuth auth = FirebaseAuth.getInstance();
        if (auth.getCurrentUser() != null) {
            TaskCompletionSource<AuthResult> source = new TaskCompletionSource<>();
            source.setResult(null);
            return source.getTask();
        }
        return auth.signInAnonymously();
    }

    public static String getCurrentUid() {
        FirebaseAuth auth = FirebaseAuth.getInstance();
        return auth.getCurrentUser() == null ? "" : auth.getCurrentUser().getUid();
    }

    public static Task<String> getCurrentRole(Context context) {
        TaskCompletionSource<String> source = new TaskCompletionSource<>();
        ensureSignedIn(context).addOnSuccessListener(result -> {
            FirebaseAuth auth = FirebaseAuth.getInstance();
            if (auth.getCurrentUser() == null) {
                source.setResult("user");
                return;
            }
            auth.getCurrentUser().getIdToken(true)
                    .addOnSuccessListener(token -> {
                        Object role = token.getClaims().get("nnRole");
                        source.setResult(role instanceof String ? (String) role : "user");
                    })
                    .addOnFailureListener(source::setException);
        }).addOnFailureListener(source::setException);
        return source.getTask();
    }

    public static Task<DocumentSnapshot> getPublicProfile(Context context, long telegramUserId) {
        TaskCompletionSource<DocumentSnapshot> source = new TaskCompletionSource<>();
        ensureSignedIn(context).addOnSuccessListener(result ->
                FirebaseFirestore.getInstance()
                        .collection("nnPublicProfiles")
                        .document(String.valueOf(telegramUserId))
                        .get()
                        .addOnSuccessListener(source::setResult)
                        .addOnFailureListener(source::setException)
        ).addOnFailureListener(source::setException);
        return source.getTask();
    }

    public static Task<QuerySnapshot> getAdmins() {
        if (!BuildVars.NN_CLOUD_ENABLED) {
            return cloudUnavailable();
        }
        return FirebaseFirestore.getInstance()
                .collection("nnUserDirectory")
                .whereEqualTo("role", "admin")
                .get();
    }

    public static Task<HttpsCallableResult> setRole(String uid, String role) {
        if (!BuildVars.NN_CLOUD_ENABLED) {
            return cloudUnavailable();
        }
        Map<String, Object> data = new HashMap<>();
        data.put("uid", uid);
        data.put("role", role);
        return FirebaseFunctions.getInstance()
                .getHttpsCallable("setNnRole")
                .call(data);
    }

    public static Task<HttpsCallableResult> setPublicProfile(String telegramUserId, String virtualNumber) {
        if (!BuildVars.NN_CLOUD_ENABLED) {
            return cloudUnavailable();
        }
        Map<String, Object> data = new HashMap<>();
        data.put("telegramUserId", telegramUserId);
        data.put("virtualNumber", virtualNumber);
        return FirebaseFunctions.getInstance()
                .getHttpsCallable("setNnPublicProfile")
                .call(data);
    }
}
