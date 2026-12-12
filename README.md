# MergeList — Joinable Table Search con Apache Lucene

Motore di ricerca di **tabelle joinabili**: data una colonna di una tabella, trova nel data lake le colonne che
condividono con essa il maggior numero di valori, cioè le migliori candidate per un'operazione di JOIN.
L'algoritmo di ricerca è **MergeList**, implementato in Java sopra un indice invertito di **Apache Lucene** e
valutato su circa **550.000 tabelle di Wikipedia**.


---

## Indice

1. [Il problema](#il-problema)
2. [L'algoritmo MergeList](#lalgoritmo-mergelist)
3. [Il dataset](#il-dataset)
4. [Requisiti e installazione](#requisiti-e-installazione)
5. [Uso: i comandi](#uso-i-comandi)
6. [Come funziona](#come-funziona)
7. [Architettura](#architettura)
8. [Struttura del repository](#struttura-del-repository)
9. [Valutazione sperimentale](#valutazione-sperimentale)
10. [Test](#test)
11. [Limiti e sviluppi futuri](#limiti-e-sviluppi-futuri)
12. [Documentazione](#documentazione)

---

## Il problema

In un *data lake* (una grande raccolta di tabelle eterogenee, senza schema comune) capita spesso di avere una tabella
e di voler **arricchirla** con informazioni che stanno in altre tabelle. Per farlo serve una colonna con cui fare il
JOIN: una colonna di un'altra tabella che contenga **gli stessi valori** (le stesse città, le stesse persone, gli
stessi codici).

**Joinable Table Search** formalizza questa ricerca:

> Data una colonna query $Q$ (un insieme di valori) e un intero $k$, trovare le $k$ colonne $X$ del data lake con
> l'**overlap** $|Q \cap X|$ più alto, cioè con più valori distinti in comune con $Q$.

Si usa l'overlap e non una misura normalizzata come la Jaccard perché conta quante righe della tabella query
troveranno una corrispondenza: una colonna enorme che contiene tutti i valori della query è un ottimo candidato per il
JOIN, anche se la sua Jaccard con la query è bassa.

Esempio: la query `{roma, milano, torino, napoli}`

| Colonna candidata | Valori in comune | Overlap |
|---|---|---|
| comuni italiani (8.000 valori) | roma, milano, torino, napoli | **4** |
| città con metropolitana | roma, milano, torino | **3** |
| squadre di calcio | roma, torino | 2 |

## L'algoritmo MergeList

MergeList usa un **indice invertito**: per ogni valore, la *posting list* delle colonne che lo contengono.

```
per ogni valore v della query Q:
    per ogni colonna X nella posting list di v:     ← si legge l'intera posting list
        set2count[X] += 1                            ← alla fine set2count[X] = |Q ∩ X|
ordina le colonne per overlap decrescente (a parità, docId crescente)
restituisci le prime k (esclusa la tabella della query)
```

È esatto e semplice. Il suo costo è la somma delle lunghezze delle posting list dei valori della query: una query con
pochi valori ma **molto frequenti** (es. `majority`, presente in 233.153 colonne) costa più di una con molti valori rari.
Algoritmi più avanzati (es. JOSIE) evitano di leggere tutte le posting list; questo progetto implementa MergeList
nella sua forma base e lo confronta con due alternative ([Valutazione](#valutazione-sperimentale)).

## Il dataset

Il dataset "tables" del progetto [Mentor](https://gitlab.com/Rm3UofA/Mentor/Datasets): tabelle estratte da Wikipedia
(dump DBpedia 2016-10), in formato **JSON Lines**, una tabella per riga (`tables.json`, ~14 GB; `tables.tar.gz`, ~1 GB).

| | |
|---|---|
| Tabelle | 550.271 |
| Colonne (con almeno una cella di dati) | 2.378.526 |
| Righe medie / colonne medie per tabella | 17,05 / 4,32 |
| Valori distinti nell'intero lake | 9.281.621 |
| Colonne testuali / numeriche / date | 82,5% / 16,1% / 0,4% |

Ogni cella ha testo, coordinate (riga, colonna) e un flag di intestazione; le colonne vanno ricostruite dalle
coordinate. Statistiche complete, grafici, anomalie e implicazioni in [docs/report/DATASET.md](docs/report/DATASET.md)
(dati in `results/stats/`, grafici in `results/figures/`).

Il repository contiene anche un **dataset giocattolo** di 15 tabelle scritte a mano, nello stesso formato, con i
risultati attesi calcolati a mano: [data/toy/](data/toy/README.md).

## Requisiti e installazione

**Requisiti**
- Java **17 o superiore** (sviluppato e misurato con OpenJDK 21)
- Maven 3.8+
- Il file `tables.json` (solo per indicizzare il dataset completo e calcolarne le statistiche)
- ~1 GB liberi per l'indice completo; 4 GB di heap per gli esperimenti (`-Xmx4g`)

**1. Compilare**

```bash
git clone https://github.com/adducec03/mergelist-join-search.git
cd mergelist-join-search
mvn -f mergelist/pom.xml package       # compila, esegue i test, crea mergelist/target/mergelist.jar
```

**2. Configurare** i percorsi della propria macchina (il file `config.properties` non è versionato):

```bash
cp config.example.properties config.properties
```

```properties
# file tables.json estratto da tables.tar.gz (obbligatorio)
dataset.path=/percorso/al/dataset/tables.json
# cartella degli indici Lucene (facoltativo, default: index)
index.dir=index
```

**3. Controllare** che il dataset sia raggiungibile e costruire l'indice:

```bash
./mergelist.sh check            # stampa i percorsi e verifica che il dataset esista
./mergelist.sh index full       # indice di tutte le 550.271 tabelle (~3,5 min, ~670 MB)
./mergelist.sh demo             # prova subito qualche query
```

`mergelist.sh` (macOS/Linux) e `mergelist.cmd` (Windows) sono scorciatoie per
`java -Xmx4g -jar mergelist/target/mergelist.jar ...` e funzionano da qualunque cartella.

## Uso: i comandi

Il programma è un'unica applicazione a riga di comando: `./mergelist.sh <comando> [argomenti]`
(senza argomenti stampa l'elenco dei comandi).

| Comando | Cosa fa | Output |
|---|---|---|
| `check` | mostra i percorsi configurati e controlla che il dataset esista | console |
| `stats [n]` | statistiche delle prime `n` tabelle (tutte se omesso): righe, colonne, nulli, valori distinti, tipi di colonna, anomalie | `results/stats/`, `results/figures/` |
| `index <nome> [n]` | indicizza le prime `n` tabelle (tutte se omesso) in `<index.dir>/<nome>` | indice + `results/index/<nome>.csv` |
| `index-stats [nome]` | frequenza dei valori letta dall'indice: dizionario, lunghezze delle posting list, valori più frequenti | `results/stats/`, `results/figures/` |
| `search <nome> <tableId> <colonna> [k]` | top-k (default 10) colonne joinabili con la colonna indicata; il `tableId` va tra virgolette | console |
| `demo [nome]` | demo interattiva: menu di query d'esempio o id libero, top-10 con valori in comune, tempi di MergeList e Lucene | console |
| `bench e2` · `e3` · `e4` | esperimenti di correttezza, efficienza e scalabilità | `results/e2/` … `results/e4/` |
| `eval e5a-prepare` · `e5a` · `e5b` | esperimenti di efficacia (giudizio manuale e metrica automatica) | `results/e5a/`, `results/e5b/` |

Una colonna si identifica con `<tableId>:<indice>`, dove `tableId` è l'id DBpedia della tabella e `indice` la posizione
della colonna (da 0). Gli id si trovano negli output di `demo`, `search` e degli esperimenti (es.
`results/e5a/judgments.csv`).

Esempi:

```bash
./mergelist.sh index p10 55027                  # indice del primo 10% delle tabelle
./mergelist.sh search p10 "http://dbpedia.org/resource/...&ref=4_2" 1 5
./mergelist.sh bench e3                         # ~7 min: tempi di MergeList, Lucene e brute force
```

Per misure di tempo affidabili: indici su disco interno (non su un disco USB) e applicazioni pesanti chiuse.

## Come funziona

```mermaid
flowchart LR
    subgraph IDX["Indicizzazione (una volta)"]
        direction LR
        A[("tables.json<br/>una tabella per riga")] -->|streaming| B["<b>Parser</b><br/>celle raggruppate<br/>per colonna"]
        B --> C["<b>Normalizer</b><br/>NFKC, minuscolo, spazi;<br/>via i valori nulli"]
        C --> D["<b>ColumnIndexer</b><br/>1 documento Lucene<br/>per colonna"]
        D --> E[("Indice Lucene<br/>valore → posting list")]
    end
    subgraph SRC["Ricerca (per ogni query)"]
        direction LR
        Q["Colonna query<br/>tableId:indice"] --> V["Valori della colonna<br/>letti dall'indice"]
        V --> M["<b>MergeListSearcher</b><br/>legge tutte le posting list<br/>e conta l'overlap"]
        M --> R["Top-k colonne<br/>overlap, pagina, header"]
    end
    E -.-> V
    E -.-> M
```

| Fase | Classe | Entra → Esce | Punti chiave |
|---|---|---|---|
| **1. Lettura** | `importer.Parser` | una riga JSON → le colonne della tabella (`TableColumn`) | file letto in streaming, mai in memoria · colonne ricostruite dalle coordinate delle celle · header = celle di intestazione della prima riga · anomalie contate, mai fatali |
| **2. Normalizzazione** | `importer.Normalizer` | valore grezzo → valore confrontabile (o scartato) | **la stessa** per indice e query · NFKC, minuscolo, spazi tolti e compressi · scarta `""` `-` `–` `—` `n/a` `na` `null` `none` `?` · accenti e punteggiatura restano |
| **3. Indicizzazione** | `index.ColumnIndexer` | colonna → documento Lucene | `values`: un termine per valore distinto (le posting list) · `id`: `<tableId>:<indice>` · `table_id`: per escludere la tabella della query · `header`, `page`: mostrati nei risultati · colonne senza valori non indicizzate |
| **4. Ricerca** | `search.MergeListSearcher` | valori della query → top-k colonne | per ogni valore: `seekExact` nel dizionario e **tutta** la posting list → `set2count` · esclusa la tabella della query · ordine per overlap decrescente, a parità docId crescente · restituisce anche i costi (posting letti, candidati) |

**Le alternative usate per il confronto**

| Metodo | Come calcola il top-k | Ruolo |
|---|---|---|
| `MergeListSearcher` | termine per termine: legge **tutte** le posting list della query | il metodo studiato |
| `LuceneBooleanSearcher` | documento per documento: `BooleanQuery` di clausole `SHOULD` a punteggio costante (punteggio = overlap), con *pruning* MaxScore/WAND che salta gran parte dei posting | riferimento di efficienza |
| `BruteForceSearcher` | overlap con **ogni** colonna, tenute in memoria | oracolo di correttezza (solo indici piccoli) |

## Architettura

Codice in `mergelist/src/main/java/it/mergelist/`:

| Pacchetto | Classi | Responsabilità |
|---|---|---|
| (radice) | `Main`, `Config`, `Demo` | comandi da riga di comando; lettura di `config.properties`; demo interattiva |
| `models` | `TableColumn` | una colonna: id, tabella, pagina, header, valori distinti, celle e celle vuote |
| `importer` | `Parser`, `Normalizer` | da una riga JSON alle colonne; normalizzazione dei valori |
| `index` | `ColumnIndexer` | scrittura dell'indice Lucene, un documento per colonna |
| `search` | `MergeListSearcher`, `LuceneBooleanSearcher`, `BruteForceSearcher` | i tre metodi di ricerca, con lo stesso formato dei risultati |
| `stats` | `DatasetStats`, `IndexStats`, `StatsCharts` | statistiche dal dataset e dall'indice; grafici PNG (XChart) |
| `eval` | `E2Correctness`, `E3Efficiency`, `E4Scalability`, `E5aEffectiveness`, `E5bHeaderSimilarity`, `Measurements` | un esperimento per classe; `Measurements` raccoglie scelta delle query, misura dei tempi, percentili e CSV |

Scelte di fondo:
- **Semplicità:** un'applicazione sola, un `switch` sui comandi, nessun framework; ogni classe ha un compito che si
  spiega in una frase.
- **Streaming:** il dataset da 14 GB non viene mai caricato in memoria.
- **Riproducibilità:** semi casuali fissati (42) e dichiarati negli output; ogni numero del report è prodotto dal
  codice e salvato in `results/`.
- **Stack:** Java 17, Maven, Apache Lucene 9.12.1, Jackson (JSON), XChart (grafici), JUnit 5.

## Struttura del repository

```
mergelist/                 progetto Maven (pom.xml, src/main/java, src/test/java)
data/toy/                  dataset giocattolo con risultati attesi calcolati a mano
results/                   output versionati di statistiche ed esperimenti
  stats/  figures/         statistiche del dataset e grafici
  index/                   tempi e dimensioni degli indici
  e1/ … e5b/               una cartella per esperimento
docs/                      specifica (SPEC), piano (PLAN), avanzamento (TASKS)
  report/                  DATASET, EXPERIMENTS, CHALLENGES, DECISIONS
config.example.properties  modello di configurazione
mergelist.sh, mergelist.cmd  scorciatoie per lanciare il programma
index/                     indici Lucene (generati, non versionati)
```

## Valutazione sperimentale

Ogni esperimento ha obiettivo, ipotesi, parametri, metriche, comando, risultati e interpretazione in
[docs/report/EXPERIMENTS.md](docs/report/EXPERIMENTS.md). In sintesi:

| Esperimento | Domanda | Risultato principale | Fonte |
|---|---|---|---|
| **E1** Correttezza sul giocattolo | MergeList dà i risultati calcolati a mano? | 12 test su 12 (pareggi, nulli, duplicati, normalizzazione, esclusione della tabella, MergeList = brute force = Lucene) | `results/e1/` |
| **E2** Correttezza su dati reali | coincide con il brute force? | 200 query su 200 con top-10 identico (indice del 10%) | `results/e2/` |
| **E3** Efficienza | quanto costa una query? | indice completo: MergeList 7,4 ms in media (p95 38,7 ms), Lucene 2,1 ms (p95 7,7 ms); brute force 775 ms sull'indice del 10% | `results/e3/` |
| **E4** Scalabilità | come crescono i costi col data lake? | da 10% a 100% delle tabelle: posting letti ×11, latenza di MergeList ×6, di Lucene ×2,4; indice da 89 a 672 MB | `results/e4/` |
| **E5a** Efficacia, giudizio manuale | i top-10 sono join sensati? | in corso | `results/e5a/` |
| **E5b** Efficacia, metrica automatica | gli header dei risultati somigliano a quello della query? | P@10 = 0,49 su 500 query, ma il 94% dei risultati "rilevanti" ha un header identico (tabelle dello stesso template) | `results/e5b/` |

Cosa emerge:
- **MergeList è corretto ed efficiente per le query tipiche:** la mediana è di 1,8 ms, perché il 79% dei valori
  compare in una sola colonna.
- **La sua debolezza sono i valori frequentissimi.** Una colonna di 9 partiti politici contiene `majority` e simili,
  legge 642.432 posting e impiega 50 ms, contro meno di 1 ms per Lucene, che con il pruning li salta.
- **L'overlap esatto premia la somiglianza di formato più di quella di contenuto.** Le tabelle generate dallo stesso
  template (elezioni, stagioni sportive) condividono quasi tutti i valori, ma si possono *impilare*, non unire con un
  JOIN. I join utili sono spesso quelli con overlap basso su valori specifici (persone, luoghi).

## Test

```bash
mvn -f mergelist/pom.xml test                    # tutti i test (JUnit 5)
mvn -f mergelist/pom.xml test -Dtest=ToyE1Test   # solo l'esperimento E1 sul dataset giocattolo
```

I test coprono ogni componente su dati costruiti a mano:
- **Parser e Normalizer:** intestazioni, celle vuote, anomalie, marcatori di nullo;
- **indicizzazione;**
- **i tre searcher:** un esempio con risultati calcolati a mano, centinaia di query casuali confrontate con il brute force;
- **statistiche e grafici;**
- **ogni esperimento:** su indici piccoli;
- **la demo.**