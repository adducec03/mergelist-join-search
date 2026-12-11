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

### Frequenza dei valori (lunghezza delle posting list)

Comando: `java -jar mergelist/target/mergelist.jar index-stats full` (indice completo, 3 s), commit: _da compilare dopo il commit_.
La lunghezza della posting list di un valore (`docFreq` del termine, D11) è il numero di colonne che lo contengono,
cioè quanti posting MergeList legge quando quel valore è nella query. Valori già normalizzati (`Normalizer`).

| Statistica | Valore | Fonte |
|---|---|---|
| Valori distinti nell'intero lake (dimensione del dizionario) | 9.281.621 | `results/stats/values_summary.csv` |
| Posting totali (coppie valore–colonna) | 25.018.142 | `results/stats/values_summary.csv` |
| Lunghezza media / mediana / massima delle posting list | 2,70 / 1 / 341.219 | `results/stats/values_summary.csv` |
| Valori presenti in una sola colonna (non possono generare join) | 7.318.282 (78,85%) | `results/stats/values_summary.csv` |
| Quota dei posting nei 100 / 1.000 valori più frequenti | 12,12% / 20,71% | `results/stats/values_summary.csv` |
| Top 20 valori più frequenti | vedi sotto | `results/stats/top_values.csv` |

Grafico: `results/figures/posting_length_hist.png` (scala log-log; dati: `results/stats/posting_length_distribution.csv`).

Top 10 (da `results/stats/top_values.csv`): `turnout` (341.219 colonne), `majority` (233.153), `swing` (111.245),
`1` (81.232), `conservative` (74.332), `informal votes` (67.973), `labour` (67.967), `2` (67.738),
`total formal votes` (66.603), `0` (60.776). Nei top 20 ci sono anche numeri piccoli (`3`…`7`) e
risultati sportivi (`1–1`, `1–0`, `2–1`).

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
