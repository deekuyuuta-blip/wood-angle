package jp.yuta.woodangle;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.view.Gravity;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.Locale;

/** 設定画面：通信（SLMPモニタと同じ項目）と判別の条件 */
public class SettingsActivity extends Activity {

    private static final int COLOR_NOTE = 0xFF757575;
    private static final int TEXT = InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS;
    private static final int NUM = InputType.TYPE_CLASS_NUMBER;
    private static final int DEC = InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED;

    private Prefs prefs;
    private EditText plcIp, plcPort, pollMs, wifiSsid, wifiPass, pwField, reqDev, resDev, average, waitMs, minConf, minArea, minContrast, offset, flatMin;
    private EditText roiL, roiT, roiR, roiB;
    private RadioGroup mode, polarity, shape;
    private CheckBox autoStart, usePw, savePw;
    private RadioButton protoUdp, protoTcp, codeBin, codeAscii;
    private TextView subnetWarn;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle("設定");
        prefs = new Prefs(this);

        LinearLayout f = new LinearLayout(this);
        f.setOrientation(LinearLayout.VERTICAL);
        f.setPadding(dp(16), dp(8), dp(16), dp(16));

        // ---- 通信：SLMPモニタと同じ項目 ----
        section(f, "PLC");
        plcIp = field(f, "PLCのIPアドレス", "例: 192.168.3.39", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI,
                "PLC（内蔵Ethernet）のIPアドレス。スマホからこのIPへ読み書きしに行きます。");
        plcIp.setText(prefs.plcIp());
        subnetWarn = new TextView(this);
        subnetWarn.setTextSize(12);
        subnetWarn.setTextColor(0xFFE65100);
        f.addView(subnetWarn);
        plcIp.setOnFocusChangeListener((v, has) -> {
            if (!has) checkSubnet();
        });

        section(f, "PLCとの通信（SLMP）");
        plcPort = field(f, "PLCのSLMPポート番号", "例: 5010", NUM,
                "GX Works3「Ethernetポート → 基本設定 → 相手機器接続構成設定」で追加したSLMP接続機器のポート番号。");
        plcPort.setText(String.valueOf(prefs.plcPort()));
        RadioGroup pg = new RadioGroup(this);
        pg.setOrientation(LinearLayout.HORIZONTAL);
        protoUdp = new RadioButton(this);
        protoUdp.setId(android.view.View.generateViewId());
        protoUdp.setText("UDP（おすすめ）");
        protoTcp = new RadioButton(this);
        protoTcp.setId(android.view.View.generateViewId());
        protoTcp.setText("TCP");
        pg.addView(protoUdp);
        pg.addView(protoTcp);
        f.addView(pg);
        (prefs.plcUdp() ? protoUdp : protoTcp).setChecked(true);
        note(f, "交信データコード（GX Works3「自ノード設定」と同じにする）");
        RadioGroup cg = new RadioGroup(this);
        cg.setOrientation(LinearLayout.HORIZONTAL);
        codeBin = new RadioButton(this);
        codeBin.setId(android.view.View.generateViewId());
        codeBin.setText("バイナリ");
        codeAscii = new RadioButton(this);
        codeAscii.setId(android.view.View.generateViewId());
        codeAscii.setText("ASCII");
        cg.addView(codeBin);
        cg.addView(codeAscii);
        f.addView(cg);
        (prefs.plcAscii() ? codeAscii : codeBin).setChecked(true);
        pollMs = field(f, "読出し周期（ms）", "例: 100", NUM,
                "この間隔で、PLCの要求デバイスを読みます（50〜5000）。短いほど要求に早く気づきます。応答がなければ0.3秒で送り直します。");
        pollMs.setText(String.valueOf(prefs.pollMs()));
        TextView phone = new TextView(this);
        phone.setText("このスマホのIP: " + NetUtil.phoneIps());
        phone.setTextSize(13);
        phone.setPadding(0, dp(4), 0, dp(4));
        f.addView(phone);

        section(f, "リモートパスワード");
        usePw = new CheckBox(this);
        usePw.setText("リモートパスワードを使う");
        usePw.setChecked(prefs.usePassword());
        f.addView(usePw);
        note(f, "GX Works3の「リモートパスワード」で、SLMP接続機器の接続に設定したパスワードです。"
                + "通信開始のたびに入力します。間違えた場合は、PLCがロックアウトしないよう、それ以上は送りません。");
        savePw = new CheckBox(this);
        savePw.setText("このスマホに保存する（毎回の入力を省く。スマホを持った人は誰でも通信できます）");
        savePw.setChecked(!prefs.savedPassword().isEmpty());
        f.addView(savePw);
        pwField = new EditText(this);
        pwField.setSingleLine(true);
        pwField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        pwField.setHint(prefs.savedPassword().isEmpty() ? "保存するパスワード" : "保存済み（変えるときだけ入力）");
        f.addView(pwField);
        Runnable vis = () -> {
            savePw.setEnabled(usePw.isChecked());
            pwField.setVisibility(usePw.isChecked() && savePw.isChecked() ? android.view.View.VISIBLE : android.view.View.GONE);
        };
        usePw.setOnCheckedChangeListener((x, c) -> vis.run());
        savePw.setOnCheckedChangeListener((x, c) -> vis.run());
        vis.run();

        section(f, "Wi-Fi");
        wifiSsid = field(f, "つなぐWi-Fiの名前（SSID）", "例: TL-WR902AC", InputType.TYPE_CLASS_TEXT,
                "通信開始のとき、PLCと同じネットワークにつながっていなければ、このWi-Fiへの接続をスマホが確認してきます（Android 10以上）。"
                        + "アプリ専用の接続なので、インターネットがなくても切られにくくなります。空欄なら今のWi-Fiをそのまま使います。");
        wifiSsid.setText(prefs.wifiSsid());
        wifiPass = field(f, "Wi-Fiのパスワード", "", InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD,
                "このスマホの中だけに保存します。パスワードのないWi-Fiなら空欄。");
        wifiPass.setText(prefs.wifiPass());

        section(f, "PLCとの受け渡し（PLCのデバイス）");
        reqDev = field(f, "要求デバイス（スマホが読む）", "例: D2000", TEXT,
                "PLCのラダーが撮影要求番号（1〜32767）を書くワードデバイス。番号が変わるたびに1回判別します。");
        reqDev.setText(prefs.requestDevice());
        resDev = field(f, "結果デバイスの先頭（スマホが書込む）", "例: D2100", TEXT,
                "PLCのこのデバイスから9ワードへ書込みます：完了番号・結果・向き・形・平ら面ビット・角度(0.1°)・信頼度・ハートビート・処理時間。"
                        + "ラダーや他の機器で使っていない番号にしてください。");
        resDev.setText(prefs.resultDevice());

        section(f, "起動");
        autoStart = new CheckBox(this);
        autoStart.setText("アプリ起動時に自動で通信を開始");
        autoStart.setChecked(prefs.autoStart());
        f.addView(autoStart);

        section(f, "判別のしかた");
        mode = radios(f, new String[]{"木口の形と向き（背板・平行板・食パン形）", "角度：輪郭（木材全体が映る）", "角度：エッジ（木材が画面からはみ出す・木目）"},
                indexOf(MODE_VALUES, prefs.mode()));
        note(f, "形と向き：木口を背景との明るさの差で切り出し、上下左右の4辺それぞれが平らか丸いかを見分けます。木口全体が判別範囲に入るようにしてください。\n輪郭：木材の長手方向の角度を測ります。\nエッジ：画面内の縁・木目の向きの平均を測ります。");
        label(f, "木材（木口）の明るさ");
        polarity = radios(f, new String[]{"自動", "木材が背景より明るい", "木材が背景より暗い"}, prefs.polarity());
        label(f, "木口の形（形と向きモード）");
        shape = radios(f, new String[]{"自動（平らな面の数で見分ける）", "背板だけ（平ら1面）", "平行板だけ（平ら2面）", "食パン形だけ（平ら3面）"}, prefs.shape());
        note(f, "流れてくる形が決まっているなら、その形を選ぶと判別が安定します。");
        flatMin = field(f, "平らな面の判定（%）", "例: 35", NUM,
                "自動のとき、辺の平らさ（直線に接する長さ×まっすぐさ）がこれ以上なら平らな面とみなします（10〜90）。");
        flatMin.setText(String.valueOf(prefs.flatMin()));
        minArea = field(f, "最小面積（%）", "例: 2", NUM, "判別範囲に対して、これより小さいかたまりは木材とみなしません。");
        minArea.setText(String.valueOf(prefs.minArea()));
        minContrast = field(f, "最小コントラスト", "例: 20", NUM, "木材と背景の明るさの差（0〜255）がこれ未満ならNG。");
        minContrast.setText(String.valueOf(prefs.minContrast()));

        section(f, "判別範囲（画面に対する%）");
        note(f, "メイン画面の「範囲設定」で、指でなぞって決めることもできます。");
        LinearLayout r = new LinearLayout(this);
        roiL = small(r, "左", Math.round(prefs.roiL() * 100));
        roiT = small(r, "上", Math.round(prefs.roiT() * 100));
        roiR = small(r, "右", Math.round(prefs.roiR() * 100));
        roiB = small(r, "下", Math.round(prefs.roiB() * 100));
        f.addView(r);

        section(f, "判定");
        average = field(f, "平均する枚数", "例: 3", NUM, "要求ごとに、この枚数の画像の平均角度を返します（1〜10）。1枚約33ms。");
        average.setText(String.valueOf(prefs.average()));
        waitMs = field(f, "要求後の待ち時間（ms）", "例: 150", NUM,
                "要求を受けてからこの時間より後の画像を使います。古い画像や停止直後の揺れをよけるため（0〜2000）。");
        waitMs.setText(String.valueOf(prefs.waitMs()));
        minConf = field(f, "最小信頼度", "例: 20", NUM, "平均の信頼度がこれ未満なら結果NG（0〜100）。");
        minConf.setText(String.valueOf(prefs.minConfidence()));
        offset = field(f, "基準角度（°）", "例: 0", DEC, "測った角度からこの値を引いて返します。メイン画面の「基準にする」でも設定できます。");
        offset.setText(String.format(Locale.ROOT, "%.1f", prefs.offset()));

        LinearLayout btns = new LinearLayout(this);
        btns.setGravity(Gravity.END);
        btns.setPadding(0, dp(16), 0, 0);
        Button cancel = new Button(this);
        cancel.setText("キャンセル");
        cancel.setOnClickListener(v -> finish());
        btns.addView(cancel);
        Button save = new Button(this);
        save.setText("保存");
        save.setOnClickListener(v -> save());
        btns.addView(save);
        f.addView(btns);

        ScrollView sv = new ScrollView(this);
        sv.addView(f);
        setContentView(sv);
        checkSubnet();
    }

    private void checkSubnet() {
        String ip = plcIp.getText().toString().trim();
        if (NetUtil.isIpv4(ip) && !NetUtil.sameSubnet24(ip)) {
            subnetWarn.setText("※ スマホと別のネットワークのようです。Wi-FiのIP（上3桁）をPLCと合わせてください。");
        } else {
            subnetWarn.setText("");
        }
    }

    private void save() {
        String ip = plcIp.getText().toString().trim();
        if (!NetUtil.isIpv4(ip)) {
            err(plcIp, ip.isEmpty() ? "PLCのIPアドレスを入れてください（例: 192.168.3.39）" : "IPアドレスの形式が正しくありません（例: 192.168.3.39）");
            return;
        }
        Integer p = intIn(plcPort, 1, 65535), pm = intIn(pollMs, 50, 5000);
        if (p == null || pm == null) return;
        String req = wordDevice(reqDev);
        if (req == null) return;
        String res = wordDevice(resDev);
        if (res == null) return;
        Device rq = Device.parse(req), rs = Device.parse(res);
        String why = rs.writeBlockedReason();
        if (why != null) {
            err(resDev, why);
            return;
        }
        if (rq.code == rs.code && rq.number >= rs.number && rq.number < rs.number + Judge.WORDS) {
            err(reqDev, "結果デバイスの9ワードと重なっています");
            return;
        }
        Integer area = intIn(minArea, 0, 90), con = intIn(minContrast, 1, 255), fm = intIn(flatMin, 10, 90);
        if (area == null || con == null || fm == null) return;
        Integer l = intIn(roiL, 0, 100), t = intIn(roiT, 0, 100), rr = intIn(roiR, 0, 100), b = intIn(roiB, 0, 100);
        if (l == null || t == null || rr == null || b == null) return;
        if (rr - l < 5 || b - t < 5) {
            err(roiR, "右は左より、下は上より5以上大きくしてください");
            return;
        }
        Integer avg = intIn(average, 1, 10), wait = intIn(waitMs, 0, 2000), conf = intIn(minConf, 0, 100);
        if (avg == null || wait == null || conf == null) return;
        float off;
        try {
            off = Float.parseFloat(offset.getText().toString().trim());
            if (off < -90 || off > 90) throw new NumberFormatException();
        } catch (NumberFormatException e) {
            err(offset, "-90〜90で入力してください");
            return;
        }
        String newPw = pwField.getText().toString();
        String savedPw = prefs.savedPassword();
        if (usePw.isChecked() && savePw.isChecked()) {
            if (newPw.isEmpty() && savedPw.isEmpty()) {
                err(pwField, "保存するパスワードを入力してください");
                return;
            }
            if (!newPw.isEmpty() && (newPw.length() < 4 || newPw.length() > 32 || !newPw.matches("[\\x21-\\x7E]+"))) {
                err(pwField, "半角英数字・記号で入力してください");
                return;
            }
            if (!newPw.isEmpty()) savedPw = newPw;
        } else {
            savedPw = "";
        }
        boolean pwChanged = prefs.usePassword() != usePw.isChecked() || !newPw.isEmpty();
        if (pwChanged) PlcLink.setSessionPassword(null);
        SharedPreferences.Editor e = prefs.edit();
        e.putString("plcIp", ip).putInt("plcPort", p).putInt("plcUdp", protoUdp.isChecked() ? 1 : 0)
                .putInt("plcAscii", codeAscii.isChecked() ? 1 : 0).putInt("pollMs", pm)
                .putInt("usePw", usePw.isChecked() ? 1 : 0).putString("pw", savedPw)
                .putString("wifiSsid", wifiSsid.getText().toString().trim()).putString("wifiPass", wifiPass.getText().toString())
                .putString("plcReqDev", req).putString("plcResDev", res)
                .putBoolean("autoStart", autoStart.isChecked())
                .putInt("detMode", MODE_VALUES[checkedIndex(mode)]).putInt("polarity", checkedIndex(polarity))
                .putInt("shape", checkedIndex(shape)).putInt("flatMin", fm)
                .putInt("minArea", area).putInt("minContrast", con)
                .putInt("average", avg).putInt("waitMs", wait).putInt("minConf", conf).putFloat("offset", off)
                .putFloat("roiL", l / 100f).putFloat("roiT", t / 100f).putFloat("roiR", rr / 100f).putFloat("roiB", b / 100f)
                .apply();
        Toast.makeText(this, "保存しました", Toast.LENGTH_SHORT).show();
        setResult(RESULT_OK);
        finish();
    }

    /** ワードデバイス（D/W/R/ZR等）だけ受け付ける */
    private String wordDevice(EditText e) {
        try {
            Device d = Device.parse(e.getText().toString());
            if (d.bit) {
                err(e, "ワードデバイス（D・W・Rなど）を指定してください");
                return null;
            }
            return d.toString();
        } catch (IllegalArgumentException ex) {
            err(e, ex.getMessage());
            return null;
        }
    }

    private Integer intIn(EditText e, int lo, int hi) {
        try {
            int v = Integer.parseInt(e.getText().toString().trim());
            if (v < lo || v > hi) throw new NumberFormatException();
            return v;
        } catch (NumberFormatException ex) {
            err(e, lo + "〜" + hi + "で入力してください");
            return null;
        }
    }

    private void err(EditText e, String msg) {
        e.setError(msg);
        e.requestFocus();
    }

    // ---- 部品 ----

    private static final int[] MODE_VALUES = {AngleAnalyzer.MODE_SLAB, AngleAnalyzer.MODE_CONTOUR, AngleAnalyzer.MODE_EDGE};

    private static int indexOf(int[] a, int v) {
        for (int i = 0; i < a.length; i++) if (a[i] == v) return i;
        return 0;
    }

    private RadioGroup radios(LinearLayout f, String[] labels, int checked) {
        RadioGroup g = new RadioGroup(this);
        for (int i = 0; i < labels.length; i++) {
            RadioButton b = new RadioButton(this);
            b.setText(labels[i]);
            b.setId(1000 + i);
            g.addView(b);
        }
        g.check(1000 + Math.max(0, Math.min(labels.length - 1, checked)));
        f.addView(g);
        return g;
    }

    private static int checkedIndex(RadioGroup g) {
        return Math.max(0, g.getCheckedRadioButtonId() - 1000);
    }

    private EditText small(LinearLayout r, String label, int value) {
        TextView l = new TextView(this);
        l.setText(label);
        l.setPadding(dp(4), 0, dp(2), 0);
        r.addView(l);
        EditText e = new EditText(this);
        e.setInputType(NUM);
        e.setSingleLine(true);
        e.setText(String.valueOf(value));
        r.addView(e, new LinearLayout.LayoutParams(0, -2, 1f));
        return e;
    }

    private void section(LinearLayout f, String title) {
        TextView t = new TextView(this);
        t.setText(title);
        t.setTextSize(13);
        t.setTypeface(Typeface.DEFAULT_BOLD);
        t.setTextColor(0xFF1565C0);
        t.setPadding(0, dp(18), 0, dp(2));
        f.addView(t);
    }

    private void label(LinearLayout f, String text) {
        TextView l = new TextView(this);
        l.setText(text);
        l.setTextSize(15);
        l.setPadding(0, dp(8), 0, 0);
        f.addView(l);
    }

    private void note(LinearLayout f, String text) {
        TextView n = new TextView(this);
        n.setText(text);
        n.setTextSize(12);
        n.setTextColor(COLOR_NOTE);
        f.addView(n);
    }

    private EditText field(LinearLayout f, String label, String hint, int inputType, String note) {
        label(f, label);
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setSingleLine(true);
        e.setInputType(inputType);
        f.addView(e);
        note(f, note);
        return e;
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }
}
