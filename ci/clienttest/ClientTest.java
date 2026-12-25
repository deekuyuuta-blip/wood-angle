import jp.yuta.woodangle.*;

import java.util.Collections;

/**
 * 通信部分（SLMPモニタと同じ PlcClient）と判別の受け渡し（Judge）を、模擬PLC（ci/fake_plc.py）相手に動かす。
 * カメラの代わりに、33msごとに「背板・平らな面が下」の判別結果を渡す。
 *   java ClientTest <ポート> <udp|tcp> <秒> [パスワード]
 */
public class ClientTest {
    public static void main(String[] a) throws Exception {
        int port = Integer.parseInt(a[0]);
        boolean udp = a[1].equals("udp");
        long ms = (long) (Double.parseDouble(a[2]) * 1000);
        String pw = a.length > 3 ? a[3] : "";
        DeviceMemory mem = new DeviceMemory();
        PlcClient client = new PlcClient(new android.content.Context(), mem, "127.0.0.1", port, udp, 50, pw, false);
        Judge judge = new Judge(mem);
        Judge.Config c = new Judge.Config();
        c.request = Device.parse("D2000");
        c.result = Device.parse("D2100");
        judge.setConfig(c);
        judge.setSink((code, no, words, quiet) -> {
            if (quiet) client.queueQuiet(code, no, words, null);
            else client.queueWords(code, no, words);
        });
        client.setWatch(Collections.singletonList(new int[]{c.request.code, c.request.number, 1}));
        client.start();
        long t0 = System.currentTimeMillis(), nextBeat = t0 + 1000, nextFrame = t0;
        while (System.currentTimeMillis() - t0 < ms) {
            long now = System.currentTimeMillis();
            judge.poll(now);
            if (now >= nextFrame) {
                AngleAnalyzer.Result r = new AngleAnalyzer.Result();
                r.ok = true;
                r.shape = AngleAnalyzer.SHAPE_SLAB;
                r.direction = AngleAnalyzer.DIR_DOWN;
                r.flatNormalDeg = 270;
                r.flatBits = 1;
                r.angleDeg = 2;
                r.confidence = 90;
                r.cx = r.cy = 0.5;
                judge.offerFrame(r, now, now);
                nextFrame = now + 33;
            }
            if (now >= nextBeat) {
                judge.tickHeartbeat();
                nextBeat = now + 1000;
            }
            Thread.sleep(5);
        }
        client.stop();
        for (String l : client.logLines()) System.out.println("log: " + l);
    }
}
