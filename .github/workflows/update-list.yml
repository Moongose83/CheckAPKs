#!/usr/bin/env python3
"""Sestaví data/bad-apps.json z veřejných zdrojů a z data/manual.json."""
import csv, datetime, io, json, pathlib, re, subprocess, sys, tempfile
import yaml

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "data" / "bad-apps.json"
PKG = re.compile(r"^[A-Za-z][A-Za-z0-9_]*(\.[A-Za-z0-9_]+)+$")
ECHAP = "https://github.com/AssoEchap/stalkerware-indicators"
MVT = "https://github.com/mvt-project/mvt-indicators"
AMNESTY = "https://github.com/AmnestyTech/investigations"
ISDI = "https://github.com/stopipv/isdi"
BITDEFENDER = "https://github.com/bitdefender/malware-ioc"
APPID = r"app:id\s*=\s*'([^']+)'"

def download(repo):
    with tempfile.TemporaryDirectory() as tmp:
        subprocess.run(["git", "clone", "--quiet", "--depth", "1", repo, tmp], check=True)
        base = pathlib.Path(tmp).resolve()
        return {f.relative_to(base).as_posix(): f.read_text(encoding="utf-8", errors="replace")
                for f in base.rglob("*")
                if f.suffix in (".yaml", ".stix2", ".csv") and f.is_file() and not f.is_symlink()}

def main():
    apps, certs = {}, {}
    def add(package, name, category, source):
        if PKG.match(package):
            apps.setdefault(package, {"package": package, "name": name, "category": category, "source": source})

    for a in json.loads((ROOT / "data" / "manual.json").read_text(encoding="utf-8")):
        add(a["package"], a["name"], a["category"], a["source"])

    echap = download(ECHAP)
    for fname, default in (("ioc.yaml", "stalkerware"), ("watchware.yaml", "watchware")):
        for e in yaml.safe_load(echap[fname]):
            category = e.get("type", default)
            for p in e.get("packages") or []:
                add(p, e["name"], category, ECHAP)
            for c in e.get("certificates") or []:
                if category == "stalkerware":
                    certs.setdefault(str(c).upper(), {"sha1": str(c).upper(), "name": e["name"]})

    for repo in (MVT, AMNESTY):
        for fname, text in sorted(download(repo).items()):
            if fname.endswith(".stix2"):
                label = pathlib.PurePosixPath(fname).stem.replace("_", " ")
                for p in re.findall(APPID, text):
                    add(p, label, "spyware", repo)

    # ISDi: bereme jen jednoznačné kategorie, "dual-use" jsou často běžné aplikace.
    for row in csv.DictReader(io.StringIO(download(ISDI)["src/isdi/data/app-flags.csv"])):
        if row["flag"] in ("stalkerware", "spyware") and row["store"] != "appstore":
            add(row["appId"], row["title"], row["flag"], ISDI)

    vapor = download(BITDEFENDER)["vapor_malware/packages.csv"]
    for row in csv.DictReader(io.StringIO(vapor)):
        p = row["Packages"].strip()
        if not p.startswith(("com.google.", "com.android.")):
            add(p, "Vapor (reklamní podvod a phishing)", "malware", BITDEFENDER)

    old = json.loads(OUT.read_text(encoding="utf-8")) if OUT.exists() else None
    if old and len(apps) < 0.8 * len(old["apps"]):
        sys.exit(f"Podezřelý pokles ({len(old['apps'])} -> {len(apps)}), nepřepisuji.")
    new = {"apps": sorted(apps.values(), key=lambda a: a["package"]),
           "certificates": sorted(certs.values(), key=lambda c: c["sha1"])}
    if old and all(old[k] == new[k] for k in new):
        print("Beze změny.")
        return
    new = {"updated": datetime.date.today().isoformat(), **new}
    OUT.write_text(json.dumps(new, indent=1, ensure_ascii=False) + "\n", encoding="utf-8")
    print(f"{len(apps)} balíčků, {len(certs)} certifikátů")

if __name__ == "__main__":
    main()
