"""광고 차단 목록 만들기.

StevenBlack hosts(MIT) + tools/adblock_extra.txt 의 도메인을 FNV-1a 64비트 해시로 바꿔
정렬한 뒤 app/src/main/assets/adblock.bin 에 8바이트(빅엔디언, 부호 있음)씩 저장한다.
앱(AdBlock.java)은 같은 해시로 도메인과 그 상위 도메인을 찾아본다.

사용: python3 tools/make_adblock.py <hosts 파일 경로>
  hosts 파일: https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts
"""
import os
import struct
import sys

SKIP = {"localhost", "localhost.localdomain", "local", "broadcasthost", "0.0.0.0", "ip6-localhost", "ip6-loopback"}


def fnv64(s):
    h = 0xcbf29ce484222325
    for b in s.encode("utf-8"):
        h ^= b
        h = (h * 0x100000001b3) & 0xFFFFFFFFFFFFFFFF
    return h - (1 << 64) if h >= (1 << 63) else h


def main():
    root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
    domains = set()
    with open(sys.argv[1], encoding="utf-8", errors="ignore") as f:
        for line in f:
            parts = line.split("#", 1)[0].split()
            if len(parts) >= 2 and parts[0] in ("0.0.0.0", "127.0.0.1"):
                d = parts[1].strip().lower().rstrip(".")
                if d and d not in SKIP and "." in d:
                    domains.add(d)
    with open(os.path.join(root, "tools", "adblock_extra.txt"), encoding="utf-8") as f:
        for line in f:
            d = line.split("#", 1)[0].strip().lower()
            if d:
                domains.add(d)
    hashes = sorted({fnv64(d) for d in domains})
    out = os.path.join(root, "app", "src", "main", "assets", "adblock.bin")
    with open(out, "wb") as f:
        for h in hashes:
            f.write(struct.pack(">q", h))
    print(f"{len(domains)} domains -> {len(hashes)} hashes -> {out}")


if __name__ == "__main__":
    main()
