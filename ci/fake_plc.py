"""模擬PLC（SLMPサーバ）。スマホ（またはPC）の PlcClient が読み書きしに来る相手。

- UDP と TCP の両方で待受（同じポート）。4E・3E フレーム、バイナリ
- 一括読出し 0401／一括書込み 1401（ワード、サブコマンド 0000）、リモートパスワード 1630/1631
- 簡単なラダー相当：完了番号 D2100 が要求番号 D2000 と同じになったら、interval 秒後に D2000 を+1
- 終わったら結果を JSON に書く

使い方: python fake_plc.py <ポート> <秒数> <結果.json> [--3e-only] [--password XXXX] [--interval 0.5] [--host 0.0.0.0]

机上試験（PLCなし）：PCで  python fake_plc.py 5010 600 result.json --host 0.0.0.0 --interval 3
  を動かし、アプリの設定で「PLCのIPアドレス」をPCのIP、ポート5010、UDPにして通信開始。
  3秒ごとに撮影要求を出し、結果を表示します。
"""
import argparse
import json
import socket
import struct
import threading
import time

ap = argparse.ArgumentParser()
ap.add_argument("port", type=int)
ap.add_argument("seconds", type=float)
ap.add_argument("out")
ap.add_argument("--3e-only", dest="only3e", action="store_true")
ap.add_argument("--password", default="")
ap.add_argument("--interval", type=float, default=0.5)
ap.add_argument("--host", default="127.0.0.1")
args = ap.parse_args()

lock = threading.Lock()
D = {}  # ワードデバイス D のみ
stats = {"reads": 0, "writes": 0, "rejected4e": 0, "unlock": 0, "locked_refused": 0, "results": [], "heartbeats": set()}
unlocked = {}  # 相手ごと


def rd(n):
    return D.get(n, 0)


def handle(req, peer):
    """要求フレーム → 応答フレーム（None なら応答しない）"""
    if len(req) < 2:
        return None
    if req[0] == 0x54 and req[1] == 0x00:
        if args.only3e:
            stats["rejected4e"] += 1
            return None
        ser = req[2:4]
        hl = 6
        head = bytes([0xD4, 0x00]) + ser + b"\x00\x00"
    elif req[0] == 0x50 and req[1] == 0x00:
        hl = 2
        head = bytes([0xD0, 0x00])
    else:
        return None
    route = req[hl:hl + 5]
    ln = struct.unpack("<H", req[hl + 5:hl + 7])[0]
    body = req[hl + 7:hl + 7 + ln]
    cmd, sub = struct.unpack("<HH", body[2:6])
    data = body[6:]
    end, out = 0, b""
    with lock:
        if cmd == 0x1630:
            n = struct.unpack("<H", data[:2])[0]
            if data[2:2 + n].decode() == args.password:
                unlocked[peer] = True
                stats["unlock"] += 1
            else:
                end = 0xC201
        elif cmd == 0x1631:
            unlocked.pop(peer, None)
        elif args.password and not unlocked.get(peer):
            end = 0xC200
            stats["locked_refused"] += 1
        elif cmd in (0x0401, 0x1401) and sub == 0x0000:
            no = data[0] | data[1] << 8 | data[2] << 16
            code = data[3]
            cnt = struct.unpack("<H", data[4:6])[0]
            if code != 0xA8:
                end = 0xC056
            elif cmd == 0x0401:
                out = b"".join(struct.pack("<h", rd(no + i)) for i in range(cnt))
                stats["reads"] += 1
            else:
                vals = struct.unpack("<%dh" % cnt, data[6:6 + cnt * 2])
                for i, v in enumerate(vals):
                    D[no + i] = v
                stats["writes"] += 1
                if no == 2100 and cnt == 9:
                    stats["results"].append({"t": time.time(), "req": rd(2000), "vals": list(vals)})
                    if args.host != "127.0.0.1":
                        print("要求%5d  結果%d  向き%d  形%d  平ら面ビット%2d  角度%+.1f°  信頼度%3d  スマホ処理%4dms"
                              % (vals[0], vals[1], vals[2], vals[3], vals[4], vals[5] / 10, vals[6], vals[8]), flush=True)
                if no == 2107 and cnt == 1:
                    stats["heartbeats"].add(vals[0])
        else:
            end = 0xC059
    resp = struct.pack("<H", end) + out
    return head + route + struct.pack("<H", len(resp)) + resp


def udp_loop(sock):
    while running:
        try:
            req, peer = sock.recvfrom(4096)
        except socket.timeout:
            continue
        r = handle(req, peer)
        if r:
            sock.sendto(r, peer)


def tcp_client(c, peer):
    c.settimeout(0.5)
    buf = b""
    while running:
        try:
            chunk = c.recv(4096)
        except socket.timeout:
            continue
        except OSError:
            break
        if not chunk:
            break
        buf += chunk
        while True:
            hl = 6 if buf[:1] == b"\x54" else 2
            if len(buf) < hl + 7:
                break
            ln = struct.unpack("<H", buf[hl + 5:hl + 7])[0]
            if len(buf) < hl + 7 + ln:
                break
            req, buf = buf[:hl + 7 + ln], buf[hl + 7 + ln:]
            r = handle(req, peer)
            if r:
                c.sendall(r)
    c.close()


def tcp_loop(srv):
    while running:
        try:
            c, peer = srv.accept()
        except socket.timeout:
            continue
        threading.Thread(target=tcp_client, args=(c, peer), daemon=True).start()


running = True
us = socket.socket(socket.AF_INET, socket.SOCK_DGRAM)
us.bind((args.host, args.port))
us.settimeout(0.2)
ts = socket.socket(socket.AF_INET, socket.SOCK_STREAM)
ts.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
ts.bind((args.host, args.port))
ts.listen(4)
ts.settimeout(0.2)
threading.Thread(target=udp_loop, args=(us,), daemon=True).start()
threading.Thread(target=tcp_loop, args=(ts,), daemon=True).start()
print("READY", flush=True)

# ラダー相当：完了したら少し待って次の要求
t_end = time.time() + args.seconds
next_at = time.time() + 0.5
req_times = {}
while time.time() < t_end:
    with lock:
        if rd(2100) == rd(2000) and time.time() >= next_at:
            D[2000] = rd(2000) % 32767 + 1
            req_times[D[2000]] = time.time()
            next_at = time.time() + args.interval
        elif rd(2100) == rd(2000) and next_at < time.time() - 10:
            pass
    time.sleep(0.005)
running = False
time.sleep(0.3)

with lock:
    done = [r for r in stats["results"] if r["vals"][0] == r["req"] and r["vals"][0] != 0]
    lat = [round((r["t"] - req_times[r["req"]]) * 1000) for r in done if r["req"] in req_times]
    out = {
        "requests": rd(2000),
        "completed": len(done),
        "result_codes": sorted({r["vals"][1] for r in done}),
        "directions": sorted({r["vals"][2] for r in done}),
        "latency_ms": lat,
        "reads": stats["reads"],
        "writes": stats["writes"],
        "rejected4e": stats["rejected4e"],
        "unlock": stats["unlock"],
        "locked_refused": stats["locked_refused"],
        "heartbeats": len(stats["heartbeats"]),
        "last_block": [rd(2100 + i) for i in range(9)],
    }
json.dump(out, open(args.out, "w"), ensure_ascii=False, indent=1)
