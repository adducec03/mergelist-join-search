# Caratteristiche del dataset "tables"

> Sezione 1 della presentazione (traccia: *caratteristiche del dataset*).
> Ogni numero deve provenire da `results/stats/` (comandi `stats` e `index-stats`); ogni grafico da `results/figures/`.
> I numeri di `docs/notes/dataset-exploration.md` servono solo come controllo, non vanno copiati qui.
> Stato: compilato (fase F2); le implicazioni rimandano ai risultati degli esperimenti.

## Provenienza e formato

- Fonte: progetto Mentor, https://gitlab.com/Rm3UofA/Mentor/Datasets, file `tables.tar.gz` (Git LFS).
- Origine: tabelle Wikipedia dal dump DBpedia 2016-10 (`raw_tables_en`).
- File: `tables.json` (estratto da `tables.tar.gz`), tenuto fuori dal repository (`dataset.path`).
- Formato: JSON Lines, una tabella per riga (`cells[]` con `cleanedText`, `isHeader`, `Coordinates`;
  `maxDimensions`, `headersCleaned`, `referenceContext`, `keyColumn`).
- Dimensione su disco (compresso / estratto): `tables.tar.gz` 1.037.351.407 byte (~0,97 GiB) / `tables.json` 15.278.412.180 byte (~14,2 GiB)
- Commit / data di download: _da compilare_

## Statistiche richieste dalla traccia

Comando: `java -jar mergelist/target/mergelist.jar stats` (dataset completo, 1 min 43 s; 2 min 36 s dal disco USB con il conteggio delle anomalie), commit: `d4f1c0c` (statistiche), `22f4855` (conteggio delle anomalie).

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

![Righe per tabella](../../results/figures/rows_hist.png)

*Righe per tabella (scala log-log). La maggior parte delle tabelle ha meno di 20 righe (picco a 6, media 17,05); la
coda arriva a 6.101. Spicca un punto fuori dalla retta a **esattamente 100 righe**: vedi Anomalie.*

![Colonne per tabella](../../results/figures/cols_hist.png)

*Colonne per tabella (scala log-log). Le tabelle sono strette: picco a 3 colonne, media 4,32; poche centinaia di
tabelle superano le 50 colonne.*

![Valori distinti per colonna](../../results/figures/distinct_hist.png)

*Valori distinti per colonna (scala log-log). È la dimensione tipica di una query: mediana 6, il 75,2% delle colonne
con valori ne ha al massimo 10 (le colonne senza valori, 0 sull'asse x, non compaiono in scala log). Anche qui un punto
anomalo a **esattamente 100 valori**.*

## Statistiche extra (scelte dal gruppo)

### Frequenza dei valori (lunghezza delle posting list)

Comando: `java -jar mergelist/target/mergelist.jar index-stats full` (indice completo, 3 s), commit: `692d49c`.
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

![Frequenza dei valori](../../results/figures/posting_length_hist.png)

*Grafico `results/figures/posting_length_hist.png` (scala log-log; dati: `results/stats/posting_length_distribution.csv`).
Per ogni lunghezza di posting list, quanti valori la hanno. I punti stanno quasi su una retta: legge di potenza. Milioni
di valori compaiono in una sola colonna (in alto a sinistra), pochissimi in centinaia di migliaia (in basso a destra):
sono loro a rendere costose le query di MergeList.*

Top 10 (da `results/stats/top_values.csv`): `turnout` (341.219 colonne), `majority` (233.153), `swing` (111.245),
`1` (81.232), `conservative` (74.332), `informal votes` (67.973), `labour` (67.967), `2` (67.738),
`total formal votes` (66.603), `0` (60.776). Nei top 20 ci sono anche numeri piccoli (`3`…`7`) e
risultati sportivi (`1–1`, `1–0`, `2–1`).

### Tipi di colonna

![Tipi di colonna](../../results/figures/column_types.png)

*Grafico `results/figures/column_types.png`: numero di colonne per tipo.*

| Tipo | % colonne | Criterio di classificazione |
|---|---|---|
| Numerica | 16,12% (383.467) | tipo più frequente tra i valori distinti della colonna (numero / data / testo) |
| Data | 0,40% (9.551) | |
| Testuale | 82,50% (1.962.362) | |
| Vuota (nessun valore) | 0,97% (23.146) | |

Fonte: `results/stats/column_types.csv`.

## Anomalie riscontrate

Contate durante il comando `stats` (Parser + `DatasetStats`), fonte `results/stats/anomalies.csv`; colonne non
indicizzate da `results/index/full.csv`.

| Anomalia | Quante | Trattamento |
|---|---|---|
| Righe JSON non valide | 0 | sarebbero saltate e contate |
| Celle senza `Coordinates` valide | 0 | sarebbero saltate |
| Celle fuori da `maxDimensions` | 0 | — |
| Tabelle con `maxDimensions` diverso dalle celle presenti | 562 | si usano le celle presenti (D13): `maxDimensions` arriva a 28.999 colonne, le colonne con dati al massimo a 1.000 |
| Tabelle senza header (nessuna cella header non vuota in riga 0) | 39.732 (7,2%) | colonne chiamate `column_<n>` |
| Celle header fuori dalla riga 0 | 884.710, in 78.061 tabelle (14,2%) | scartate (D14): header ripetuti o su più livelli, righe riassuntive, header di riga |
| Tabelle senza celle di dati | 0 | — |
| Colonne senza valori (tutte le celle vuote) | 23.146 | contate nelle statistiche, non indicizzate |
| Tabelle con esattamente 100 righe | 5.074, contro 136 con 99 righe e 155 con 101 (`results/stats/rows_distribution.csv`); allo stesso modo 9.982 colonne con 100 valori distinti, contro 342 e 285 (`distinct_values_distribution.csv`) | nessuno; ipotesi da verificare: tabelle troncate a 100 righe durante l'estrazione originale |
| Colonne non indicizzate in totale | 35.607 (= 2.378.526 lette − 2.342.919 indicizzate) | le 23.146 vuote + 12.461 con soli marcatori di nullo dopo la normalizzazione (`-`, `n/a`, …) o valori troppo lunghi |

Nota per E5b: le 39.732 tabelle senza header hanno colonne chiamate `column_<n>`; nel confronto degli header
vanno trattate come header mancanti, altrimenti due colonne `column_0` risulterebbero "simili".

## Cosa ci dicono i dati (implicazioni per il problema)

Le caratteristiche del dataset che spiegano i risultati degli esperimenti (schede in `EXPERIMENTS.md`).

**1. Tabelle piccole → query piccole e overlap bassi.**
Le tabelle hanno in media 17,05 righe e 4,32 colonne (`results/stats/summary.csv`); la mediana dei valori distinti
per colonna è 6 e il 75,2% delle colonne con valori ne ha al massimo 10, solo lo 0,16% più di 200 (calcolati da
`results/stats/distinct_values_distribution.csv`). Una query tipica ha quindi pochi valori: gli overlap sono piccoli
(1–2 valori in comune nei join veri) e i pareggi nel top-10 frequenti, per cui l'ordine tra risultati con lo stesso
overlap dipende solo dal docId (E5a).

**2. Quasi tutti i valori sono unici → posting list corte e query tipiche veloci.**
Il 78,85% dei 9.281.621 valori distinti compare in una sola colonna; la posting list ha lunghezza mediana 1 e media 2,70
(`results/stats/values_summary.csv`, grafico `results/figures/posting_length_hist.png`, legge di potenza). Per questo
MergeList ha latenza mediana di 1,8 ms sull'indice completo (`results/e3/summary.csv`). Inoltre questi valori non
possono generare nessun join.

**3. Pochi valori frequentissimi → coda lenta di MergeList e falsi positivi.**
I 100 valori più frequenti contengono il 12,12% di tutti i posting (`results/stats/values_summary.csv`); i primi sono
`turnout` (341.219 colonne), `majority` (233.153), `swing` (111.245) e numeri piccoli (`results/stats/top_values.csv`).
MergeList legge per intero queste posting list: le query con 1–10 valori sono in media più lente (10,7 ms) di quelle
con 51–200 valori (2,2 ms), e una colonna di 9 valori (`Lingga`, partiti malesi) legge 642.432 posting in 50,3 ms
contro 0,8 ms di Lucene, che grazie al pruning li salta (`results/e3/summary.csv`, `results/e3/measures.csv`).
Gli stessi valori producono join senza significato (categoria G di E5a).

**4. Dominio sbilanciato e tabelle da template → overlap alto ma tabelle unionabili, non joinabili.**
I valori più frequenti vengono dai riquadri elettorali di Wikipedia; molte tabelle (elezioni, stagioni sportive,
campionati) sono generate dallo stesso template e condividono quasi tutti i valori di una colonna (`Party`, `League`,
`Votes`). MergeList le mette in cima, ma sono istanze diverse dello stesso fenomeno: si impilano (UNION), non si
uniscono (JOIN). In E5b il 94% dei risultati giudicati rilevanti dalla regola sugli header ha un header identico alla
query, soprattutto `party`, `candidate`, `votes` (`results/e5b/results.csv`). Il caso è ambiguo anche per le persone:
in E5a i giudici si sono divisi 2 a 1 su queste tabelle (query 3 e 13, `results/e5a/judgments.csv`).

**5. Colonne numeriche (16,12%) → join casuali.**
Numeri, anni e date coincidono per caso tra tabelle che non c'entrano (`results/stats/column_types.csv`; categoria N di
E5a, es. anni 1970–1980, numeri 1–256 contro il catalogo di Vivaldi). Anche con la regola sugli header le query
numeriche hanno P@10 = 0,297 contro 0,542 delle testuali (`results/e5b/summary.csv`).

**6. Valori sporchi → join veri persi e falsi positivi.**
I testi delle celle contengono residui di Wikipedia: dimensioni delle bandierine (`23x15px`), nomi scritti due volte
(chiave di ordinamento + nome, es. `mršić, stankostanko mršić`), segnaposto come `tbd`. Con l'uguaglianza esatta dopo la
normalizzazione media, lo stesso allenatore o atleta scritto in modo diverso non viene trovato, mentre `23x15px tbd`
genera falsi positivi (esempi in `results/e5a/judgments.csv`, query 12, 17, 18). Non quantificato.

**7. Header mancanti o generici → limite della valutazione automatica.**
Il 7,2% delle tabelle non ha header (39.732, `results/stats/anomalies.csv`) e molti header sono generici (`Name`,
`Year`, `Votes`): una metrica basata sugli header (E5b) misura la somiglianza di schema più che la joinabilità.

**In sintesi:** su questo data lake l'overlap esatto è calcolato correttamente ed efficientemente per le query tipiche,
ma premia la somiglianza di formato e di template più di quella di contenuto: i join utili sono spesso quelli con
overlap basso su valori specifici (persone, luoghi).
