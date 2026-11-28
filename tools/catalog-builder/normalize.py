"""Normalizacja tekstu i EAN. Te same reguły co CatalogText.kt w aplikacji (wspólne test_vectors.json)."""
import re
import unicodedata

_NON_ALNUM = re.compile(r"[^a-z0-9]+")


def normalize_text(text: str) -> str:
    lower = text.lower().replace("ł", "l")
    stripped = "".join(c for c in unicodedata.normalize("NFD", lower) if unicodedata.category(c) != "Mn")
    return _NON_ALNUM.sub(" ", stripped).strip()


def _checksum_valid(code: str) -> bool:
    body = [int(c) for c in code[:-1]]
    total = sum(d * (3 if i % 2 == 0 else 1) for i, d in enumerate(reversed(body)))
    return (10 - total % 10) % 10 == int(code[-1])


def normalize_ean(raw: str):
    """EAN do 13 cyfr (14-cyfrowy z wiodącym zerem → 13, UPC-A → EAN-13). None dla niepoprawnych."""
    digits = "".join(c for c in str(raw) if c.isdigit())
    if len(digits) == 14 and digits.startswith("0"):
        digits = digits[1:]
    if len(digits) == 12:
        digits = "0" + digits
    if len(digits) not in (13, 8):
        return None
    return digits if _checksum_valid(digits) else None
