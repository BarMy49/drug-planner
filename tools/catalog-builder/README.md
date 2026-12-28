# catalog-builder

Narzędzie deweloperskie. Aplikacja buduje katalog sama, na urządzeniu (`RplExportParser.kt`, `CatalogBuilder.kt`).
Skrypt służy do przygotowania pustej bazy w assets i do porównania wyniku aplikacji z niezależną implementacją;
testy obu stron używają tych samych plików (`test_vectors.json`, `fixtures/rpl_sample.xml`).
Wymaga tylko Pythona 3.10+ (biblioteka standardowa).

```bash
python3 test_build_catalog.py                                  # testy
python3 build_catalog.py --input fixtures/sample_products.json --out build/
python3 build_catalog.py --empty --out ../../app/src/main/assets/catalog --no-manifest   # baza w assets
python3 build_catalog.py --rpl-url https://rejestry.ezdrowie.gov.pl/api/rpl/medicinal-products/public-pl-report/6.0.0/overall.xml --out build/ --base-url https://github.com/<owner>/<repo>/releases/download/catalog-latest
```

## Źródło RPL

Pełny eksport XML Rejestru Produktów Leczniczych (Centrum e-Zdrowia), format v6.0.0:
`https://rejestry.ezdrowie.gov.pl/api/rpl/medicinal-products/public-pl-report/6.0.0/overall.xml`
(schemat: `.../6.0.0/xml-schema-definition.xsd`). `rpl_source.py` przyjmuje adres albo ścieżkę do pobranego pliku.
Mapowanie: `rodzajPreparatu="ludzki"` → produkt dla ludzi; `waznoscPozwolenia` „Pozwolenie zawieszone” albo data przed
`stanNaDzien` → pozwolenie nieaktywne; `kodGTIN` → EAN; opakowania `skasowane="TAK"` są pomijane; wielkość opakowania to
liczba × pojemność pierwszej jednostki opakowania (np. 10 × 2,5 ml = 25 ml). Inna wersja formatu jest odrzucana.
Fikcyjny przykład formatu jest w `fixtures/rpl_sample.xml`.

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
