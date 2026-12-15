# TASKS — Stato del lavoro

> Elenco dei task con checkbox. Si spunta un task **solo** quando è finito e verificato (test verdi / output prodotto).
> Ogni task rimanda alla fase di PLAN.md. Nuovi task scoperti strada facendo vanno aggiunti nella fase giusta.
> Scadenza consegna: **13/12/2026 ore 18:00**.

## F0 — Setup
- [x] Scrivere CLAUDE.md, SPEC.md (intervista), PLAN.md (modalità plan), TASKS.md
- [x] Creare gli scheletri dei documenti di resoconto in `docs/report/`
- [x] Inizializzare il progetto Maven in `mergelist/` (Java 17, Lucene 9.12.1)
- [x] Aggiungere al `pom.xml` Jackson, XChart, JUnit 5 e i plugin surefire e shade (`mvn package` verificato)
- [x] Aggiornare `.gitignore` (`data/` tranne `data/toy/`, `index/`, `target/`, `config.properties`)
- [x] `config.example.properties` (versionato) e classe `Config` che legge `config.properties` + test (`ConfigTest`, 4 test verdi)
- [x] `Main` con `switch` sui comandi e comando `check` (percorsi + esistenza del dataset)
- [x] Ognuno: creare il proprio `config.properties` con `dataset.path` e verificarlo con `check`
- [x] Spostare l'analisi esplorativa in `docs/notes/dataset-exploration.md`
- [x] Ispezionare alcune tabelle reali: header multipli, celle mancanti, colspan, valori tipici

## F1 — Lettura e modello
- [x] `TableColumn` (`it.mergelist.models`): una colonna con id, tabella, header, valori distinti, celle e celle vuote
- [x] `Parser` (`it.mergelist.importer`): una riga del dataset → lista di `TableColumn`, ricostruita da `Coordinates` (`ParserTest`)
- [x] `Normalizer` (`it.mergelist.importer`): NFKC, minuscolo, trim, spazi collassati, scarto dei valori nulli; accenti mantenuti (`NormalizerTest`, 6 test)
- [x] Righe JSON non valide saltate e contate (in `Main.readStats`)
- [x] Report: aggiornare `docs/report/CHALLENGES.md` con le sfide affrontate nella fase; decisioni nuove in `DECISIONS.md` (C2, D13)

## F2 — Statistiche del dataset (SPEC §7.1)
- [x] `DatasetStats` (`it.mergelist.stats`): n. tabelle, media righe, media colonne, media valori nulli per tabella — testato su dati di prova
- [x] Distribuzioni: n. righe, n. colonne, valori distinti per colonna — testato su dati di prova
- [x] Statistiche extra — tipi di colonna: quota numeriche / testuali / date (tipo più frequente tra i valori distinti, perché `TableColumn` non espone il campo `type` delle celle)
- [x] Statistiche extra — frequenza valori (`IndexStats`, comando `index-stats [nome]`, `IndexStatsTest`): dizionario 9.281.621 valori, 25.018.142 posting, 78,85% dei valori in una sola colonna, top 20 → `results/stats/values_summary.csv`, `posting_length_distribution.csv`, `top_values.csv`, `results/figures/posting_length_hist.png`
- [x] Controllo incrociato con `docs/notes/dataset-exploration.md`: tabelle identiche (550.271); differenze su righe (17,05 vs 18,2) e colonne massime (1.000 vs 28.999) dovute al conteggio (noi: solo celle di dati; note: `maxDimensions`)
- [x] Export CSV (`DatasetStats.writeCsv`): `summary.csv`, tre distribuzioni, `column_types.csv`
- [x] `TableColumn` + `Parser`: aggiunti `tableId`, `cellCount`, `nullCount`; restituite anche le colonne tutte vuote (`ParserTest`)
- [x] Comando `stats [n]`: legge il dataset riga per riga con il `Parser` → `results/stats/*.csv`, `results/figures/*.png` (dataset completo: 1 min 43 s)
- [x] Grafici con XChart (`StatsCharts.write`): `rows_hist`, `cols_hist`, `distinct_hist` (punti, asse Y log; asse X log se i valori coprono > 2 ordini di grandezza) e `column_types` (barre) — provati su dati finti
- [x] Anomalie: contatori nel `Parser` (`anomalies()`, `ParserTest`) + `results/stats/anomalies.csv` scritto da `stats` (`MainTest`); 78.061 tabelle con celle header fuori dalla riga 0 → D14
- [x] Report: compilare `docs/report/DATASET.md` — statistiche richieste, tipi di colonna, frequenza dei valori, anomalie e implicazioni (resta solo la data di download del dataset; hash dei commit compilati)

## F3 — Indicizzazione
- [x] `ColumnIndexer` (un documento per colonna: `id`, `table_id`, `header`, `page`, `values`) + test (`ColumnIndexerTest`, 4 test)
- [x] Comando `index <nome> [n]` (prime `n` tabelle del dataset; tutte se omesso) → riepilogo in `results/index/<nome>.csv` (test in `MainTest`)
- [x] Indicizzare il sottoinsieme 10% (`index p10 55027`): 234.545 colonne, 18 s, 88,5 MB (`results/index/p10.csv`)
- [x] Indicizzare il dataset completo (`index full`): 2.342.919 colonne indicizzate su 2.378.526, 206 s, 672 MB (`results/index/full.csv`); n. termini → `index-stats`
- [x] Report: aggiornare `CHALLENGES.md` con le sfide affrontate nella fase; sezione Ambiente in `EXPERIMENTS.md` (C2; Ambiente compilata)

## F4 — Ricerca
- [x] `MergeListSearcher` (`it.mergelist.search`): valori della query letti dall'indice per id colonna, seekExact + PostingsEnum + set2count, esclusione della tabella, ordinamento deterministico, contatori di costo (`MergeListSearcherTest`, 6 test con l'esempio delle slide; provato sull'indice completo)
- [x] `BruteForceSearcher` (oracolo): carica in memoria le colonne di un indice (p10: 234.545 colonne in ~2 s) e calcola l'overlap con tutte; test: esempio delle slide + MergeList == brute force su 300 query casuali (`BruteForceSearcherTest`)
- [x] `LuceneBooleanSearcher` (BooleanQuery SHOULD di ConstantScoreQuery, MUST_NOT su table_id, maxClauseCount alzato): stessi risultati di MergeList (`LuceneBooleanSearcherTest`: slide, 300 query casuali, query da 3.000 valori)
- [x] Comando `search <nome> <tableId> <colonna> [k]`: top-k con overlap, pagina, header, tempo e costi; errore chiaro se indice o colonna non esistono (`MainTest`; provato sull'indice completo)
- [x] Report: aggiornare `CHALLENGES.md` con le sfide affrontate nella fase (C1: MergeList vs pruning di Lucene)

## F5 — Correttezza (E1, E2)
- [x] Costruire il dataset giocattolo in `data/toy/` (stesso formato JSONL) (~12 tabelle) con risultati attesi calcolati a mano
- [x] Test E1: top-k attesi, overlap 0, pareggi, duplicati nella query, normalizzazione, valori nulli, k > candidati, esclusione tabella della query
- [x] Test E1: MergeList == BruteForce == BooleanQuery sul giocattolo
- [x] E2: comando `bench e2`, MergeList vs brute force su 200 query casuali del 10% (seme 42) → 200/200 identiche (`results/e2/`)
- [x] Report: schede E1 ed E2 in `docs/report/EXPERIMENTS.md` (E1: test `ToyE1Test`, descrizione del toy in `data/toy/README.md`, report in `results/e1/ToyE1Test.txt`)

## F6 — Efficienza e scalabilità (E3, E4)
- [x] Campionamento query per fasce di cardinalità 1–10, 11–50, 51–200, >200 (50 per fascia, seme 42); le query sono in `results/e3/measures.csv`
- [x] Harness `bench e3`: un metodo alla volta, una passata di riscaldamento, latenze (media, p50, p95), posting letti, candidati
- [x] E3: MergeList vs BooleanQuery sull'indice completo e su `p10`; brute force solo su `p10` → `results/e3/` (due giri, misure stabili)
- [x] Correzione emersa da E3: esclusione della tabella in MergeList letta dalla posting list di `table_id` (prima ~44 ms fissi a query); E2 rigenerato
- [x] E4: indici `p25` e `p50` costruiti; `bench e4` con le stesse 200 query su 10/25/50/100% → `results/e4/` (due giri, misure stabili)
- [x] Grafici E3: `results/e3/latency_vs_query_size.png`, `results/e3/mergelist_latency_vs_postings.png`
- [x] Grafici E4: `results/e4/e4_indexing.png`, `results/e4/e4_latency.png`
- [x] Report: schede E3 ed E4 in `EXPERIMENTS.md`; `CHALLENGES.md` (C1 aggiornata con i dati di E3)

## F7 — Efficacia (E5a manuale, E5b automatica)
- [x] Scrivere i criteri di rilevanza **prima** di guardare i risultati (scheda E5a: rilevanza, scelta delle query, categorie di falso positivo N/G/E/D/A)
- [x] Scegliere 30 colonne query: 20 testuali + 10 numeriche/date, ≥ 5 valori, ≥ 1 risultato, una per tabella, seme 42 (`E5aEffectiveness.prepare`)
- [x] Generare i top-10 e il foglio di giudizio (`eval e5a-prepare` → `results/e5a/judgments.csv`, 300 righe; istruzioni in `results/e5a/README.md`)
- [x] E5a: giudizio dei 3 membri, decisione a maggioranza (`results/e5a/judgments.csv`, 300 righe)
- [x] E5a: comando `eval e5a` → P@5, P@10, MAP in `results/e5a/` (P@10 0,263)
- [ ] E5a: compilare `categoria_fp` per i 221 falsi positivi e rilanciare `eval e5a` (distribuzione delle categorie)
- [x] E5b: fissare la regola prima di vedere i risultati (Jaccard sui token degli header ≥ 0.5; token, header mancanti e scelta delle query nella scheda E5b)
- [x] E5b: campione ampio (500 query, seme 42) → P@5, P@10, MAP in `results/e5b/` (`eval e5b`, classe `E5bHeaderSimilarity`, `E5bHeaderSimilarityTest`)
- [x] Confronto E5a vs E5b: concordanza sui 300 risultati giudicati → `results/e5b/agreement.csv` (accordo 56,7%, kappa 0,072)
- [x] Report: schede E5a ed E5b in `EXPERIMENTS.md`; `CHALLENGES.md` aggiornato (C3)

## F8 — Demo
- [x] Comando `demo [nome]` (classe `Demo`, `DemoTest`): menu di query preparate + id libero; top-10 con overlap, pagina, header, valori in comune; tempi MergeList vs Lucene; riscaldamento all'avvio
- [x] Preparare 5 query d'esempio (`Demo.QUERIES`, provate sull'indice completo): treni (#1 E5a: join buono + `bavaria` ambiguo), scherma (#18: persone specifiche), partiti malesi (#3: template + 642K posting con 9 valori), anni All-Star (#30: numeri), `Table_of_bases` (256 valori, ~1M posting: efficienza)
- [ ] Prova completa della demo su indice completo

## F9 — Presentazione e consegna
- [ ] Revisione finale di `docs/report/` (nessun `_da compilare_` rimasto, sintesi dei risultati compilata) — hash dei commit compilati; restano data di download (DATASET) e categorie dei falsi positivi (E5a)
- [x] Slide: problema e MergeList (con esempio della teoria) — `docs/presentazione/MergeList_JoinableTableSearch.pptx` (`2dda162`)
- [x] Slide: caratteristiche del dataset con grafici (da `report/DATASET.md`) — `docs/presentazione/MergeList_JoinableTableSearch.pptx` (`2dda162`)
- [x] Slide: sfide tecniche e metodologiche (da `report/CHALLENGES.md`) — `docs/presentazione/MergeList_JoinableTableSearch.pptx` (`2dda162`)
- [x] Slide: esperimenti E1–E5b, ognuno con obiettivo, metriche, risultati (da `report/EXPERIMENTS.md`) — `docs/presentazione/MergeList_JoinableTableSearch.pptx` (`2dda162`)
- [ ] Slide: limiti dell'overlap e sviluppi futuri (JOSIE, DesJoin) — limiti nella slide 19 (conclusioni); sviluppi futuri (JOSIE, DesJoin) non ancora in slide
- [ ] Prova della presentazione cronometrata (~20')
- [ ] Inviare la relazione tramite il modulo entro le 18:00 del 13/12/2026
