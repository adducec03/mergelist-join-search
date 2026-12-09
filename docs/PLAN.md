# PLAN — Come costruiamo il sistema

> **COME** realizziamo quanto descritto in SPEC.md: architettura, scelte tecniche, fasi.
> Se una scelta cambia, si aggiorna qui (sezione "Decisioni") prima di cambiare il codice.

## 1. Stack tecnologico

| Ambito | Scelta |
|---|---|
| Linguaggio | **Java 21** (tutto il progetto, nessun Python: D5) |
| Build | **Gradle 8** con wrapper `./gradlew`, plugin `application` |
| Indicizzazione | **Apache Lucene 10.x** (`lucene-core`; `lucene-queries` se serve) |
| Parsing JSON | **Jackson** (`jackson-databind`), lettura riga per riga |
| CLI | **picocli** (sottocomandi) |
| Grafici | **XChart**, export PNG in `results/figures/` |
| Test | **JUnit 5** |

## 2. Architettura

```
tables.jsonl ─► TableReader ─► Table/Column ─► Normalizer ─► ColumnIndexer ─► indice Lucene (index/)
 (streaming)                                                                       │
                                                                                   ▼
query (table_id, col) ─► ColumnLookup (valori della colonna dall'indice) ─► MergeListSearcher ─► top-k
                                                       baseline: BruteForceSearcher, LuceneBooleanSearcher
```

### Pacchetti (`src/main/java/it/uniroma3/idd/joinsearch/`)

| Pacchetto | Contenuto |
|---|---|
| `model` | `Table`, `Column` (id tabella, indice, header, insieme dei valori distinti normalizzati), `SearchResult`, `SearchStats` |
| `io` | `TableReader`: legge il JSONL in streaming e ricostruisce le colonne da `cells[].Coordinates` |
| `normalize` | `Normalizer`: unica funzione di normalizzazione (indice **e** query) |
| `index` | `ColumnIndexer`, `IndexFields`, `ColumnLookup` (valori di una colonna dato `table_id` + `col_idx`) |
| `search` | interfaccia `JoinSearcher`; `MergeListSearcher`, `BruteForceSearcher`, `LuceneBooleanSearcher` |
| `stats` | `DatasetStats` (incluse frequenza valori e tipi di colonna) → CSV; `Charts` (XChart) |
| `eval` | harness E2–E5b, campionamento query, metriche (P@k, MAP, concordanza) |
| `cli` | `Main` picocli con i sottocomandi di §9 |

### Cartelle

```
data/            dataset scaricato ed estratto (NON versionato)
data/toy/        dataset giocattolo scritto a mano (versionato)
data/sample/     sottoinsiemi 10/25/50% (NON versionati)
index/           indici Lucene (NON versionati)
results/         CSV di statistiche ed esperimenti; grafici in results/figures/
docs/            SPEC, PLAN, TASKS; docs/report/ con i documenti di resoconto
teoria/          materiale del corso
```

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
Versione e configurazione del normalizer sono scritte nei *commit user data* dell'indice e verificate
all'apertura: se non coincidono con quelle in uso, errore (stessa normalizzazione per documenti e query).

## 5. Schema dell'indice Lucene (un documento per colonna)

| Campo | Tipo Lucene | Uso |
|---|---|---|
| `table_id` | `StringField`, stored | identifica la tabella; esclusione della tabella query |
| `col_idx` | `StoredField` | indice della colonna |
| `header` | `StoredField` | mostrato nei risultati; similarità header (E5b) |
| `context` | `StoredField` | `referenceContext` (pagina Wikipedia) |
| `n_values` | `StoredField` | cardinalità dell'insieme |
| `values` | `StringField` non stored, multivalore, `IndexOptions.DOCS` | un termine per valore distinto: dizionario + posting list di MergeList |
| `values_stored` | `StoredField` (valori uniti da separatore) | ricostruire la query da (`table_id`, `col_idx`) senza rileggere il JSONL (D9) |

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
escludi i doc con table_id = tabella della query
top-k con min-heap su (overlap desc, docId asc)
```

Restituisce anche i contatori di costo: posting letti, valori trovati nel dizionario, candidati.
Nessun pruning né early termination (è la definizione di MergeList).

## 7. Baseline

- **`BruteForceSearcher`**: colonne del sottoinsieme 10% in memoria (`List<Set<String>>`), overlap esatto
  calcolato per tutte. Oracolo per E1/E2 e baseline lenta per E3 (solo sul 10%).
- **`LuceneBooleanSearcher`**: `BooleanQuery` con una clausola `SHOULD` `ConstantScoreQuery(TermQuery)` per valore
  ⇒ score = overlap; `MUST_NOT` su `table_id`; `IndexSearcher.setMaxClauseCount` alzato per le query lunghe.

## 8. Esperimenti

| Esp. | Dati | Procedura e output |
|---|---|---|
| E1 | `data/toy/` (~12 tabelle JSONL scritte a mano) | test JUnit: top-k attesi calcolati a mano; casi limite: overlap 0, pareggi, duplicati, maiuscole/spazi, nulli, k > candidati, esclusione della tabella; MergeList == BruteForce == BooleanQuery |
| E2 | sottoinsieme 10%, 200 query casuali (seme 42) | overlap del top-10 MergeList vs brute force → `results/e2/` |
| E3 | indice completo; query per fasce di cardinalità 1–10, 11–50, 51–200, >200 (50 per fascia) | 5 run di warm-up, poi latenza (media, p50, p95), posting letti, candidati; MergeList vs BooleanQuery (brute force solo sul 10%) → `results/e3/` |
| E4 | 10/25/50/100% (prime N tabelle del file) | tempo di indicizzazione, dimensione indice, n. termini, latenza media sulle stesse query → `results/e4/` |
| E5a | 30 colonne query scelte a mano (entità + alcune numeriche) | `results/e5a/judgments.csv`, 3 giudici, decisione a maggioranza (rilevante = stessa entità e join utile); P@5, P@10, MAP; categorie di falsi positivi |
| E5b | 500 query casuali (seme 42) | rilevante se Jaccard sui token degli header ≥ 0.5 (soglia fissata prima di vedere i risultati); P@5, P@10, MAP; concordanza con E5a sulle 30 query comuni → `results/e5b/` |

## 9. CLI (picocli)

| Comando | Funzione |
|---|---|
| `index` | costruisce un indice da un JSONL (input, output, limite opzionale) |
| `sample` | estrae i sottoinsiemi 10/25/50% (prime N tabelle) |
| `stats` | statistiche del dataset → `results/stats/` + grafici |
| `search` | `--table --column --k` → top-k |
| `bench` | esperimenti E2, E3, E4 |
| `eval` | esperimenti E5a (calcolo metriche dai giudizi) ed E5b |
| `demo` | loop interattivo: tabella + colonna (k = 10) → top-k con overlap, header, pagina, tempo in ms |

## 10. Fasi e calendario (9/12 → consegna 13/12 ore 18:00)

| Fase | Obiettivo |
|---|---|
| F0 | Setup: progetto Gradle, dipendenze, dataset scaricato, `.gitignore` |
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
| D8 | picocli per la CLI | parsing manuale degli argomenti | sottocomandi e help senza codice ad hoc |
| D9 | Valori della colonna anche come stored field | rileggere il JSONL per costruire la query | query istantanea in demo ed esperimenti |

## 12. Rischi

| Rischio | Mitigazione |
|---|---|
| Dataset grande (memoria/disco) | streaming, `RAMBufferSizeMB` configurato, commit periodici, prove prima su un sottoinsieme |
| Valori molto frequenti (anni, numeri piccoli, "yes") con posting list enormi | misurati nelle statistiche; discussi come falsi positivi in E5; nessun filtro (D7) |
| Tabelle malformate (celle mancanti, colspan) | il reader tollera e conta le anomalie |
| Nessun ground truth per l'efficacia | criteri di rilevanza e soglie scritti prima di guardare i risultati |

