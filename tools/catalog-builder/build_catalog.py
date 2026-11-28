#!/usr/bin/env python3
"""Buduje catalog.db (SQLite) i manifest.json dla aplikacji Planer leków.

Schemat tabel pochodzi z eksportu Room (app/schemas/...CatalogDatabase/<wersja>.json), więc baza
przechodzi walidację Room przy createFromAsset i przy podmianie pliku w aplikacji.

Przykłady:
  python3 build_catalog.py --input fixtures/sample_products.json --out build/
  python3 build_catalog.py --rpl-url https://rejestry.ezdrowie.gov.pl/api/rpl/medicinal-products/public-pl-report/6.0.0/overall.xml --out build/ --base-url https://.../download/catalog-latest
  python3 build_catalog.py --empty --out ../../app/src/main/assets/catalog/   # pusta baza do assets
"""
import argparse
import datetime as dt
import hashlib
import json
import os
import sqlite3
import sys
from pathlib import Path

from normalize import normalize_ean, normalize_text

ROOT = Path(__file__).resolve().parents[2]
DEFAULT_SCHEMA = ROOT / "app/schemas/pl.drugplanner.data.catalog.CatalogDatabase/1.json"
COUNTRY = "PL"


def load_schema(path: Path) -> dict:
    return json.loads(path.read_text(encoding="utf-8"))["database"]


def create_schema(conn: sqlite3.Connection, schema: dict) -> None:
    for entity in schema["entities"]:
        table = entity["tableName"]
        conn.execute(entity["createSql"].replace("${TABLE_NAME}", table))
        for index in entity.get("indices", []):
            conn.execute(index["createSql"].replace("${TABLE_NAME}", table))
    for query in schema["setupQueries"]:
        conn.execute(query)
    conn.execute(f"PRAGMA user_version = {int(schema['version'])}")


def filter_products(products):
    """Tylko produkty dla ludzi z aktywnym pozwoleniem."""
    return [p for p in products if p.get("isHuman", True) and p.get("authorizationActive", True)]


def build_db(products, out_file: Path, schema: dict) -> dict:
    if out_file.exists():
        out_file.unlink()
    out_file.parent.mkdir(parents=True, exist_ok=True)
    conn = sqlite3.connect(out_file)
    stats = {"products": 0, "packs": 0, "invalidEan": 0, "duplicateEan": 0}
    try:
        conn.execute("PRAGMA journal_mode = DELETE")
        create_schema(conn, schema)
        seen_eans = set()
        for p in filter_products(products):
            pid = str(p["id"])
            conn.execute(
                "INSERT INTO CatalogProduct (id, name, commonName, strength, form, atc, rxStatus, country) VALUES (?,?,?,?,?,?,?,?)",
                (pid, p["name"], p.get("commonName"), p.get("strength"), p.get("form"), p.get("atc"), p.get("rxStatus"), COUNTRY),
            )
            search = " ".join(normalize_text(x) for x in (p["name"], p.get("commonName") or "", p.get("strength") or "") if x)
            conn.execute("INSERT INTO CatalogSearch (productId, searchText) VALUES (?, ?)", (pid, search))
            stats["products"] += 1
            for pack in p.get("packs", []):
                ean = normalize_ean(pack.get("ean", ""))
                if ean is None:
                    stats["invalidEan"] += 1
                    continue
                if ean in seen_eans:
                    stats["duplicateEan"] += 1
                    continue
                seen_eans.add(ean)
                conn.execute(
                    "INSERT INTO CatalogPack (ean, productId, packSize, packUnit, description) VALUES (?,?,?,?,?)",
                    (ean, pid, pack.get("packSize"), pack.get("packUnit"), pack.get("description")),
                )
                stats["packs"] += 1
        conn.commit()
        conn.execute("VACUUM")
    finally:
        conn.close()
    return stats


def sha256_of(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def write_manifest(db_file: Path, out_dir: Path, version: int, base_url: str, schema_version: int) -> dict:
    manifest = {
        "version": version,
        "schemaVersion": schema_version,
        "generatedAt": dt.datetime.now(dt.timezone.utc).replace(microsecond=0).isoformat().replace("+00:00", "Z"),
        "country": COUNTRY,
        "url": f"{base_url.rstrip('/')}/{db_file.name}" if base_url else db_file.name,
        "sha256": sha256_of(db_file),
        "size": db_file.stat().st_size,
    }
    (out_dir / "manifest.json").write_text(json.dumps(manifest, indent=2) + "\n", encoding="utf-8")
    return manifest


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    src = ap.add_mutually_exclusive_group(required=True)
    src.add_argument("--input", type=Path, help="plik JSON w formacie pośrednim (README.md)")
    src.add_argument("--rpl-url", help="adres albo plik eksportu XML RPL v6.0.0 (rpl_source.py)")
    src.add_argument("--empty", action="store_true", help="pusta baza ze schematem (do assets aplikacji)")
    ap.add_argument("--out", type=Path, required=True, help="katalog wyjściowy")
    ap.add_argument("--schema", type=Path, default=DEFAULT_SCHEMA)
    ap.add_argument("--version", type=int, default=int(dt.date.today().strftime("%Y%m%d")))
    ap.add_argument("--base-url", default="", help="adres, pod którym będzie dostępny plik bazy")
    ap.add_argument("--no-manifest", action="store_true")
    args = ap.parse_args(argv)

    schema = load_schema(args.schema)
    if args.empty:
        products = []
    elif args.input:
        products = json.loads(args.input.read_text(encoding="utf-8"))["products"]
    else:
        from rpl_source import load_products

        products = load_products(args.rpl_url)

    db_name = "catalog.db" if args.empty else f"catalog-{args.version}.db"
    db_file = args.out / db_name
    stats = build_db(products, db_file, schema)
    print(f"{db_file}: {stats}", file=sys.stderr)
    if not args.no_manifest:
        manifest = write_manifest(db_file, args.out, args.version, args.base_url, int(schema["version"]))
        print(json.dumps(manifest), file=sys.stderr)
    return 0


if __name__ == "__main__":
    sys.exit(main())
