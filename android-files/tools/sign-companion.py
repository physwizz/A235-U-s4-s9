#!/usr/bin/env python3
"""Signs a Zile Companion zip so the app accepts it from outside the APK (UpdateVerify.kt).

  sign-companion.py IN.zip PRIVATE_KEY.pem OUT.zip [--update-json zile-companion-update.json]

Adds META-INF/zile.sig: ECDSA P-256 / SHA-256 over a digest of every other entry (name + SHA-256 of content).
With --update-json the "sha256" and "size" of OUT.zip are written into that file, for people who check the download by hand.
Needs python3 and the openssl command only. The message format must stay identical to UpdateVerify.message().
"""
import argparse, base64, hashlib, json, subprocess, sys, zipfile

SIG = "META-INF/zile.sig"
MAGIC = "zile-companion-v1\n"


def message(entries):
    out = [MAGIC]
    for name in sorted(entries):               # ASCII names only, so this equals the byte order the app uses
        out.append(f"{name}\n{hashlib.sha256(entries[name]).hexdigest()}\n")
    return "".join(out).encode("utf-8")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("zip_in"); ap.add_argument("key"); ap.add_argument("zip_out")
    ap.add_argument("--update-json")
    a = ap.parse_args()

    with zipfile.ZipFile(a.zip_in) as zin:
        infos = [i for i in zin.infolist() if i.filename != SIG]
        entries = {}
        for i in infos:
            if i.is_dir():
                continue
            if not i.filename.isascii() or i.filename.startswith("/") or ".." in i.filename.split("/"):
                sys.exit(f"refusing file name: {i.filename!r}")
            if i.filename in entries:
                sys.exit(f"duplicate entry: {i.filename}")
            entries[i.filename] = zin.read(i)
        msg = message(entries)
        der = subprocess.run(["openssl", "dgst", "-sha256", "-sign", a.key], input=msg, check=True, capture_output=True).stdout
        with zipfile.ZipFile(a.zip_out, "w", zipfile.ZIP_DEFLATED) as zout:
            for i in infos:
                zout.writestr(i, b"" if i.is_dir() else entries[i.filename])
            zout.writestr(SIG, base64.b64encode(der).decode() + "\n")

    if a.update_json:
        data = open(a.zip_out, "rb").read()
        j = json.load(open(a.update_json))
        j["sha256"] = hashlib.sha256(data).hexdigest()
        j["size"] = len(data)
        with open(a.update_json, "w") as f:
            json.dump(j, f, indent=2); f.write("\n")
    print(f"signed {a.zip_out} ({len(entries)} files)")


if __name__ == "__main__":
    main()
