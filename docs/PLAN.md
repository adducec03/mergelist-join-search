# PLAN — Come costruiamo il sistema

> **COME** realizziamo quanto descritto in SPEC.md: architettura, scelte tecniche, fasi.
> Se una scelta cambia, si aggiorna qui (sezione "Decisioni") prima di cambiare il codice.

## 1. Stack tecnologico

| Ambito | Scelta |
|---|---|
| Linguaggio | **Java 17** (tutto il progetto, nessun Python: D5) |
| Build | **Maven**, modulo in `mergelist/` (`pom.xml`): surefire (test), shade (jar unico eseguibile `target/mergelist.jar`) |
| Indicizzazione | **Apache Lucene 9.12.1** (`lucene-core`, `lucene-analysis-common`) |
| Parsing JSON | **Jackson** (`jackson-databind`), lettura riga per riga |
| Riga di comando | `Main` con uno `switch` sul primo argomento (nessuna libreria) |
| Grafici | **XChart**, export PNG in `results/figures/` |
| Test | **JUnit 5** |

## 2. Architettura

```
tables.json  ─► TableReader ─► Table/Column ─► Normalizer ─► ColumnIndexer ─► indice Lucene (index/)
 (streaming)                                                                       │
                                                                                   ▼
query (table_id, col) ─► ColumnLookup (valori della colonna dall'indice) ─► MergeListSearcher ─► top-k
                                                       baseline: BruteForceSearcher, LuceneBooleanSearcher
```

### Pacchetti (`mergelist/src/main/java/it/mergelist/`)

Struttura indicativa: le classi si creano solo quando servono a un task.

| Pacchetto | Contenuto |
|---|---|
| (radice) | `Main` (switch sui comandi di §9), `Config` (percorsi da `config.properties`) |
| `models` | `TableColumn`: una colonna (id `<tableId>:<indice>`, tabella, header, valori distinti, celle, celle vuote) |
| `importer` | `Parser`: una riga del dataset → lista di `TableColumn` (colonne ricostruite da `cells[].Coordinates`); `Normalizer`: unica funzione di normalizzazione (indice **e** query) |
| `index` | `ColumnIndexer`, `IndexFields`, `ColumnLookup` (valori di una colonna dato `table_id` + `col_idx`) |
| `search` | interfaccia `JoinSearcher`; `MergeListSearcher`, `BruteForceSearcher`, `LuceneBooleanSearcher` |
| `stats` | `DatasetStats` (lettura del dataset: tabelle, righe, colonne, nulli, valori distinti, tipi di colonna); `IndexStats` (dall'indice: frequenza dei valori, dizionario); `Charts` (XChart) |
| `eval` | un esperimento per classe: `E2Correctness`, `E3Efficiency`, `E4Scalability`, `E5aEffectiveness`, `E5bHeaderSimilarity`; `Measurements`: ciò che hanno in comune (scelta delle query, misura dei tempi un metodo alla volta, percentili, CSV) |

### Cartelle

```
mergelist/       progetto Maven (pom.xml, src/main/java, src/test/java); target/ NON versionato
data/toy/        dataset giocattolo scritto a mano (versionato)
index/           indici Lucene (default di index.dir, NON versionati)
results/         CSV di statistiche ed esperimenti; grafici in results/figures/ (versionati)
docs/            SPEC, PLAN, TASKS; docs/report/ (resoconto); docs/notes/ (note di sviluppo)
teoria/          materiale del corso
config.example.properties   modello di configurazione (versionato)
config.properties           percorsi della macchina (NON versionato)
```

Il dataset completo (`tables.json`, ~15 GB) **non** sta nel repository: ognuno lo tiene dove vuole e ne indica
il percorso nella configurazione.

### Configurazione

Un file `config.properties` nella radice del repository (non versionato; modello: `config.example.properties`),
letto dalla classe `Config`. Il programma si lancia dalla radice del repository.

| Chiave | Obbligatoria | Default | Uso |
|---|---|---|---|
| `dataset.path` | sì | — | file `tables.json` estratto |
| `index.dir` | no | `index` | cartella degli indici (`full/`, `p10/`, `p25/`, `p50/`) |

Se il file manca o `dataset.path` non è impostato, il programma si ferma con un messaggio che dice cosa fare.
Gli output vanno sempre in `results/` (cartella fissa del repository).

## 3. Ricostruzione delle colonne

- Le celle si raggruppano per indice di colonna da `Coordinates`.
- Celle con `isHeader = true` → header della colonna (concatenate se più righe di header); le altre → valori.
- `headersCleaned` **non** si usa per associare header e colonne: è ordinato lessicograficamente.
- Colonna = **insieme** dei valori normalizzati non nulli (i duplicati contano una volta).
- Colonne senza valori validi: non indicizzate, ma contate nelle statistiche.
- Anomalie (celle fuori da `maxDimensions`, righe JSON non valide) contate e saltate, mai fatali.

## 4. Normalizer (livello medio, SPEC §4)

`trim` → Unicode NFKC → minuscolo → collasso degli spazi. Accenti e punteggiatura mantenuti.
Valori nulli scartati: `""`, `-`, `–`, `—`, `n/a`, `na`, `null`, `none`, `?`.
Il `Parser` restituisce i valori così come sono nel dataset (le statistiche li contano grezzi); la normalizzazione
si applica con `Normalizer.normalizeAll` quando si indicizza una colonna e quando si prepara una query.

## 5. Schema dell'indice Lucene (un documento per colonna)

Scritto da `ColumnIndexer` (pacchetto `index`). Per ogni `TableColumn` i valori vengono normalizzati con
`Normalizer.normalizeAll`; le colonne che restano senza valori non vengono indicizzate (non possono avere overlap).

| Campo | Tipo Lucene | Uso |
|---|---|---|
| `id` | `StringField`, memorizzato | `<tableId>:<indiceColonna>`: identifica la colonna (si può cercare per id) |
| `table_id` | `StringField`, memorizzato | esclusione della tabella della query |
| `header` | `StoredField` | mostrato nei risultati; similarità header (E5b) |
| `page` | `StoredField` | titolo della pagina Wikipedia, mostrato nei risultati |
| `values` | `StringField`, memorizzato, uno per valore distinto | indicizzato: dizionario + posting list di MergeList (solo presenza, niente frequenze); memorizzato: ricostruire la query dall'id della colonna senza rileggere il dataset (D9) |

Un valore più lungo del limite di Lucene per un termine (32.766 byte) viene saltato.

## 6. MergeList (`MergeListSearcher`)

```
set2count = HashMap<Integer, Integer>            // docId globale = docBase + docId del segmento
per ogni valore distinto v di Q:
    per ogni segmento (LeafReaderContext):
        termsEnum = leaf.terms("values").iterator()
        se termsEnum.seekExact(v):                 // lookup nel dizionario
            postings = termsEnum.postings(null, PostingsEnum.NONE)
            per ogni doc della posting list (saltando i cancellati, liveDocs):
                set2count[docBase + doc] += 1      // lettura COMPLETA della posting list
escludi i doc con table_id = tabella della query   // trovati con una TermQuery su table_id
ordina i candidati per (overlap desc, docId asc) e prendi i primi k
```

La query si indica con l'id della colonna (`<tableId>:<indice>`): i suoi valori si rileggono dai campi memorizzati
del documento, quindi non serve rileggere il dataset.

Restituisce anche i contatori di costo: posting letti, valori trovati nel dizionario, candidati.
Nessun pruning né early termination (è la definizione di MergeList).

## 7. Baseline

- **`BruteForceSearcher`**: carica in memoria tutte le colonne di un indice (si usa su `p10`) leggendo i valori
  memorizzati, e per ogni query calcola `|Q ∩ X|` per ogni colonna. Stessa esclusione della tabella e stesso
  ordinamento di MergeList, stesso tipo di risultato (`MergeListSearcher.Result`): il confronto è un `equals`.
  Oracolo per E1/E2 e baseline lenta per E3 (solo su `p10`).
- **`LuceneBooleanSearcher`**: `BooleanQuery` con una clausola `SHOULD` `ConstantScoreQuery(TermQuery)` per valore
  ⇒ score = overlap; `MUST_NOT` su `table_id`; `IndexSearcher.setMaxClauseCount` alzato per le query lunghe.
  Lucene ordina per score e, a parità, per docId: stesso ordine di MergeList, stesso tipo di risultato.
  Nota per E3: per i top-k Lucene usa tecniche di *pruning* (salta i documenti che non possono entrare nei primi k),
  mentre MergeList legge sempre tutte le posting list: ci si aspetta che sia più veloce.

## 8. Esperimenti

| Esp. | Dati | Procedura e output |
|---|---|---|
| E1 | `data/toy/` (~12 tabelle JSONL scritte a mano) | test JUnit: top-k attesi calcolati a mano; casi limite: overlap 0, pareggi, duplicati, maiuscole/spazi, nulli, k > candidati, esclusione della tabella; MergeList == BruteForce == BooleanQuery |
| E2 | sottoinsieme 10%, 200 query casuali (seme 42) | overlap del top-10 MergeList vs brute force → `results/e2/` |
| E3 | indice completo e `p10`; query per fasce di cardinalità 1–10, 11–50, 51–200, >200 (50 per fascia, seme 42) | un metodo alla volta: una passata di riscaldamento su tutte le query, poi una passata misurata; latenza (media, p50, p95), posting letti, candidati; MergeList vs BooleanQuery (brute force solo su `p10`); indici su disco interno → `results/e3/` |
| E4 | `p10`, `p25`, `p50`, `full` (prime N tabelle del file) | tempo di indicizzazione e dimensione (da `results/index/`), valori distinti nel dizionario; latenza di MergeList e Lucene sulle stesse 200 query (50 per fascia, estratte da `p10`, seme 42), stesso protocollo di E3 → `results/e4/` |
| E5a | 30 colonne query scelte a mano (entità + alcune numeriche) | `results/e5a/judgments.csv`, 3 giudici, decisione a maggioranza (rilevante = stessa entità e join utile); P@5, P@10, MAP; categorie di falsi positivi |
| E5b | 500 query casuali (seme 42) | rilevante se Jaccard sui token degli header ≥ 0.5 (soglia fissata prima di vedere i risultati); P@5, P@10, MAP; concordanza con E5a sulle 30 query comuni → `results/e5b/` |

## 9. Comandi

`java -jar mergelist/target/mergelist.jar <comando> [argomenti]`. Elenco previsto: ogni comando si aggiunge allo
`switch` di `Main` quando viene implementato.

| Comando | Funzione | Stato |
|---|---|---|
| `check` | mostra i percorsi di `config.properties` e controlla che il dataset esista | fatto |
| `index <nome> [n]` | indicizza le prime `n` tabelle (tutte se omesso) in `<index.dir>/<nome>`; es. `index full`, `index p10 55027`; riepilogo in `results/index/<nome>.csv` | fatto |
| `stats [n]` | statistiche delle prime `n` tabelle (tutte se omesso) e anomalie (`anomalies.csv`) → `results/stats/` + grafici | fatto |
| `index-stats [nome]` | frequenza dei valori letta dall'indice (default `full`; classe `stats.IndexStats`) → `results/stats/values_summary.csv`, `posting_length_distribution.csv`, `top_values.csv` + `results/figures/posting_length_hist.png` | fatto |
| `search <nome> <tableId> <colonna> [k]` | top-k con MergeList (k = 10 di default): overlap, pagina, header, tempo, costi | fatto |
| `bench <e2\|e3\|e4>` | esperimenti di correttezza ed efficienza → `results/<esp>/` (codice in `eval`, una classe per esperimento) | e2, e3, e4 fatti |
| `eval <e5a-prepare\|e5a\|e5b>` | efficacia: `e5a-prepare` sceglie le query e scrive il foglio dei giudizi, `e5a` calcola le metriche dal foglio compilato (classe `eval.E5aEffectiveness`) → `results/e5a/`; `e5b` rilevanza = header simili (classe `eval.E5bHeaderSimilarity`) → `results/e5b/`, concordanza calcolata da `e5a` | fatto |
| `demo [nome]` | demo live (classe `Demo`, indice `full` di default): menu di 5 query preparate (una per messaggio della presentazione) o id libero → query, top-10 con overlap, pagina, header e valori in comune; tempo e posting di MergeList, tempo di Lucene e controllo "stessi risultati"; riscaldamento all'avvio | F8 |

I sottoinsiemi per E2 ed E4 non sono file separati: sono indici costruiti sulle prime `n` tabelle (`index p10 55027`).

## 10. Fasi e calendario (9/12 → consegna 13/12 ore 18:00)

| Fase | Obiettivo |
|---|---|
| F0 | Setup: progetto Maven, dipendenze, configurazione, dataset scaricato, `.gitignore` |
| F1 | `TableReader`, `Normalizer`, modello, test unitari |
| F2 | Statistiche del dataset e grafici |
| F3 | Indicizzazione (sottoinsieme, poi completo) |
| F4 | MergeList + baseline + comando `search` |
| F5 | Correttezza: E1, E2 |
| F6 | Efficienza e scalabilità: E3, E4 |
| F7 | Efficacia: E5a, E5b |
| F8 | Demo |
| F9 | Presentazione e consegna |

| Giorno | Fasi |
|---|---|
| 9/12 | F0, F1 |
| 10/12 | F3 (indice completo in background), F4, F2 in parallelo |
| 11/12 | F5, F6 |
| 12/12 | F7 (giudizi dei 3 membri), F8 |
| 13/12 | F9: slide, prova cronometrata con demo, consegna entro le 18:00 |

**Percorso critico:** F0 → F1 → F3 → F4 → F5 → F8.
**Divisione possibile tra i 3 membri:** (A) reader, indice, MergeList; (B) statistiche e grafici;
(C) dataset giocattolo, test ed esperimenti di efficacia.

## 11. Decisioni

| # | Decisione | Alternativa scartata | Motivo |
|---|---|---|---|
| D1 | Un documento Lucene per colonna | un documento per tabella | l'overlap è tra colonne; la tabella si ricava da `table_id` |
| D2 | MergeList esplicito su `PostingsEnum` | solo `BooleanQuery` | la traccia chiede di implementare l'algoritmo; la `BooleanQuery` resta come baseline |
| D3 | Valori come termini interi non tokenizzati | analyzer full-text | un valore di cella è un elemento dell'insieme, non un testo |
| D4 | Overlap come misura | Jaccard | Jaccard penalizza le colonne grandi che contengono la query |
| D5 | Tutto in Java, grafici con XChart | Python per i grafici | scelta del gruppo (SPEC §4) |
| D6 | Query solo come colonna del dataset | lista di valori / CSV esterno | scelta del gruppo (SPEC §4) |
| D7 | Si indicizzano tutti i valori | filtri su colonne numeriche | MergeList puro; i falsi positivi si studiano in E5 |
| D8 | `Main` con `switch` sul primo argomento | libreria CLI (picocli) | pochi comandi con pochi argomenti: più semplice da scrivere e spiegare |
| D9 | Valori della colonna anche come stored field | rileggere il dataset per costruire la query | query istantanea in demo ed esperimenti |
| D10 | Percorsi in `config.properties` locale (non versionato) | dataset dentro il repository; configurazione a più livelli | il dataset pesa ~15 GB e ognuno lo tiene in un posto diverso; un file basta |
| D11 | Frequenza dei valori calcolata dall'indice (`docFreq` dei termini) | contarla leggendo il dataset | contare milioni di valori distinti in memoria è costoso; Lucene li ha già contati |
| D12 | Maven, Java 17, Lucene 9.12.1 (come nel `pom.xml`) | Gradle, Java 21, Lucene 10.x | scelta del gruppo all'inizializzazione del progetto |

## 12. Rischi

| Rischio | Mitigazione |
|---|---|
| Dataset grande (memoria/disco) | streaming, `RAMBufferSizeMB` configurato, commit periodici, prove prima su un sottoinsieme |
| Valori molto frequenti (anni, numeri piccoli, "yes") con posting list enormi | misurati nelle statistiche; discussi come falsi positivi in E5; nessun filtro (D7) |
| Tabelle malformate: ~5% con celle unite o mancanti, outlier fino a 28.999 colonne (vedi `docs/notes/dataset-exploration.md`) | il reader tollera e conta le anomalie (`results/stats/anomalies.csv`); celle mancanti non ricostruite e outlier non filtrati (D13), header fuori dalla riga 0 scartati (D14) |
| Nessun ground truth per l'efficacia | criteri di rilevanza e soglie scritti prima di guardare i risultati |

