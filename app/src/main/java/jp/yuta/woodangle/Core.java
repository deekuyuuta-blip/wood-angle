package jp.yuta.woodangle;

import android.os.SystemClock;

import java.util.Collections;

/**
 * アプリ全体で1つ：判別の受け渡しと監視スレッド。
 * PLCとの通信は SLMPモニタと同じ PlcLink／PlcClient（スマホからPLCへSLMPで読み書きしに行く）。
 */
final class Core {

    static final DeviceMemory mem = PlcLink.mem;
    static final Judge judge = new Judge(mem);

    private static Thread poller;

    static {
        // 判別結果・ハートビートはPLCへ直接書込む
        judge.setSink((code, no, words, quiet) -> {
            PlcClient c = PlcLink.client();
            if (c == null) return;
            if (quiet) c.queueQuiet(code, no, words, null);
            else c.queueWords(code, no, words);
        });
    }

    private Core() {
    }

    /** 設定が変わったら：判別の設定と、PLCから読むデバイス（撮影要求）を入れ直す */
    static void applyConfig(Judge.Config c) {
        judge.setConfig(c);
        PlcLink.setWatch(Collections.singletonList(new int[]{c.request.code, c.request.number, 1}));
        startPoller();
    }

    /** 要求の監視（10ms周期）とハートビート（1秒周期） */
    private static synchronized void startPoller() {
        if (poller != null) return;
        poller = new Thread(() -> {
            long nextBeat = SystemClock.elapsedRealtime() + 1000;
            while (true) {
                long now = SystemClock.elapsedRealtime();
                try {
                    if (PlcLink.isRunning()) judge.poll(now);
                    if (now >= nextBeat) {
                        if (PlcLink.isRunning()) judge.tickHeartbeat();
                        nextBeat = now + 1000;
                    }
                } catch (RuntimeException ignored) {
                }
                try {
                    Thread.sleep(10);
                } catch (InterruptedException e) {
                    return;
                }
            }
        }, "judge-poll");
        poller.setDaemon(true);
        poller.start();
    }
}
