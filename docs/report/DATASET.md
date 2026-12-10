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

Comando: `java -jar mergelist/target/mergelist.jar stats` (dataset completo, 1 min 43 s), commit: _da compilare dopo il commit_.

| Statistica | Valore | Fonte |
|---|---|---|
| Numero di tabelle | 550.271 | `results/stats/summary.csv` |
| Numero di colonne (con almeno una cella di dati) | 2.378.526 | `results/stats/summary.csv` |
| Numero medio di righe (righe di dati, header escluso) | 17,05 | `results/stats/summary.csv` |
| Numero medio di colonne | 4,32 | `results/stats/summary.csv` |
| Numero medio di valori nulli (celle di dati vuote) per tabella | 7,15 | `results/stats/summary.csv` |

Come si contano: righe di una tabella = numero massimo di celle di dati in una sua colonna; colonne = colonne con
almeno una cella non di header; valore nullo = cella di dati con testo vuoto (le celle assenti dal file non sono contate).

| Distribuzione | Grafico | Osservazioni |
|---|---|---|
| Numero di righe per tabella | `results/figures/rows_hist.png` | dati: `results/stats/rows_distribution.csv`; massimo 6.101 righe |
| Numero di colonne per tabella | `results/figures/cols_hist.png` | dati: `results/stats/columns_distribution.csv`; massimo 1.000 colonne |
| Valori distinti per colonna | `results/figures/distinct_hist.png` | dati: `results/stats/distinct_values_distribution.csv`; 23.146 colonne senza valori |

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
| Numerica | 16,12% (383.467) | tipo più frequente tra i valori distinti della colonna (numero / data / testo) |
| Data | 0,40% (9.551) | |
| Testuale | 82,50% (1.962.362) | |
| Vuota (nessun valore) | 0,97% (23.146) | |

Fonte: `results/stats/column_types.csv`.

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
