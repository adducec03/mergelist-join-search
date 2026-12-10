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

- Java 17, **Maven** (progetto in `mergelist/`, `mergelist/pom.xml`), Apache Lucene 9.12.1, Jackson, picocli (CLI), JUnit 5, XChart per i grafici. **Tutto in Java** (niente Python).
- Versioni di Java e Lucene fissate nel `pom.xml`: non cambiarle senza l'ok del gruppo.
- Pacchetto base: `it.mergelist` (sottopacchetti come in PLAN.md §2).
- Un sottocomando = una classe in `it.mergelist.cli`; in `Main` si aggiunge solo la registrazione. Gli override dei percorsi
  stanno nel mixin `PathOptions`. Un comando non ancora implementato termina con codice 2.
- Codice e identificatori in **inglese**; documentazione (`docs/`, README, slide) in **italiano**.
- Il dataset si legge **in streaming**: mai caricare l'intero file in memoria.
- Niente percorsi assoluti nel codice: i percorsi passano **solo** da `AppConfig` (PLAN §2 "Configurazione").
- Ogni numero che finisce nella presentazione deve essere prodotto da codice del repo e salvato in `results/`.
- Esperimenti con semi casuali fissati e dichiarati nell'output.

## Configurazione

Il dataset (`tables.json`, ~15 GB) **non** sta nel repository. Prima di lanciare i comandi:

```bash
cp config.example.properties config.local.properties   # poi impostare dataset.path
```

Precedenza: argomento CLI > variabile d'ambiente (`JOINSEARCH_DATASET_PATH`, …) > `config.local.properties` > default.
`config.local.properties` non si committa mai. Dettagli e chiavi: PLAN §2 "Configurazione".

## Comandi (da aggiornare quando esistono davvero)

Tutti i comandi si lanciano dalla **radice del repository**. I percorsi vengono dalla configurazione;
gli argomenti servono solo a sovrascriverli.

```bash
mvn -f mergelist/pom.xml package          # compila, esegue i test, crea mergelist/target/mergelist.jar
mvn -f mergelist/pom.xml test             # solo test (E1 correttezza)

# Esecuzione dal jar (consigliata per indicizzazione, esperimenti e demo: permette -Xmx)
java -jar mergelist/target/mergelist.jar sample                    # sottoinsiemi 10/25/50% in sample.dir
java -jar mergelist/target/mergelist.jar index --name full         # indice completo in <index.dir>/full
java -jar mergelist/target/mergelist.jar stats                     # statistiche dal dataset → results/stats
java -jar mergelist/target/mergelist.jar index-stats --name full   # frequenza valori dall'indice (dopo F3)
java -jar mergelist/target/mergelist.jar search --name full --table <id> --column <n> --k 10   # --algorithm mergelist|boolean|bruteforce
java -jar mergelist/target/mergelist.jar bench --experiment e3 --name full   # e2 | e3 | e4
java -jar mergelist/target/mergelist.jar eval  --experiment e5b --name full  # e5a | e5b
java -jar mergelist/target/mergelist.jar demo  --name full
java -jar mergelist/target/mergelist.jar <comando> --help   # opzioni di ogni comando

# In sviluppo, senza creare il jar
mvn -f mergelist/pom.xml -q compile exec:java -Dexec.args="stats"
```

## File e cartelle

- `teoria/`: materiale del corso (sola lettura).
- `data/`: non versionata, tranne `data/toy/` (dataset giocattolo). Il dataset completo sta fuori dal repo (`dataset.path`).
- `index/`: indici Lucene, default di `index.dir` (non versionati).
- `results/`: output di statistiche ed esperimenti (CSV) e grafici (`results/figures/`), versionati.
- `docs/notes/`: note di sviluppo (es. `dataset-exploration.md`): riferimento, **non** fonte di numeri per il report.
- `config.example.properties` (versionato) / `config.local.properties` (locale, non versionato).

## Git

- Messaggi di commit brevi, in inglese, con riferimento alla fase (es. `F4: MergeListSearcher`).
- Non committare dataset, indici, `mergelist/target/`, `config.local.properties`.
- Commit solo su richiesta dell'utente.
