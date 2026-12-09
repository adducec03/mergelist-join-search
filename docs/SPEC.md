# SPEC — Joinable Table Search con MergeList

> **COSA** costruiamo e **PERCHÉ**.
> Si modifica solo con l'accordo del gruppo; ogni modifica va riflessa in PLAN.md e TASKS.md.

## 1. Contesto

Homework 5 del corso di **Ingegneria dei Dati** (prof. Paolo Merialdo, Roma Tre), svolto da un gruppo di **3 persone**.
Teoria di riferimento in `teoria/` (`id-02`: indice invertito, normalizzazione, metriche; `id-04`: joinable table
search, overlap, MergeList). Traccia: `teoria/id-homework-5(1).pdf`.

**Scadenza:** relazione entro le **18:00 del 13 dicembre 2026** tramite il modulo indicato nella traccia.

## 2. Problema

Data una **colonna query** Q di una tabella del data lake, trovare le **k colonne** di altre tabelle con cui Q ha
il maggior numero di valori in comune, per arricchire la tabella di partenza con nuovi attributi (join search).

Come nella teoria, è una **ricerca top-k per overlap tra insiemi**:
- ogni colonna è l'insieme dei suoi valori distinti normalizzati;
- misura: **overlap** `|Q ∩ X|` (non Jaccard);
- si restituiscono al più k colonne con overlap > 0, tali che nessuna colonna esclusa abbia overlap maggiore
  dell'ultima inclusa.

## 3. Algoritmo: MergeList

- **Indice**: indice invertito `valore → posting list delle colonne che lo contengono`.
- **Query**: per ogni valore di Q, se è nel dizionario si legge **l'intera** posting list e si incrementa il contatore
  della colonna in una hash map `set2count`; poi si ordina per contatore e si restituiscono i top-k.
- Costo atteso proporzionale alla somma delle lunghezze delle posting list dei valori della query.

## 4. Decisioni prese

| Tema | Decisione |
|---|---|
| Linguaggio | **Java + Apache Lucene** (tutto in Java, compresi statistiche ed esperimenti) |
| Forma della query | **Solo colonna del dataset** (tabella + indice colonna); la tabella della query è esclusa dai risultati |
| Normalizzazione | **Media**: trim, minuscolo, spazi collassati, scarto dei valori nulli (`""`, `-`, `n/a`, …); accenti mantenuti. Identica per indice e query |
| Valori frequenti / join casuali | **Si indicizza tutto** (MergeList puro); numeri piccoli, anni, sì/no vengono misurati e discussi come falsi positivi |
| k | **k = 10** di default, configurabile |
| Scala | **Dataset completo** (~550K tabelle) + **sottoinsiemi 10/25/50/100%** per la scalabilità |
| Baseline | **Brute force** (oracolo di correttezza, su un **sottoinsieme** del dataset) e **BooleanQuery Lucene** (confronto di efficienza) |
| Efficacia | **Entrambe**: giudizio manuale + metrica automatica, confrontate tra loro |
| Demo | **CLI interattiva** |
| Macchina | **Questo Mac**: indice completo costruito qui e usato per la demo |

## 5. Dataset "tables" (progetto Mentor)

~550K tabelle Wikipedia (dump DBpedia 2016-10), file `tables.tar.gz` su https://gitlab.com/Rm3UofA/Mentor/Datasets
(Git LFS). JSON Lines, una tabella per riga, con `cells[]` (`cleanedText`, `isHeader`, `Coordinates`),
`maxDimensions`, `headersCleaned`, `referenceContext` (pagina Wikipedia), `keyColumn`.
Le colonne si ricostruiscono dalle celle; le celle header danno l'intestazione della colonna.

## 6. Requisiti funzionali

| ID | Requisito |
|----|-----------|
| RF1 | Leggere il dataset in streaming e ricostruire ogni tabella come insieme di colonne (header + valori) |
| RF2 | Normalizzare i valori come da §4, con la stessa funzione in indicizzazione e in query |
| RF3 | Indicizzare con Lucene: un documento per colonna, ogni valore distinto come termine non tokenizzato |
| RF4 | Implementare MergeList esplicitamente leggendo le posting list dell'indice Lucene |
| RF5 | Query = (id tabella, indice colonna); risultato = top-k colonne con overlap, tabella, header, pagina Wikipedia |
| RF6 | Ordinamento deterministico a parità di overlap |
| RF7 | Baseline brute force (su sottoinsieme) e BooleanQuery Lucene |
| RF8 | Calcolare ed esportare le statistiche del dataset (§7.1) e produrne i grafici |
| RF9 | Eseguire gli esperimenti (§7.2) salvando i risultati su file |
| RF10 | Demo: CLI interattiva che, data tabella + colonna (e k), mostra i top-k e il tempo di risposta |

## 7. Valutazione

### 7.1 Statistiche del dataset
- **Richieste dalla traccia:** numero di tabelle; media righe; media colonne; media valori nulli per tabella;
  distribuzione n. righe; distribuzione n. colonne; distribuzione valori distinti per colonna.
- **Extra scelte dal gruppo:**
  - **frequenza dei valori**: distribuzione delle lunghezze delle posting list e valori più frequenti (spiega il costo di MergeList);
  - **tipi di colonna**: quota di colonne numeriche / testuali / date.
- Presentate con grafici.

### 7.2 Esperimenti

| Esp. | Obiettivo | Metriche |
|---|---|---|
| E1 Correttezza su dataset giocattolo | MergeList restituisce esattamente i top-k attesi | coincidenza con i risultati calcolati a mano e con il brute force, inclusi i casi limite |
| E2 Correttezza su dati reali | coincidenza con il brute force su un campione di query reali (sul sottoinsieme) | % di query con top-k (overlap) identici |
| E3 Efficienza | costo di indicizzazione e di query | tempo di indicizzazione, dimensione indice, latenza media / p50 / p95, latenza vs dimensione della query e vs posting letti; MergeList vs BooleanQuery vs brute force |
| E4 Scalabilità | crescita dei costi con il data lake | tempi e dimensioni su 10/25/50/100% |
| E5a Efficacia manuale | i top-10 sono join sensati? | ~30 query, top-10 giudicati dai **3 membri a maggioranza**; rilevante = *le due colonne denotano lo stesso tipo di entità e il join aggiunge attributi utili*; P@5, P@10, MAP; categorie di falsi positivi |
| E5b Efficacia automatica | stessa domanda su un campione ampio | rilevante = *header della colonna trovata simile a quello della query* (similarità sui token sopra soglia); P@5, P@10, MAP; accordo con il giudizio manuale sulle query di E5a |

## 8. Deliverable

1. Codice nel repository.
2. Presentazione di ~20 minuti: caratteristiche del dataset, sfide tecniche e metodologiche, valutazione
   sperimentale con obiettivi e metriche di ogni esperimento.
3. Demo live (CLI).
4. Relazione consegnata entro il 13/12/2026 ore 18:00.

## 9. Fuori scopo

- Query da lista di valori o da tabella esterna.
- Varianti ottimizzate di MergeList, JOSIE, join semantici con LLM (DesJoin): solo come discussione/sviluppi futuri.
- Filtri sui valori frequenti, matching fuzzy, join multi-attributo, interfaccia web.
