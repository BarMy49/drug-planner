import json
import sqlite3
import sys
import tempfile
import unittest
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent))

import build_catalog  # noqa: E402
from normalize import normalize_ean, normalize_text  # noqa: E402

HERE = Path(__file__).parent
VECTORS = json.loads((HERE / "test_vectors.json").read_text(encoding="utf-8"))


class NormalizeTest(unittest.TestCase):
    def test_text_vectors(self):
        for raw, expected in VECTORS["text"]:
            self.assertEqual(expected, normalize_text(raw), raw)

    def test_ean_vectors(self):
        for raw, expected in VECTORS["ean"]:
            self.assertEqual(expected, normalize_ean(raw), raw)


class BuildTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.out = Path(self.tmp.name)

    def tearDown(self):
        self.tmp.cleanup()

    def build(self):
        build_catalog.main(["--input", str(HERE / "fixtures/sample_products.json"), "--out", str(self.out), "--version", "20270104",
                            "--base-url", "https://example.invalid/dl"])
        return self.out / "catalog-20270104.db"

    def test_filters_and_normalizes(self):
        db = sqlite3.connect(self.build())
        ids = [r[0] for r in db.execute("SELECT id FROM CatalogProduct ORDER BY id")]
        self.assertEqual(["T1", "T2"], ids)
        eans = [r[0] for r in db.execute("SELECT ean FROM CatalogPack ORDER BY ean")]
        self.assertEqual(["5909990733828", "96385074"], eans)
        self.assertEqual({"PL"}, {r[0] for r in db.execute("SELECT country FROM CatalogProduct")})

    def test_fts_search_without_polish_characters(self):
        db = sqlite3.connect(self.build())
        rows = db.execute("SELECT productId FROM CatalogSearch WHERE CatalogSearch MATCH 'zolto*'").fetchall()
        self.assertEqual([("T2",)], rows)
        rows = db.execute("SELECT productId FROM CatalogSearch WHERE CatalogSearch MATCH 'ibupro*'").fetchall()
        self.assertEqual([("T1",)], rows)

    def test_room_metadata(self):
        db = sqlite3.connect(self.build())
        schema = build_catalog.load_schema(build_catalog.DEFAULT_SCHEMA)
        self.assertEqual(schema["version"], db.execute("PRAGMA user_version").fetchone()[0])
        self.assertEqual(schema["identityHash"], db.execute("SELECT identity_hash FROM room_master_table").fetchone()[0])

    def test_manifest(self):
        db_file = self.build()
        manifest = json.loads((self.out / "manifest.json").read_text())
        self.assertEqual(20270104, manifest["version"])
        self.assertEqual("PL", manifest["country"])
        self.assertEqual("https://example.invalid/dl/catalog-20270104.db", manifest["url"])
        self.assertEqual(build_catalog.sha256_of(db_file), manifest["sha256"])
        self.assertEqual(db_file.stat().st_size, manifest["size"])
        self.assertEqual(1, manifest["schemaVersion"])

    def test_empty(self):
        build_catalog.main(["--empty", "--out", str(self.out), "--no-manifest"])
        db = sqlite3.connect(self.out / "catalog.db")
        self.assertEqual(0, db.execute("SELECT COUNT(*) FROM CatalogProduct").fetchone()[0])


class RplSourceTest(unittest.TestCase):
    def setUp(self):
        import rpl_source

        self.rpl = rpl_source
        self.products = {p["id"]: p for p in rpl_source.load_products(str(HERE / "fixtures/rpl_sample.xml"))}

    def test_maps_fields_and_skips_deleted_packs(self):
        p = self.products["900001"]
        self.assertEqual(("Testoprofen", "Ibuprofenum", "200 mg", "Tabletki powlekane", "M01AE01", "OTC"),
                         (p["name"], p["commonName"], p["strength"], p["form"], p["atc"], p["rxStatus"]))
        self.assertTrue(p["isHuman"] and p["authorizationActive"])
        self.assertEqual([{"ean": "05909990733828", "packSize": 20.0, "packUnit": "tabl.", "description": "20 tabl. w blistrze"}],
                         p["packs"])

    def test_multi_unit_pack_uses_first_with_capacity(self):
        pack = self.products["900002"]["packs"][0]
        self.assertEqual(25.0, pack["packSize"])
        self.assertEqual("ml", pack["packUnit"])
        self.assertEqual("10 amp.-strzyk. 2,5 ml + 1 igła", pack["description"])

    def test_authorization_status(self):
        self.assertTrue(self.products["900002"]["authorizationActive"])
        self.assertFalse(self.products["900003"]["authorizationActive"])  # data ważności przed stanNaDzien
        self.assertFalse(self.products["900004"]["authorizationActive"])
        self.assertFalse(self.products["900005"]["isHuman"])

    def test_build_from_rpl_keeps_only_active_human_products(self):
        with tempfile.TemporaryDirectory() as tmp:
            build_catalog.main(["--rpl-url", str(HERE / "fixtures/rpl_sample.xml"), "--out", tmp, "--version", "1", "--no-manifest"])
            db = sqlite3.connect(Path(tmp) / "catalog-1.db")
            self.assertEqual(["900001", "900002"], [r[0] for r in db.execute("SELECT id FROM CatalogProduct ORDER BY id")])
            self.assertEqual(2, db.execute("SELECT COUNT(*) FROM CatalogPack").fetchone()[0])

    def test_rejects_other_files(self):
        with tempfile.NamedTemporaryFile("w", suffix=".xml", delete=False) as f:
            f.write('<?xml version="1.0"?><produktyLecznicze xmlns="urn:inna-wersja"/>')
        with self.assertRaises(self.rpl.RplFormatError):
            self.rpl.load_products(f.name)
        Path(f.name).unlink()


if __name__ == "__main__":
    unittest.main()
