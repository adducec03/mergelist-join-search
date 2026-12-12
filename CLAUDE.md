# CLAUDE.md — Regole del progetto

> Progetto: **Joinable Table Search con MergeList** (Homework 5, Ingegneria dei Dati, Roma Tre).
> Implementazione in Java + Apache Lucene, valutata sul dataset "tables" del progetto Mentor.

## Documenti per lo sviluppo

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

- Java 17, **Maven** (progetto in `mergelist/`, `mergelist/pom.xml`), Apache Lucene 9.12.1, Jackson, JUnit 5, XChart per i grafici. **Tutto in Java** (niente Python).
- Versioni di Java e Lucene fissate nel `pom.xml`: non cambiarle senza l'ok del gruppo.
- Pacchetto base: `it.mergelist` (sottopacchetti come in PLAN.md §2).
- **Semplicità prima di tutto**: è un progetto piccolo. Scrivere solo ciò che serve al task corrente, nel modo più
  diretto; niente astrazioni o opzioni "per il futuro". Ogni pezzo deve poter essere spiegato in una frase.
- Codice e identificatori in **inglese**; documentazione (`docs/`, README, slide) in **italiano**.
- Il dataset si legge **in streaming**: mai caricare l'intero file in memoria.
- Niente percorsi assoluti nel codice: i percorsi si leggono da `Config` (file `config.properties`).
- Ogni numero che finisce nella presentazione deve essere prodotto da codice del repo e salvato in `results/`.
- Esperimenti con semi casuali fissati e dichiarati nell'output.

## Configurazione

Il dataset (`tables.json`, ~15 GB) **non** sta nel repository. Ognuno crea il proprio `config.properties`
(non versionato) nella radice del repo:

```bash
cp config.example.properties config.properties   # poi impostare dataset.path (e, se serve, index.dir)
```

## Comandi

Il programma si lancia dalla **radice del repository** (dove sta `config.properties`).
`Main` è uno `switch` sul primo argomento: un comando si aggiunge quando lo si implementa (elenco previsto: PLAN §9).

```bash
mvn -f mergelist/pom.xml package               # compila, esegue i test, crea mergelist/target/mergelist.jar
mvn -f mergelist/pom.xml test                  # solo i test
mvn -f mergelist/pom.xml test -Dtest=ToyE1Test -Dsurefire.reportFormat=plain   # E1 sul dataset giocattolo; poi copiare
                                               # mergelist/target/surefire-reports/it.mergelist.ToyE1Test.txt in results/e1/

java -jar mergelist/target/mergelist.jar           # elenco dei comandi disponibili
java -jar mergelist/target/mergelist.jar check     # mostra i percorsi e controlla che il dataset esista
java -jar mergelist/target/mergelist.jar stats     # statistiche del dataset → results/stats, results/figures (~2 min)
java -Xmx4g -jar mergelist/target/mergelist.jar index p10 55027   # indice del 10% in <index.dir>/p10
java -Xmx4g -jar mergelist/target/mergelist.jar index full        # indice completo in <index.dir>/full
java -jar mergelist/target/mergelist.jar index-stats full   # frequenza dei valori dall'indice → results/stats, results/figures (~3 s)
java -jar mergelist/target/mergelist.jar search full "<tableId>" <colonna> [k]   # top-k con MergeList (tableId tra virgolette)
java -Xmx4g -jar mergelist/target/mergelist.jar bench e2   # E2: MergeList vs brute force su 200 query di p10 → results/e2
java -Xmx4g -jar mergelist/target/mergelist.jar bench e3   # E3: tempi MergeList / Lucene / brute force (~7 min) → results/e3
java -Xmx4g -jar mergelist/target/mergelist.jar index p25 137568   # indici per E4 (anche p50 275136)
java -Xmx4g -jar mergelist/target/mergelist.jar bench e4   # E4: stesse 200 query su p10, p25, p50, full → results/e4
java -jar mergelist/target/mergelist.jar eval e5a-prepare   # E5a: 30 query → results/e5a/judgments.csv (non sovrascrive)
java -jar mergelist/target/mergelist.jar eval e5a           # E5a: metriche dai giudizi compilati + accordo con E5b → results/e5a, results/e5b
java -Xmx4g -jar mergelist/target/mergelist.jar eval e5b    # E5b: 500 query, rilevanza = header simili → results/e5b
# Per misure di tempo affidabili: indici su disco interno (index.dir) e app pesanti chiuse.
```

Scorciatoia: `./mergelist.sh <comando> [argomenti]` equivale a `java -Xmx4g -jar mergelist/target/mergelist.jar ...`
e funziona da qualunque cartella (es. `./mergelist.sh demo`, `./mergelist.sh bench e3`). Su Windows (cmd):
`mergelist.cmd <comando> [argomenti]`.

## File e cartelle

- `teoria/`: materiale del corso (sola lettura).
- `data/`: non versionata, tranne `data/toy/` (dataset giocattolo). Il dataset completo sta fuori dal repo (`dataset.path`).
- `index/`: indici Lucene, default di `index.dir` (non versionati).
- `results/`: output di statistiche ed esperimenti (CSV) e grafici (`results/figures/`), versionati.
- `docs/notes/`: note di sviluppo (es. `dataset-exploration.md`): riferimento, **non** fonte di numeri per il report.
- `config.example.properties` (versionato) / `config.properties` (locale, non versionato).

## Git

- Messaggi di commit brevi, in inglese, con riferimento alla fase (es. `F4: MergeListSearcher`).
- Non committare dataset, indici, `mergelist/target/`, `config.properties`.
- Commit solo su richiesta dell'utente.
