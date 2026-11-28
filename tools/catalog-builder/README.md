# catalog-builder

Buduje `catalog.db` (SQLite) i `manifest.json` dla aplikacji. Wymaga tylko Pythona 3.10+ (biblioteka standardowa).

```bash
python3 test_build_catalog.py                                  # testy
python3 build_catalog.py --input fixtures/sample_products.json --out build/
python3 build_catalog.py --empty --out ../../app/src/main/assets/catalog --no-manifest   # baza w assets
python3 build_catalog.py --rpl-url "$RPL_EXPORT_URL" --out build/ --base-url https://github.com/<owner>/<repo>/releases/download/catalog-latest
```

## Źródło RPL

TODO(human): ustalić aktualny adres i format eksportu Rejestru Produktów Leczniczych
(wyszukiwarka publiczna: rejestrymedyczne.ezdrowie.gov.pl/rpl/search/public) oraz warunki ponownego
wykorzystania danych. Parser trzeba dopisać w `rpl_source.py` (`load_products`). Do tego czasu workflow
`catalog.yml` kończy się komunikatem i niczego nie publikuje, a aplikacja ma pusty katalog z assets.

## Format pośredni

`load_products` i plik `--input` zwracają listę produktów:

```json
{"products": [{
  "id": "100123", "name": "Nazwa", "commonName": "Substancja", "strength": "500 mg",
  "form": "Tabletki powlekane", "atc": "N02BE01", "rxStatus": "OTC",
  "isHuman": true, "authorizationActive": true,
  "packs": [{"ean": "05909990000000", "packSize": 20, "packUnit": "tabl.", "description": "20 tabl."}]
}]}
```

Builder zostawia tylko produkty dla ludzi z aktywnym pozwoleniem, normalizuje EAN do 13 cyfr
(14-cyfrowe z wiodącym zerem, UPC-A), odrzuca kody z błędną sumą kontrolną i duplikaty, a tekst
wyszukiwania normalizuje (małe litery, bez polskich znaków). Te same reguły ma aplikacja
(`CatalogText.kt`); oba zestawy testów używają `test_vectors.json`.

## Schemat

Tabele (`CatalogProduct`, `CatalogPack`, `CatalogSearch` FTS4) są tworzone z eksportu schematu Room
(`app/schemas/pl.drugplanner.data.catalog.CatalogDatabase/<wersja>.json`) razem z `room_master_table`
i `PRAGMA user_version`, więc plik przechodzi walidację Room. Po zmianie encji katalogu w aplikacji
zbuduj aplikację (eksport schematu), a potem bazę z assets od nowa.

## manifest.json

```json
{"version": 20270104, "schemaVersion": 1, "generatedAt": "2027-01-04T03:17:00Z", "country": "PL",
 "url": "https://.../catalog-20270104.db", "sha256": "…", "size": 123456}
```

`schemaVersion` (dodatkowe pole) pozwala aplikacji odrzucić katalog o innym schemacie.
