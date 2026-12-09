# Esplorazione del dataset `tables.json`

> **Nota di sviluppo, non report.** Analisi esplorativa eseguita il 9/12/2026 **fuori dal repository**
> (script non versionato): i numeri qui sotto non sono riproducibili dal codice del progetto e **non** vanno
> copiati in `docs/report/DATASET.md`. Servono come riferimento sul formato e come **controllo incrociato**
> dei comandi `stats` e `index-stats` (es. 550.271 tabelle, 43.452.478 celle).
> Il file si legge in streaming con `TableReader` (Java), mai caricandolo intero in memoria.

## 1. Panoramica

| Voce | Valore |
|---|---|
| File | `tables.json` (15,28 GB) — copia compressa: `tables.tar.gz` (1,04 GB) |
| Formato | **JSON Lines**: un oggetto JSON per riga = **una tabella** |
| Origine | Export MongoDB del progetto *WikiTEF* (Università Roma Tre), tabelle estratte da Wikipedia / DBpedia 2016-10 |
| Numero di tabelle | **550.271** |
| Pagine Wikipedia distinte | ~267.500 (≈ 2 tabelle per pagina) |
| Celle totali | **43.452.478** |
| Righe JSON malformate | 0 |
| ID duplicati | 0 |
| Dimensione media di una riga | ~28 KB (max ~12 MB) |

I file `._tables.json` e `._tables.tar.gz` sono metadati di macOS e vanno ignorati.

## 2. Struttura di un record (tabella)

| Campo | Tipo | Presenza | Descrizione |
|---|---|---|---|
| `_id` | oggetto `{"$oid": ...}` | 100% | ObjectId MongoDB |
| `className` | stringa | 100% | Sempre `it.uniroma3.WikiTEF.model.Table.Table` |
| `id` | stringa | 100% | URI DBpedia univoco, es. `http://dbpedia.org/resource/Afroasiatic_languages?dbpv=2016-10&nif=table&ref=7_2` |
| `referenceContext` | stringa | 100% | Titolo della pagina Wikipedia di provenienza |
| `type` | stringa | 100% | Tipo NIF (`...nif-core#OffsetBasedString`) |
| `beginIndex`, `endIndex` | stringa (numerica) | 100% | Offset nel testo della pagina — attenzione: sono stringhe, non interi |
| `classe` | stringa | 100% | Classe CSS della tabella Wikipedia |
| `maxDimensions` | oggetto `{row, column}` | 100% | Indici massimi di riga e colonna (**base 0**) |
| `headersCleaned` | lista di stringhe | **91,8%** (mancante in 44.853 tabelle) | Header normalizzati (in genere minuscoli, ordinati alfabeticamente) |
| `keyColumn` | intero | 100% | Indice della colonna chiave |
| `cells` | lista di oggetti | 100% | **Lista piatta** di tutte le celle della tabella |

### Struttura di una cella (`cells[*]`)

| Campo | Tipo | Presenza | Descrizione |
|---|---|---|---|
| `className` | stringa | 100% | `...TableCellHeader` oppure `...TableCellData` |
| `isHeader` | booleano | 100% | `true` per le celle di intestazione |
| `type` | stringa | 100% | Tipo di contenuto (vedi §4) |
| `Coordinates` | oggetto `{row, column}` | 100% | Posizione della cella nella tabella (base 0) |
| `cleanedText` | stringa | 100% | Testo pulito della cella |
| `innerHTML` | stringa | 100% | HTML originale della cella |
| `Rows` | lista di oggetti | 50,3% | Link presenti nella cella: `{Title, Href, LinkBlue}` |

> Le tabelle **non** sono memorizzate come matrici: per ricostruirle bisogna posizionare ogni cella secondo `Coordinates`.

### Esempio (abbreviato)

```json
{
  "_id": {"$oid": "5a708a6ec868a712fd72a664"},
  "className": "it.uniroma3.WikiTEF.model.Table.Table",
  "id": "http://dbpedia.org/resource/Afroasiatic_languages?dbpv=2016-10&nif=table&ref=7_2",
  "beginIndex": "14440", "endIndex": "14440",
  "referenceContext": "Afroasiatic_languages",
  "classe": "wikitable",
  "maxDimensions": {"row": 15, "column": 6},
  "headersCleaned": ["Arabic", "Beja", "Coptic", "Hausa", "Kabyle", "Somali", "↓ number"],
  "keyColumn": 1,
  "cells": [
    {"className": "...TableCellHeader", "isHeader": true, "type": "HEADER",
     "Coordinates": {"row": 0, "column": 1}, "cleanedText": "Arabic",
     "innerHTML": "<a href=\"...\">Arabic</a>",
     "Rows": [{"LinkBlue": true, "Title": "Arabic", "Href": "Arabic"}]},
    {"className": "...TableCellData", "isHeader": false, "type": "TEXT",
     "Coordinates": {"row": 15, "column": 6}, "cleanedText": "suna shan",
     "innerHTML": "<i>suna shan</i>"}
  ]
}
```

## 3. Dimensioni delle tabelle

| Misura | Min | Mediana | Media | 90° perc. | 99° perc. | Max |
|---|---|---|---|---|---|---|
| Righe | 4 | 10 | 18,2 | 35 | 131 | 6.102 |
| Colonne | 2 | 4 | 4,5 | 6 | 17 | 28.999 |
| Celle per tabella | 6 | 36 | 79,0 | 153 | 608 | 30.509 |
| Header (`headersCleaned`) | 0 | 3 | 3,6 | 5 | 10 | 28.999 |

**Distribuzione delle righe**

| Righe | Tabelle | % |
|---|---|---|
| 2–5 | 82.976 | 15,1% |
| 6–10 | 218.574 | 39,7% |
| 11–20 | 135.745 | 24,7% |
| 21–50 | 80.220 | 14,6% |
| 51–100 | 18.766 | 3,4% |
| 101–1000 | 13.916 | 2,5% |
| > 1000 | 74 | 0,01% |

**Distribuzione delle colonne**

| Colonne | Tabelle | % |
|---|---|---|
| 2 | 1.220 | 0,2% |
| 3 | 247.756 | 45,0% |
| 4–5 | 236.445 | 43,0% |
| 6–10 | 50.921 | 9,3% |
| 11–20 | 10.374 | 1,9% |
| > 20 | 3.555 | 0,6% |

## 4. Tipi di cella

| Tipo | Celle | % |
|---|---|---|
| WIKILINK | 21.324.693 | 49,1% |
| TEXT | 10.465.508 | 24,1% |
| NUMERIC | 4.110.246 | 9,5% |
| EMPTY | 3.929.760 | 9,0% |
| HEADER | 3.044.429 | 7,0% |
| DATE | 546.840 | 1,3% |
| LIST | 31.002 | 0,1% |

- Celle con almeno un link (`Rows`): 21.851.081 (50,3%)
- Celle con `cleanedText` vuoto: 3.967.119 (9,1%)

## 5. Classi CSS delle tabelle (`classe`)

| Classe | Tabelle |
|---|---|
| wikitable | 384.449 |
| wikitable sortable | 88.063 |
| wikitable plainrowheaders | 18.847 |
| wikitable succession-box | 17.977 |
| wikitable collapsible | 13.790 |
| sortable wikitable | 8.315 |
| plainrowheaders wikitable hlist | 6.253 |
| wikitable collapsible collapsed | 3.150 |
| altre (centinaia di combinazioni) | ~9.400 |

## 6. Colonna chiave (`keyColumn`)

| keyColumn | Tabelle |
|---|---|
| 0 | 169.045 |
| 1 | 183.348 |
| 2 | 156.732 |
| 3 | 21.496 |
| 4 | 9.210 |
| ≥ 5 | ~10.400 |

## 7. Header più frequenti

| # | Header | Tabelle | # | Header | Tabelle |
|---|---|---|---|---|---|
| 1 | party | 266.740 | 21 | bronze | 15.341 |
| 2 | candidate | 141.709 | 22 | cup | 14.942 |
| 3 | votes | 121.760 | 23 | competition | 14.583 |
| 4 | name | 35.341 | 24 | league cup | 13.205 |
| 5 | location | 30.813 | 25 | player | 13.130 |
| 6 | total | 29.290 | 26 | ∆% | 12.365 |
| 7 | peak chart positions | 27.703 | 27 | league | 11.080 |
| 8 | % | 25.561 | 28 | winner | 10.000 |
| 9 | venue | 23.866 | 29 | chart positions | 9.689 |
| 10 | title | 23.627 | 30 | designation | 9.599 |
| 11 | opponent | 22.385 | 31 | discovery | 9.494 |
| 12 | year | 21.061 | 32 | athlete | 8.859 |
| 13 | team | 20.515 | 33 | description | 8.437 |
| 14 | club performance | 20.304 | 34 | nationality | 8.395 |
| 15 | event | 19.735 | 35 | role | 8.218 |
| 16 | season | 19.556 | 36 | tournament | 8.122 |
| 17 | country | 17.495 | 37 | director | 8.006 |
| 18 | gold | 16.160 | 38 | city | 7.958 |
| 19 | club | 16.140 | 39 | district | 7.794 |
| 20 | silver | 15.381 | 40 | continental | 7.204 |

I domini dominanti sono: **elezioni** (party/candidate/votes/%), **sport** (team, season, club, opponent, medaglie), **musica** (peak chart positions) e **astronomia** (designation/discovery).

## 8. Anomalie e avvertenze

- **27.721 tabelle (5,0%)** hanno un numero di celle diverso da `(row+1) × (column+1)`: probabili celle unite (rowspan/colspan) o mancanti. Gestirle nella ricostruzione della matrice.
- Esistono tabelle con dimensioni estreme (fino a 28.999 colonne / 6.102 righe): probabili outlier da filtrare.
- `headersCleaned` manca in 44.853 tabelle e, quando c'è, è **ordinato alfabeticamente** e quindi non rispecchia l'ordine delle colonne (verificato su un campione di 16.000 tabelle): per l'ordine reale usare le celle header con le loro `Coordinates`. Circa il 2% degli header contiene ancora maiuscole.
- `beginIndex` / `endIndex` sono stringhe.
- Il file è troppo grande per `json.load()`: leggerlo riga per riga.
