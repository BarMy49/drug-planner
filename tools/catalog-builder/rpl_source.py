"""Źródło danych: Rejestr Produktów Leczniczych (URPL).

TODO(human): ustalić aktualny adres i format eksportu RPL (np. plik XML/CSV z
rejestrymedyczne.ezdrowie.gov.pl) oraz warunki ponownego wykorzystania danych
(licencja, wymagane podanie źródła). Specyfikacja tego nie określa, więc parser
nie został napisany. Po ustaleniu formatu zaimplementuj `load_products`, tak żeby
zwracała listę słowników w formacie pośrednim opisanym w README.md
(pola: id, name, commonName, strength, form, atc, rxStatus, isHuman,
authorizationActive, packs[ean, packSize, packUnit, description]).
"""


class RplSourceNotConfigured(RuntimeError):
    pass


def load_products(export_url: str):
    raise RplSourceNotConfigured(
        "Parser eksportu RPL nie jest jeszcze zaimplementowany (TODO(human) w tools/catalog-builder/rpl_source.py). "
        f"Podany adres: {export_url!r}"
    )
