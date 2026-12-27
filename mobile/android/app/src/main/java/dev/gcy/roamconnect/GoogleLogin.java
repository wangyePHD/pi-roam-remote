package dev.gcy.roamconnect;

import android.accounts.Account;
import android.accounts.AccountManager;
import android.accounts.AuthenticatorException;
import android.accounts.OperationCanceledException;
import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import javax.net.ssl.HttpsURLConnection;

/** Android's Google authenticator owns the OAuth grant. Pi remote keeps no password or access token. */
final class GoogleLogin {
    private static final String TYPE = "com.google";
    private static final String SCOPES = "oauth2:openid https://www.googleapis.com/auth/userinfo.email";
    interface Result {
        void verified(String id, String email);
        void unavailable(String email);
        void cancelled();
    }

    static boolean available(Activity host) {
        for (android.accounts.AuthenticatorDescription service : AccountManager.get(host).getAuthenticatorTypes()) {
            if (TYPE.equals(service.type)) return true;
        }
        return false;
    }

    static Intent choose() {
        return AccountManager.newChooseAccountIntent(null, null, new String[]{TYPE},
                "选择用于 Pi remote 设备列表的 Google 账号", null, null, null);
    }

    static boolean present(Activity host, String email) {
        for (Account account : AccountManager.get(host).getAccountsByType(TYPE)) {
            if (email.equalsIgnoreCase(account.name)) return true;
        }
        return false;
    }

    static void verify(Activity host, Intent data, Result callback) {
        String email = data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
        if (email == null || !TYPE.equals(data.getStringExtra(AccountManager.KEY_ACCOUNT_TYPE))
                || !present(host, email)) {
            callback.unavailable(null);
            return;
        }
        AccountManager accounts = AccountManager.get(host);
        try {
            accounts.getAuthToken(new Account(email, TYPE), SCOPES, new Bundle(), host, future -> {
                if (host.isDestroyed() || host.isFinishing()) return;
                try {
                    String token = future.getResult().getString(AccountManager.KEY_AUTHTOKEN);
                    if (token == null || token.isEmpty()) { callback.unavailable(email); return; }
                    new Thread(() -> {
                        String subject = userId(token, email);
                        host.runOnUiThread(() -> {
                            if (host.isDestroyed() || host.isFinishing()) return;
                            if (subject != null) callback.verified(subject, email);
                            else callback.unavailable(email);
                        });
                    }, "GoogleUserInfo").start();
                } catch (OperationCanceledException ignored) {
                    callback.cancelled();
                } catch (IOException | AuthenticatorException | SecurityException error) {
                    callback.unavailable(email);
                }
            }, null);
        } catch (SecurityException unavailable) {
            callback.unavailable(email);
        }
    }

    private static String userId(String token, String expectedEmail) {
        try {
            HttpsURLConnection http = (HttpsURLConnection) new URL("https://openidconnect.googleapis.com/v1/userinfo").openConnection();
            http.setConnectTimeout(8000);
            http.setReadTimeout(8000);
            http.setUseCaches(false);
            http.setInstanceFollowRedirects(false);
            http.setRequestProperty("Authorization", "Bearer " + token);
            try {
                if (http.getResponseCode() != 200) return null;
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(http.getInputStream(), StandardCharsets.UTF_8))) {
                    StringBuilder payload = new StringBuilder();
                    String line;
                    while ((line = reader.readLine()) != null) payload.append(line);
                    JSONObject user = new JSONObject(payload.toString());
                    if (!user.optBoolean("email_verified") || !expectedEmail.equalsIgnoreCase(user.optString("email"))) return null;
                    String id = user.optString("sub");
                    return id.isEmpty() ? null : id;
                }
            } finally { http.disconnect(); }
        } catch (IOException | JSONException error) {
            return null;
        }
    }
}
