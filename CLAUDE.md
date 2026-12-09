# CLAUDE.md — Regole del progetto

Progetto: **Joinable Table Search con MergeList** (Homework 5, Ingegneria dei Dati, Roma Tre).
Implementazione in Java + Apache Lucene, valutata sul dataset "tables" del progetto Mentor.

## Metodo: Spec Driven Development

I documenti in `docs/` guidano il lavoro. **Leggerli prima di iniziare qualsiasi task.**

| File | Ruolo | Quando si modifica |
|---|---|---|
| `docs/SPEC.md` | COSA costruire e perché (requisiti, vincoli, esperimenti) | solo con l'ok esplicito dell'utente |
| `docs/PLAN.md` | COME costruirlo (architettura, schema indice, fasi, decisioni) | quando cambia una scelta tecnica: prima il PLAN, poi il codice |
| `docs/TASKS.md` | stato del lavoro (checkbox) | a ogni task completato o scoperto |

Regole:
- Lavorare un task di `docs/TASKS.md` alla volta, nell'ordine delle fasi salvo diversa indicazione.
- Spuntare un task solo quando è **verificato** (test verdi o output prodotto e controllato).
- Se un requisito è ambiguo o in conflitto con la SPEC, chiedere invece di inventare.
- Nuove decisioni tecniche → tabella "Decisioni" in `docs/PLAN.md`.

### Documenti di resoconto (`docs/report/`)

Registrano **cosa è successo davvero** e sono la base di relazione e slide (struttura richiesta dalla traccia).

| File | Contenuto | Quando si aggiorna |
|---|---|---|
| `docs/report/DATASET.md` | statistiche e grafici del dataset, anomalie, implicazioni | a fine F2 e quando emergono nuove anomalie |
| `docs/report/CHALLENGES.md` | sfide tecniche e metodologiche: problema → soluzione → evidenza | quando si affronta una sfida; revisione a fine di ogni fase |
| `docs/report/EXPERIMENTS.md` | per ogni esperimento: obiettivo, ipotesi, parametri, metriche, comando, commit, risultati, interpretazione | **alla fine di ogni esperimento** |
| `docs/report/DECISIONS.md` | decisioni prese durante il lavoro (da D10 in poi) | quando si prende una decisione non prevista dal PLAN |

Regole:
- Ogni numero scritto in questi file riporta il file di origine in `results/` (e per gli esperimenti comando e commit).
- Mai inventare o stimare risultati: se un dato non c'è ancora, resta `_da compilare_`.
- Le definizioni delle metriche stanno solo in `EXPERIMENTS.md` e lì vanno modificate.

## Regole sull'algoritmo (non negoziabili)

- **MergeList** = per ogni valore della query si legge l'**intera** posting list e si incrementa `set2count`;
  poi si ordina e si prendono i top-k. Niente pruning/early termination nella versione principale.
- La misura è l'**overlap** `|Q ∩ X|` tra insiemi di valori distinti, non Jaccard.
- La **stessa** normalizzazione (`Normalizer`) si applica sia in indicizzazione sia in query.
- Ordinamento deterministico a parità di overlap (docId crescente).
- Se la query è una colonna del dataset, la sua tabella è esclusa dai risultati.
- Il `BruteForceSearcher` è l'oracolo: ogni modifica a MergeList deve continuare a coincidere con esso.

## Stack e convenzioni

- Java 21, Gradle (`./gradlew`), Apache Lucene 10.x, Jackson, picocli (CLI), JUnit 5, XChart per i grafici. **Tutto in Java** (niente Python).
- Pacchetto base: `it.uniroma3.idd.joinsearch` (sottopacchetti come in PLAN.md §2).
- Codice e identificatori in **inglese**; documentazione (`docs/`, README, slide) in **italiano**.
- Il dataset si legge **in streaming**: mai caricare l'intero file in memoria.
- Niente percorsi assoluti nel codice: percorsi da argomenti CLI o da configurazione.
- Ogni numero che finisce nella presentazione deve essere prodotto da codice del repo e salvato in `results/`.
- Esperimenti con semi casuali fissati e dichiarati nell'output.

## Comandi (da aggiornare quando esistono davvero)

```bash
./gradlew build                     # compila ed esegue i test
./gradlew test                      # solo test (E1 correttezza)
./gradlew run --args="sample --input data/tables.jsonl --output data/sample"   # 10/25/50%
./gradlew run --args="index  --input data/tables.jsonl --output index/full"
./gradlew run --args="search --index index/full --table <id> --column <n> --k 10"
./gradlew run --args="stats  --input data/tables.jsonl --output results/stats"
./gradlew run --args="bench  --index index/full --queries results/queries.csv --output results/e3"   # E2–E4
./gradlew run --args="eval   --index index/full --output results/e5b"   # E5a/E5b
./gradlew run --args="demo   --index index/full"
```

## File e cartelle

- `teoria/`: materiale del corso (sola lettura).
- `data/`: dataset (non versionato), tranne `data/toy/` (dataset giocattolo, versionato).
- `index/`: indici Lucene (non versionati).
- `results/`: output di statistiche ed esperimenti (CSV) e grafici (`results/figures/`).

## Git

- Messaggi di commit brevi, in inglese, con riferimento alla fase (es. `F4: MergeListSearcher`).
- Non committare dataset, indici, `build/`, ambienti virtuali.
- Commit solo su richiesta dell'utente.
