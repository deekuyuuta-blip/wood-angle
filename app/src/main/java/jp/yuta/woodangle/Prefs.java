package jp.yuta.woodangle;

import android.content.Context;
import android.content.SharedPreferences;

/** 設定の保存 */
final class Prefs {
    static final String FILE = "woodangle";
    static final int DEFAULT_POLL_MS = 100;
    private final SharedPreferences sp;

    Prefs(Context c) {
        sp = c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    // ---- 通信（SLMPモニタと同じ項目・同じキー。PlcLink がここを読む） ----
    String plcIp() { return sp.getString("plcIp", ""); }
    int plcPort() { return sp.getInt("plcPort", 5010); }
    boolean plcUdp() { return sp.getInt("plcUdp", 1) == 1; }
    boolean plcAscii() { return sp.getInt("plcAscii", 0) == 1; }
    int pollMs() { return sp.getInt("pollMs", DEFAULT_POLL_MS); }
    boolean usePassword() { return sp.getInt("usePw", 0) == 1; }
    String savedPassword() { return sp.getString("pw", ""); }
    String wifiSsid() { return sp.getString("wifiSsid", ""); }
    String wifiPass() { return sp.getString("wifiPass", ""); }
    boolean autoStart() { return sp.getBoolean("autoStart", true); }
    // PLCのデバイス。シンプルCPU通信版（スマホ内の D0／D100）とは意味が違うので、キーを分けている
    String requestDevice() { return sp.getString("plcReqDev", "D2000"); }
    String resultDevice() { return sp.getString("plcResDev", "D2100"); }

    // ---- 判別 ----
    int mode() { return sp.getInt("detMode", AngleAnalyzer.MODE_SLAB); }
    int polarity() { return sp.getInt("polarity", AngleAnalyzer.POLARITY_AUTO); }
    float roiL() { return sp.getFloat("roiL", 0.05f); }
    float roiT() { return sp.getFloat("roiT", 0.05f); }
    float roiR() { return sp.getFloat("roiR", 0.95f); }
    float roiB() { return sp.getFloat("roiB", 0.95f); }
    int minArea() { return sp.getInt("minArea", 2); }
    int minContrast() { return sp.getInt("minContrast", 20); }
    int average() { return sp.getInt("average", 3); }
    int waitMs() { return sp.getInt("waitMs", 150); }
    int minConfidence() { return sp.getInt("minConf", 20); }
    int shape() { return sp.getInt("shape", AngleAnalyzer.SHAPE_UNKNOWN); }
    int flatMin() { return sp.getInt("flatMin", 35); }
    float offset() { return sp.getFloat("offset", 0f); }
    boolean torch() { return sp.getBoolean("torch", false); }

    SharedPreferences.Editor edit() {
        return sp.edit();
    }

    void saveRoi(float l, float t, float r, float b) {
        sp.edit().putFloat("roiL", l).putFloat("roiT", t).putFloat("roiR", r).putFloat("roiB", b).apply();
    }

    void saveOffset(float v) { sp.edit().putFloat("offset", v).apply(); }

    void saveTorch(boolean v) { sp.edit().putBoolean("torch", v).apply(); }

    AngleAnalyzer.Params analyzerParams() {
        AngleAnalyzer.Params p = new AngleAnalyzer.Params();
        p.mode = mode();
        p.polarity = polarity();
        p.roiLeft = roiL();
        p.roiTop = roiT();
        p.roiRight = roiR();
        p.roiBottom = roiB();
        p.minAreaPercent = minArea();
        p.minContrast = minContrast();
        p.shape = shape();
        p.flatMinPercent = flatMin();
        return p;
    }

    Judge.Config judgeConfig() {
        Judge.Config c = new Judge.Config();
        try {
            c.request = Device.parse(requestDevice());
        } catch (IllegalArgumentException ignored) {
        }
        try {
            c.result = Device.parse(resultDevice());
        } catch (IllegalArgumentException ignored) {
        }
        c.waitMs = waitMs();
        c.average = average();
        c.minConfidence = minConfidence();
        c.offsetDeg = offset();
        return c;
    }
}
