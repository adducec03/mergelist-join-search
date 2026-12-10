# Caratteristiche del dataset "tables"

> Sezione 1 della presentazione (traccia: *caratteristiche del dataset*).
> Ogni numero deve provenire da `results/stats/` (comandi `stats` e `index-stats`); ogni grafico da `results/figures/`.
> I numeri di `docs/notes/dataset-exploration.md` servono solo come controllo, non vanno copiati qui.
> Stato: **da compilare** (fase F2).

## Provenienza e formato

- Fonte: progetto Mentor, https://gitlab.com/Rm3UofA/Mentor/Datasets, file `tables.tar.gz` (Git LFS).
- Origine: tabelle Wikipedia dal dump DBpedia 2016-10 (`raw_tables_en`).
- File: `tables.json` (estratto da `tables.tar.gz`), tenuto fuori dal repository (`dataset.path`).
- Formato: JSON Lines, una tabella per riga (`cells[]` con `cleanedText`, `isHeader`, `Coordinates`;
  `maxDimensions`, `headersCleaned`, `referenceContext`, `keyColumn`).
- Dimensione su disco (compresso / estratto): _da compilare_
- Commit / data di download: _da compilare_

## Statistiche richieste dalla traccia

| Statistica | Valore | Fonte |
|---|---|---|
| Numero di tabelle | | `results/stats/summary.csv` |
| Numero medio di righe | | |
| Numero medio di colonne | | |
| Numero medio di valori nulli per tabella | | |

| Distribuzione | Grafico | Osservazioni |
|---|---|---|
| Numero di righe per tabella | `results/figures/rows_hist.png` | |
| Numero di colonne per tabella | `results/figures/cols_hist.png` | |
| Valori distinti per colonna | `results/figures/distinct_hist.png` | |

## Statistiche extra (scelte dal gruppo)

### Frequenza dei valori (lunghezza delle posting list) — comando `index-stats`, dopo F3

| Statistica | Valore |
|---|---|
| Valori distinti nell'intero lake (dimensione del dizionario) | |
| Lunghezza media / mediana / massima delle posting list | |
| Top 20 valori più frequenti | `results/stats/top_values.csv` |

Grafico: `results/figures/posting_length_hist.png` (scala log-log).

### Tipi di colonna

Grafico: `results/figures/column_types.png`.

| Tipo | % colonne | Criterio di classificazione |
|---|---|---|
| Numerica | | tipo più frequente tra i valori distinti della colonna (numero / data / testo) |
| Data | | |
| Testuale | | |

## Anomalie riscontrate

| Anomalia | Quante | Trattamento |
|---|---|---|
| Righe JSON non valide | | saltate |
| Celle fuori da `maxDimensions` | | |
| Tabelle senza header | | |
| Colonne senza valori validi | | non indicizzate |

## Cosa ci dicono i dati (implicazioni per il problema)

_Da compilare: es. distribuzioni a coda lunga, valori frequenti che allungano le posting list e producono
join casuali, quota di colonne numeriche, dimensione tipica di una query._
