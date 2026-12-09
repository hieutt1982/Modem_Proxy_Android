package com.vnpt.compatproxy;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;

public class ProxyConfig {
    public String targetProtocol = "https";
    public String targetHost = "192.168.1.1";
    public String ipVersion = "auto";
    public int targetPort = 443;
    public String tlsMode = "auto";
    public String tlsMinVersion = "TLSv1";
    public String tlsMaxVersion = "TLSv1.3";
    public String cipherProfile = "legacy";
    public String customCiphers = "ALL:@SECLEVEL=0";
    public boolean rejectUnauthorized = false;
    public int timeoutMs = 30000;

    public static ProxyConfig load(Context c) {
        SharedPreferences p = c.getSharedPreferences("proxy", Context.MODE_PRIVATE);
        ProxyConfig x = new ProxyConfig();
        x.targetProtocol = p.getString("protocol", x.targetProtocol);
        x.targetHost = p.getString("host", x.targetHost);
        x.ipVersion = p.getString("ip", x.ipVersion);
        x.targetPort = p.getInt("port", x.targetPort);
        x.tlsMode = p.getString("tlsMode", x.tlsMode);
        x.tlsMinVersion = p.getString("tlsMin", x.tlsMinVersion);
        x.tlsMaxVersion = p.getString("tlsMax", x.tlsMaxVersion);
        x.cipherProfile = p.getString("cipher", x.cipherProfile);
        x.customCiphers = p.getString("custom", x.customCiphers);
        x.rejectUnauthorized = p.getBoolean("verify", x.rejectUnauthorized);
        return x;
    }

    public void save(Context c) {
        c.getSharedPreferences("proxy", Context.MODE_PRIVATE).edit()
            .putString("protocol", targetProtocol).putString("host", targetHost)
            .putString("ip", ipVersion).putInt("port", targetPort)
            .putString("tlsMode", tlsMode).putString("tlsMin", tlsMinVersion)
            .putString("tlsMax", tlsMaxVersion).putString("cipher", cipherProfile)
            .putString("custom", customCiphers).putBoolean("verify", rejectUnauthorized).apply();
    }

    public void validate() throws Exception {
        if (!targetProtocol.equals("http") && !targetProtocol.equals("https")) throw new Exception("Chọn HTTP hoặc HTTPS.");
        if (targetHost == null || targetHost.trim().isEmpty()) throw new Exception("Chưa nhập IP modem.");
        if (targetPort < 1 || targetPort > 65535) throw new Exception("Cổng phải từ 1 đến 65535.");
        if (!ipVersion.matches("auto|ipv4|ipv6")) throw new Exception("Phiên bản IP không hợp lệ.");
        String[] vs = {"TLSv1", "TLSv1.1", "TLSv1.2", "TLSv1.3"};
        if (!tlsMode.equals("auto") && !java.util.Arrays.asList(vs).contains(tlsMode)) throw new Exception("Chế độ TLS không hợp lệ.");
        int a = java.util.Arrays.asList(vs).indexOf(tlsMinVersion), b = java.util.Arrays.asList(vs).indexOf(tlsMaxVersion);
        if (a < 0 || b < 0 || a > b) throw new Exception("Khoảng TLS không hợp lệ.");
        if (!cipherProfile.matches("legacy|modern|custom")) throw new Exception("Cipher không hợp lệ.");
        targetHost = targetHost.trim().replaceAll("^\\[|\\]$", "");
    }

    public JSONObject toJson() throws Exception {
        JSONObject j = new JSONObject();
        j.put("targetProtocol", targetProtocol); j.put("targetHost", targetHost); j.put("ipVersion", ipVersion);
        j.put("targetPort", targetPort); j.put("tlsMode", tlsMode); j.put("tlsMinVersion", tlsMinVersion);
        j.put("tlsMaxVersion", tlsMaxVersion); j.put("cipherProfile", cipherProfile);
        j.put("customCiphers", customCiphers); j.put("rejectUnauthorized", rejectUnauthorized);
        j.put("timeoutMs", timeoutMs); j.put("listenHost", "127.0.0.1"); j.put("listenPort", 3000);
        return j;
    }

    public static ProxyConfig fromJson(JSONObject j) throws Exception {
        ProxyConfig x = new ProxyConfig();
        x.targetProtocol = j.optString("targetProtocol", x.targetProtocol);
        x.targetHost = j.optString("targetHost", x.targetHost);
        x.ipVersion = j.optString("ipVersion", x.ipVersion);
        x.targetPort = j.optInt("targetPort", x.targetPort);
        x.tlsMode = j.optString("tlsMode", x.tlsMode);
        x.tlsMinVersion = j.optString("tlsMinVersion", x.tlsMinVersion);
        x.tlsMaxVersion = j.optString("tlsMaxVersion", x.tlsMaxVersion);
        x.cipherProfile = j.optString("cipherProfile", x.cipherProfile);
        x.customCiphers = j.optString("customCiphers", x.customCiphers);
        x.rejectUnauthorized = j.optBoolean("rejectUnauthorized", false);
        x.validate(); return x;
    }
}
