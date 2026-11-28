"""Źródło danych: Rejestr Produktów Leczniczych (CeZ, rejestry.ezdrowie.gov.pl).

Pełny eksport XML w wersji 6.0.0 (przestrzeń nazw `eksport-danych-v6.0.0`, schemat XSD obok
pliku na serwerze). Plik ma ok. 75 MB, więc jest czytany strumieniowo (`iterparse`).
`load_products` zwraca listę produktów w formacie pośrednim z README.md.
"""

import datetime as dt
import re
import tempfile
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

DEFAULT_URL = "https://rejestry.ezdrowie.gov.pl/api/rpl/medicinal-products/public-pl-report/6.0.0/overall.xml"
NS = "{http://rejestry.ezdrowie.gov.pl/rpl/eksport-danych-v6.0.0}"


class RplSourceNotConfigured(RuntimeError):
    pass


class RplFormatError(RuntimeError):
    pass


def _number(text):
    """'2,5' → 2.5; puste albo nieliczbowe → None."""
    if not text:
        return None
    try:
        value = float(text.strip().replace(",", "."))
    except ValueError:
        return None
    return value if value > 0 else None


def _active(validity: str, as_of: dt.date) -> bool:
    """`waznoscPozwolenia`: „Bezterminowe”, data RRRR-MM-DD, puste albo „Pozwolenie zawieszone”."""
    v = (validity or "").strip()
    if v.lower().startswith("pozwolenie zawieszone"):
        return False
    if re.fullmatch(r"\d{4}-\d{2}-\d{2}", v):
        return dt.date.fromisoformat(v) >= as_of
    return True


def _pack(el):
    """Opakowanie: wielkość i jednostka z pierwszej jednostki opakowania, która ma pojemność."""
    parts = []
    size = unit = None
    for j in el.iter(NS + "jednostkaOpakowania"):
        count = _number(j.get("liczbaOpakowan"))
        kind = (j.get("rodzajOpakowania") or "").strip()
        capacity = _number(j.get("pojemnosc"))
        cap_unit = (j.get("jednostkaPojemnosci") or "").strip()
        extra = (j.get("informacjeDodatkowe") or "").strip()
        text = " ".join(
            x
            for x in (
                f"{j.get('liczbaOpakowan')}" if count else "",
                kind,
                f"{j.get('pojemnosc')} {cap_unit}".strip() if capacity else "",
                extra,
            )
            if x
        )
        if text:
            parts.append(text)
        if size is None:
            if capacity and cap_unit:
                size, unit = (count or 1) * capacity, cap_unit
            elif count and kind:
                size, unit = count, kind
    return {
        "ean": (el.get("kodGTIN") or "").strip(),
        "packSize": round(size, 3) if size else None,
        "packUnit": unit,
        "description": " + ".join(parts) or None,
        "rxStatus": (el.get("kategoriaDostepnosci") or "").strip() or None,
    }


def parse(source, as_of: dt.date | None = None):
    """Czyta eksport z pliku albo strumienia. Pomija skasowane opakowania."""
    products = []
    stated = None
    for event, el in ET.iterparse(source, events=("start", "end")):
        if event == "start":
            if el.tag == NS + "produktyLecznicze":
                stated = el.get("stanNaDzien")
            elif stated is None and el.tag.endswith("produktyLecznicze"):
                raise RplFormatError(f"Nieobsługiwana wersja eksportu RPL: {el.tag}")
            continue
        if el.tag != NS + "produktLeczniczy":
            continue
        day = as_of or (dt.date.fromisoformat(stated) if stated else dt.date.today())
        packs = [_pack(o) for o in el.iter(NS + "opakowanie") if (o.get("skasowane") or "").upper() != "TAK"]
        statuses = [p.pop("rxStatus") for p in packs]
        atc = next((a.text.strip() for a in el.iter(NS + "kodATC") if a.text and a.text.strip()), None)
        products.append(
            {
                "id": el.get("id"),
                "name": (el.get("nazwaProduktu") or "").strip(),
                "commonName": (el.get("nazwaPowszechnieStosowana") or "").strip() or None,
                "strength": (el.get("moc") or "").strip() or None,
                "form": (el.get("nazwaPostaciFarmaceutycznej") or "").strip() or None,
                "atc": atc,
                # Najczęstsza kategoria dostępności wśród opakowań (zwykle wszystkie mają tę samą).
                "rxStatus": max(set(s for s in statuses if s), key=statuses.count, default=None),
                "isHuman": (el.get("rodzajPreparatu") or "").strip().lower() == "ludzki",
                "authorizationActive": _active(el.get("waznoscPozwolenia"), day),
                "packs": packs,
            }
        )
        el.clear()
    if stated is None:
        raise RplFormatError("Plik nie jest eksportem RPL (brak elementu produktyLecznicze v6.0.0)")
    return [p for p in products if p["id"] and p["name"]]


def load_products(export_url: str):
    """Pobiera eksport (adres http(s) albo ścieżka do pliku) i zwraca produkty w formacie pośrednim."""
    url = export_url or DEFAULT_URL
    if not re.match(r"https?://", url):
        return parse(Path(url))
    with tempfile.TemporaryDirectory() as tmp:
        target = Path(tmp) / "rpl.xml"
        req = urllib.request.Request(url, headers={"User-Agent": "DrugPlanner-CatalogBuilder"})
        with urllib.request.urlopen(req, timeout=300) as resp, target.open("wb") as out:
            while chunk := resp.read(1 << 20):
                out.write(chunk)
        return parse(target)
