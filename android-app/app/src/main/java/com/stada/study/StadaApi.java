package com.stada.study;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Tiny HTTP client built on Android's standard library; no networking package required. */
public final class StadaApi {
    public static final String BASE_URL = "https://stada-ten.vercel.app";

    public static final class Response {
        public final int status;
        public final JSONObject json;
        public final String sessionCookie;

        Response(int status, JSONObject json, String sessionCookie) {
            this.status = status;
            this.json = json;
            this.sessionCookie = sessionCookie;
        }

        public boolean ok() { return status >= 200 && status < 300; }
        public String errorMessage() { return json.optString("error", "خطای ارتباط با سرویس stada"); }
    }

    private StadaApi() {}

    public static Response request(String method, String path, String cookie, JSONObject body) throws IOException {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(BASE_URL + path);
            connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod(method);
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(16000);
            connection.setUseCaches(false);
            connection.setInstanceFollowRedirects(false);
            connection.setRequestProperty("Accept", "application/json");
            connection.setRequestProperty("User-Agent", "stada-android/1.0");
            if (cookie != null && !cookie.isEmpty()) {
                connection.setRequestProperty("Cookie", "bt_session=" + cookie);
            }
            if (body != null) {
                connection.setDoOutput(true);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                byte[] bytes = body.toString().getBytes(StandardCharsets.UTF_8);
                connection.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream out = connection.getOutputStream()) { out.write(bytes); }
            }
            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            String responseText = stream == null ? "{}" : readAll(stream);
            JSONObject json;
            try { json = responseText.trim().isEmpty() ? new JSONObject() : new JSONObject(responseText); }
            catch (JSONException ignored) { json = new JSONObject(); }
            String newCookie = parseSessionCookie(connection.getHeaderField("Set-Cookie"));
            return new Response(status, json, newCookie);
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    public static JSONObject json(Object... pairs) {
        JSONObject out = new JSONObject();
        for (int i = 0; i + 1 < pairs.length; i += 2) {
            try { out.put(String.valueOf(pairs[i]), pairs[i + 1]); }
            catch (JSONException ignored) { }
        }
        return out;
    }

    private static String parseSessionCookie(String header) {
        if (header == null) return null;
        for (String pair : header.split(";")) {
            String value = pair.trim();
            if (value.startsWith("bt_session=")) return value.substring("bt_session=".length());
        }
        return null;
    }

    private static String readAll(InputStream stream) throws IOException {
        try (InputStream in = stream; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            return out.toString(StandardCharsets.UTF_8.name());
        }
    }
}
