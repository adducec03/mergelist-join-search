# Valutazione sperimentale

> Sezione 3 della presentazione (traccia: *valutazione sperimentale, con descrizione chiara e precisa di obiettivi
> e metriche di ciascun esperimento*). Obiettivi e procedure vengono da SPEC §7.2 e PLAN §8.
> Si aggiorna **alla fine di ogni esperimento**. Ogni risultato riporta comando, commit e file di origine.

## Ambiente

| Voce | Valore |
|---|---|
| Macchina | MacBook Pro (MacBookPro17,1), Apple M1, 8 GB RAM; dataset e indici su disco esterno USB (SANDISKCAR) |
| Sistema operativo | macOS 26.6.2 |
| JVM | OpenJDK 21.0.10 (codice compilato per Java 17), `-Xmx4g` |
| Lucene | 9.12.1 (`mergelist/pom.xml`) |
| Seme casuale | 42 |

## Metriche (definizioni)

| Metrica | Definizione |
|---|---|
| Overlap | `|Q ∩ X|`: numero di valori distinti normalizzati in comune tra colonna query Q e colonna X |
| Coincidenza top-k | il top-k di MergeList ha la stessa sequenza di overlap del brute force (i pareggi possono cambiare l'id ma non l'overlap) |
| Top-k identico | il top-k di MergeList e quello del brute force contengono le stesse colonne, nello stesso ordine, con gli stessi overlap (più forte della coincidenza: vale perché entrambi rompono i pareggi per docId crescente) |
| Latenza | tempo di una query in ms (`System.nanoTime`), dopo il warm-up; riportate media, p50 (mediana), p95 |
| Posting letti | `Σ` delle lunghezze delle posting list dei valori di Q presenti nel dizionario (costo di MergeList) |
| Candidati | numero di colonne con overlap > 0 (dimensione di `set2count`) |
| Tempo di indicizzazione | tempo totale del comando `index` (lettura + normalizzazione + scrittura + commit) |
| Dimensione indice | spazio su disco della cartella dell'indice |
| P@k | frazione di risultati rilevanti tra i primi k (k = 5, 10) |
| AP / MAP | AP = media di P@i sulle posizioni i dei risultati rilevanti del top-10; MAP = media dell'AP sulle query |
| Concordanza | % dei risultati su cui il giudizio automatico (E5b) coincide con quello manuale (E5a); kappa di Cohen |

## Schema di una scheda esperimento

```
## En — Nome
- Obiettivo / domanda:
- Ipotesi:
- Dati e parametri: (sottoinsieme, n. query, k, seme)
- Metriche:
- Comando: java -jar mergelist/target/mergelist.jar …
- Commit: <hash>
- Output: results/en/…
- Risultati: tabella + grafico
- Interpretazione:
- Limiti / minacce alla validità:
```

---

## E1 — Correttezza sul dataset giocattolo
- **Obiettivo:** verificare che MergeList restituisca il top-k corretto su un dataset abbastanza piccolo da calcolare
  i risultati a mano, e che coincida con BruteForce e con Lucene (BooleanQuery).
- **Ipotesi:** MergeList restituisce le stesse colonne, con gli stessi overlap e nello stesso ordine di BruteForce
  (l'oracolo) e di BooleanQuery. Gli overlap attesi calcolati a mano coincidono con quelli prodotti dal sistema.
- **Dati e parametri:** `data/toy/tables.json`, 15 tabelle e 24 colonne (descrizione e risultati attesi in
  `data/toy/README.md`). Indice costruito con `Main.buildIndex` in una cartella temporanea. k = 5, 7 e 1000 (k = 1000
  significa "tutti i candidati": sul toy sono al massimo 9). Overlap calcolato su insiemi di valori distinti dopo
  `Normalizer`; a parità di overlap vince il docId più basso. Nessun elemento casuale.
- **Metriche:** esito di ciascun test (liste di `Tabella.colonna=overlap` uguali agli attesi, confronto con
  `assertEquals`). Per l'equivalenza tra i tre metodi: numero di colonne usate come query senza differenze (24 su 24).
- **Comando:** `mvn -f mergelist/pom.xml test -Dtest=ToyE1Test -Dsurefire.reportFormat=plain`, poi copia del report
  `mergelist/target/surefire-reports/it.mergelist.ToyE1Test.txt` in `results/e1/` (la cartella `target/` non è versionata).
- **Commit:** `0a26d41`
- **Output:** `results/e1/ToyE1Test.txt` (esito e tempo di ogni test).
- **Risultati:** 12 test eseguiti, 0 falliti, 0 errori, 0 ignorati (`results/e1/ToyE1Test.txt`, esecuzione del 12/12/2026).

  | Test | Caso verificato | Esito |
  |---|---|---|
  | `toyIsFullyIndexed` | 15 tabelle, 24 colonne lette e 24 indicizzate | ok |
  | `top5OfCities` | top-5 di `Toy_Cities.city`: overlap 7, 5, 4, 4, 3 | ok |
  | `topKOfRegions` | altra colonna: due candidati, overlap 4 e 2 | ok |
  | `columnsWithZeroOverlapAreNotReturned` | colonne con overlap 0 (frutta, anni) assenti | ok |
  | `queryWithNoMatchesReturnsEmptyList` | `Toy_Ghost`: nessun match, lista vuota | ok |
  | `tiesAreBrokenByLowerDocId` | pareggi a 4 e a 3 ordinati per docId crescente | ok |
  | `duplicatesInTheQueryCountOnce` | 9 righe con un duplicato: la query vale 8 valori | ok |
  | `messyValuesAreNormalizedBeforeMatching` | `ROMA`, `" roma "`, `Roma`, ... → 3 valori; overlap attesi 3, 3, 3, 3, 3, 3, 2, 2, 2, 1 | ok |
  | `emptyCellsAreNotValues` | celle vuote o assenti non contano (query da 2 valori) | ok |
  | `kLargerThanCandidatesReturnsAllCandidates` | k = 1000: 9 risultati, nessun errore | ok |
  | `queryTableIsExcludedFromResults` | `Toy_Cities.sede_legale` (overlap 8) esclusa | ok |
  | `mergeListEqualsBruteForceEqualsBooleanQuery` | 24 query: MergeList = BruteForce = BooleanQuery | ok |

- **Interpretazione:** tutti i casi previsti dalla traccia danno il risultato atteso. L'esito conferma due assunzioni che
  il toy rendeva verificabili: il `Normalizer` fa trim e minuscolo (query da 8 e da 3 valori distinti), e i docId seguono
  l'ordine delle colonne nel file (pareggi risolti come previsto). MergeList coincide con l'oracolo e con Lucene su tutte
  le colonne del toy, quindi il confronto su indici più grandi (E2) parte da un'implementazione corretta sui casi limite.
- **Limiti:** il toy è molto piccolo e non dice nulla sull'efficienza (E3 ed E4). BruteForce e MergeList usano lo stesso
  `Normalizer` e lo stesso indice: l'equivalenza tra i metodi non scoprirebbe un errore comune a entrambi, che è
  coperto solo dai test con risultati calcolati a mano. Il punteggio di BooleanQuery è arrotondato a intero, esatto qui
  perché gli overlap sono piccoli.

  
## E2 — Correttezza su dati reali
- **Obiettivo:** confermare che MergeList è corretto anche su query reali, non solo sui casi costruiti a mano.
- **Ipotesi:** 100% delle query con top-10 coincidente con il brute force (l'oracolo).
- **Dati e parametri:** indice `p10` (prime 55.027 tabelle, 234.545 colonne indicizzate); 200 colonne query estratte
  a caso dall'indice (seme 42, senza ripetizioni); k = 10; la tabella della query è esclusa dai risultati.
  Valori per query: da 1 a 108, mediana 6 (`results/e2/queries.csv`).
- **Metriche:** coincidenza top-k (metrica ufficiale) e top-k identico; tempo medio per query, solo indicativo
  (nessun warm-up: le misure di efficienza sono in E3).
- **Comando / commit / output:** `java -Xmx4g -jar mergelist/target/mergelist.jar bench e2` · commit: `536f858`
  (ultima esecuzione; prima versione `d7860ab`) · `results/e2/queries.csv` (una riga per query), `results/e2/summary.csv`
- **Risultati:**

  | Query | Coincidenza top-10 | Top-10 identico | Tempo medio MergeList | Tempo medio brute force |
  |---|---|---|---|---|
  | 200 | 200 (100%) | 200 (100%) | 6,4 ms | 71,6 ms |

  Fonte: `results/e2/summary.csv`.
- **Interpretazione:** l'ipotesi è confermata: su tutte le 200 query MergeList restituisce esattamente le stesse
  colonne, nello stesso ordine e con gli stessi overlap del brute force, che calcola l'overlap con ogni colonna senza
  usare l'indice. Insieme a E1 mostra che la lettura delle posting list, l'esclusione della tabella e l'ordinamento
  sono corretti.
- **Limiti / minacce alla validità:** query estratte da un solo indice (`p10`); le colonne con un solo valore (molto
  frequenti) sono query facili; i tempi non sono misure di efficienza affidabili: niente riscaldamento e i due metodi
  sono alternati, quindi il brute force rallenta anche MergeList (vedi E3, dove i metodi sono misurati separatamente).
  Risultati rigenerati l'11/12 dopo la correzione dell'esclusione della tabella in MergeList (vedi E3).

## E3 — Efficienza
- **Obiettivo:** misurare il costo di indicizzazione e di query e confrontare MergeList con le due baseline
  (BooleanQuery di Lucene, brute force).
- **Ipotesi:** la latenza di MergeList cresce con i posting letti (costo Σ L(fᵢ) della teoria); la BooleanQuery è più
  veloce perché usa il pruning dei top-k; il brute force è di ordini di grandezza più lento.
- **Dati e parametri:**
  - indice completo (2.342.919 colonne): MergeList e Lucene; indice `p10` (234.545 colonne): MergeList, Lucene e
    brute force (sul completo il brute force non entra in memoria con 8 GB di RAM);
  - query: per ogni indice, 50 colonne casuali (seme 42) per ciascuna fascia di numero di valori: 1–10, 11–50, 51–200,
    >200; k = 10; la tabella della query è esclusa;
  - protocollo: un metodo alla volta; per ogni metodo una passata di riscaldamento su tutte le query, poi una passata
    misurata (ogni query una volta). Indici su disco interno.
- **Metriche:** latenza (media, p50, p95), posting letti e candidati (solo MergeList), coincidenza dei risultati con
  MergeList; tempo di indicizzazione e dimensione dell'indice.
- **Comando / commit / output:** `java -Xmx4g -jar mergelist/target/mergelist.jar bench e3` (circa 7 min) · commit:
  `536f858` · `results/e3/measures.csv` (una riga per query e metodo), `results/e3/summary.csv`,
  `results/e3/summary_run1.csv` (primo dei due giri), `results/e3/latency_vs_query_size.png`,
  `results/e3/mergelist_latency_vs_postings.png`
- **Risultati:**

  Indicizzazione (`results/index/p10.csv`, `results/index/full.csv`):

  | Indice | Tabelle | Colonne indicizzate | Tempo | Dimensione |
  |---|---|---|---|---|
  | `p10` | 55.027 | 234.545 | 18 s | 88,5 MB |
  | `full` | 550.271 | 2.342.919 | 206 s | 672,3 MB |

  Latenza in ms, tutte le 200 query (`results/e3/summary.csv`):

  | Indice | Metodo | Media | p50 | p95 | Posting letti (media) | Candidati (media) |
  |---|---|---|---|---|---|---|
  | `full` | MergeList | 7,40 | 1,78 | 38,68 | 66.835 | 30.376 |
  | `full` | Lucene BooleanQuery | 2,12 | 1,01 | 7,72 | — | — |
  | `p10` | MergeList | 0,68 | 0,32 | 1,84 | 3.754 | 1.279 |
  | `p10` | Lucene BooleanQuery | 0,67 | 0,30 | 2,12 | — | — |
  | `p10` | Brute force | 775,09 | 224,35 | 2.843,09 | — | — |

  MergeList sull'indice completo, per fascia (`results/e3/summary.csv`):

  | Fascia (valori) | Media ms | p50 ms | p95 ms | Posting letti (media) |
  |---|---|---|---|---|
  | 1–10 | 10,68 | 0,80 | 49,74 | 121.450 |
  | 11–50 | 5,49 | 0,63 | 38,68 | 58.008 |
  | 51–200 | 2,20 | 1,44 | 7,66 | 7.888 |
  | >200 | 11,25 | 5,41 | 70,98 | 79.994 |

  Correttezza: in tutte le 1.000 misure Lucene e brute force restituiscono gli stessi top-10 di MergeList
  (colonna `same_as_mergelist`). Ripetibilità: un secondo giro completo (`summary_run1.csv`) dà valori entro il
  10–30% per le latenze sotto il millisecondo e quasi identici per le altre.

  ![E3: latenza e dimensione della query](../../results/e3/latency_vs_query_size.png)

  *`results/e3/latency_vs_query_size.png`: latenza di ogni query rispetto al numero di valori (indice completo, scala
  log-log). Lucene (arancione) cresce in modo regolare con la query; MergeList (blu) ha un gruppo di query piccole ma
  lente in alto a sinistra: quelle con valori molto frequenti.*

  ![E3: latenza di MergeList e posting letti](../../results/e3/mergelist_latency_vs_postings.png)

  *`results/e3/mergelist_latency_vs_postings.png`: latenza di MergeList rispetto ai posting letti (scala log-log). I punti
  seguono una diagonale: il costo dipende dai posting letti, non da quanti valori ha la query.*
- **Interpretazione:**
  - **Il costo di MergeList è la lunghezza delle posting list, non la dimensione della query** (grafico
    `mergelist_latency_vs_postings.png`: latenza circa proporzionale ai posting letti, su sei ordini di grandezza).
    Le query più costose in media sono quelle con pochi valori (fascia 1–10: 121.450 posting letti, contro 7.888 della
    fascia 51–200): sono spesso colonne di numeri piccoli, anni o valori come "yes", che compaiono in decine di
    migliaia di colonne. È la formula Σ L(fᵢ) delle slide.
  - **Lucene è più veloce soprattutto sulle query "difficili"**: sull'indice completo la mediana è simile (1,0 contro
    1,8 ms), ma la coda no (p95 7,7 contro 38,7 ms). Nel grafico `latency_vs_query_size.png` la differenza si
    concentra sulle query con pochi valori molto frequenti: MergeList deve leggere tutte quelle posting list, Lucene
    con il pruning (MaxScore) ne salta la gran parte (vedi C1 in `CHALLENGES.md`). Sull'indice `p10`, dove le liste
    sono corte, i due metodi sono equivalenti.
  - **L'indice serve**: sul `p10` il brute force è circa 1.000 volte più lento di MergeList in media (775 contro
    0,68 ms) e peggiora con la dimensione della query (fino a secondi per le query con più di 200 valori).
  - Dal 10% al 100% del dataset la latenza mediana di MergeList passa da 0,32 a 1,78 ms: la crescita dipende
    dall'allungarsi delle posting list (lo studia E4).
- **Limiti / minacce alla validità:** una sola macchina (8 GB di RAM); misure a JVM calda e con l'indice in cache;
  una sola misura per query; le fasce hanno solo 50 query ciascuna. Durante lo sviluppo dell'esperimento sono stati
  corretti due problemi che falsavano le misure: (1) in MergeList l'esclusione della tabella usava una ricerca Lucene
  che preparava una classifica grande quanto l'indice (~44 ms fissi a query), sostituita dalla lettura della posting
  list di `table_id`; (2) con gli indici su chiavetta USB e la memoria del Mac sotto pressione le latenze variavano di
  10–25 volte tra un giro e l'altro: gli indici sono stati spostati sul disco interno.

## E4 — Scalabilità
- **Obiettivo:** capire come crescono i costi di indicizzazione e di ricerca al crescere del data lake.
- **Ipotesi:** tempo e dimensione dell'indice circa lineari nel numero di tabelle; il dizionario cresce meno che
  linearmente (i valori nuovi diventano più rari); la latenza di MergeList cresce con la lunghezza delle posting list,
  quindi circa linearmente; quella di Lucene meno, grazie al pruning.
- **Dati e parametri:** quattro indici costruiti sulle prime N tabelle del dataset: `p10` (10%), `p25`, `p50`, `full`.
  Le stesse 200 query per tutti gli indici: 50 colonne casuali per fascia (1–10, 11–50, 51–200, >200 valori), estratte
  da `p10` con seme 42 (essendo prefissi, ogni colonna di `p10` è in tutti gli indici); k = 10; un metodo alla volta,
  una passata di riscaldamento e una misurata (come E3). Indici su disco interno, dataset letto da disco USB.
- **Metriche:** tempo di indicizzazione, dimensione dell'indice, numero di valori distinti nel dizionario; latenza
  (media, p50, p95) di MergeList e Lucene; posting letti da MergeList.
- **Comando / commit / output:** indici: `index p25 137568`, `index p50 275136` (più `p10` e `full` già costruiti) →
  `results/index/*.csv`; esperimento: `java -Xmx4g -jar mergelist/target/mergelist.jar bench e4` (circa 15 s) ·
  commit: `aaa1a0b` · `results/e4/measures.csv`, `results/e4/summary.csv`,
  `results/e4/summary_run1.csv` (primo dei due giri), `results/e4/e4_indexing.png`, `results/e4/e4_latency.png`
- **Risultati:**

  Indicizzazione (`results/e4/summary.csv`, da `results/index/*.csv`):

  | Indice | Tabelle | Colonne indicizzate | Tempo | Dimensione | Valori distinti |
  |---|---|---|---|---|---|
  | `p10` | 55.027 | 234.545 | 18 s | 88,5 MB | 1.694.985 |
  | `p25` | 137.568 | 578.477 | 34 s | 181,3 MB | 3.055.210 |
  | `p50` | 275.136 | 1.193.246 | 106 s | 370,5 MB | 5.573.350 |
  | `full` | 550.271 | 2.342.919 | 206 s | 672,3 MB | 9.281.621 |

  Latenza in ms delle stesse 200 query (`results/e4/summary.csv`):

  | Indice | MergeList media | p50 | p95 | Posting letti (media) | Lucene media | p50 | p95 |
  |---|---|---|---|---|---|---|---|
  | `p10` | 0,78 | 0,42 | 2,19 | 3.754 | 0,77 | 0,39 | 2,38 |
  | `p25` | 1,30 | 0,45 | 4,57 | 10.766 | 0,96 | 0,43 | 3,02 |
  | `p50` | 2,43 | 0,73 | 9,23 | 21.863 | 1,38 | 0,61 | 4,53 |
  | `full` | 4,74 | 1,17 | 16,55 | 41.695 | 1,84 | 0,76 | 6,51 |

  In tutte le misure Lucene restituisce gli stessi top-10 di MergeList (200/200 per indice). Un secondo giro
  (`summary_run1.csv`) dà latenze entro circa il 10–15%.

  ![E4: costo di indicizzazione](../../results/e4/e4_indexing.png)

  *`results/e4/e4_indexing.png`: tempo (s) e dimensione (MB) dell'indice rispetto alle tabelle indicizzate. La
  dimensione cresce linearmente; il tempo quasi, con le oscillazioni dovute alla lettura da disco USB.*

  ![E4: latenza delle stesse 200 query](../../results/e4/e4_latency.png)

  *`results/e4/e4_latency.png`: latenza media e mediana delle stesse 200 query al crescere del data lake. La media di
  MergeList cresce molto più di quella di Lucene; le mediane restano vicine: la differenza sta nelle query costose.*
- **Interpretazione:**
  - **La dimensione dell'indice cresce linearmente** con le tabelle (`e4_indexing.png`); il tempo di indicizzazione
    anche, con oscillazioni dovute alla lettura del dataset da disco USB.
  - **Il dizionario cresce meno che linearmente:** con 10 volte le tabelle i valori distinti sono circa 5,5 volte;
    molti valori (numeri, anni, nomi comuni) si ripetono tra tabelle.
  - **Proprio per questo le posting list si allungano:** le stesse query leggono circa 11 volte più posting
    sull'indice completo che su `p10`, e la latenza media di MergeList cresce di circa 6 volte, quasi in linea con
    i posting letti (`e4_latency.png`).
  - **Lucene cresce molto meno** (media circa 2,4 volte, p50 circa 2 volte): con il pruning non legge le posting list
    per intero, quindi il loro allungamento pesa meno. Su `p10` i due metodi sono equivalenti; il distacco si apre al
    crescere del data lake (stesso fenomeno di E3, vedi C1 in `CHALLENGES.md`).
  - I valori assoluti sull'indice completo sono più bassi che in E3 perché qui le query vengono da `p10` e non
    dall'intero dataset.
- **Limiti / minacce alla validità:** quattro punti di misura; indici costruiti sulle prime N tabelle del file e non
  su campioni casuali (le tabelle vicine nel file vengono spesso dalle stesse pagine); il tempo di indicizzazione
  dipende dalla velocità del disco USB e varia da un giro all'altro; una sola macchina.

## E5a — Efficacia (giudizio manuale)
- **Obiettivo:** stabilire se le colonne con overlap alto danno join sensati.
- **Ipotesi:** buona precisione sulle colonne testuali di entità; bassa sulle colonne numeriche e di date, dove
  l'overlap nasce da valori comuni (anni, numeri piccoli) e non da entità condivise.
- **Criterio di rilevanza:** le due colonne denotano lo stesso tipo di entità e il join aggiunge attributi utili alla tabella query (fissato prima di vedere i risultati).
- **Dati e parametri:** indice `full`, top-10 di MergeList (tabella della query esclusa), 3 giudici, decisione a maggioranza
  (rilevante se almeno 2 giudici su 3 scrivono 1).
- **Criterio di scelta delle 30 query (fissato prima di vedere i risultati):** colonne visitate in ordine casuale
  (seme 42); si prendono le prime **20 testuali** e le prime **10 numeriche o di date** (tipo come in `DatasetStats`:
  tipo più frequente tra i valori) con **almeno 5 valori distinti** e **almeno un risultato**, al massimo una colonna
  per tabella. Le testuali sono l'approssimazione delle "colonne di entità".
- **Categorie di falso positivo** (colonna `categoria_fp`, decisa insieme per i risultati con maggioranza 0):

  | Codice | Categoria | Esempio |
  |---|---|---|
  | N | valori in comune numerici, anni o date | anni `1970 … 1980` in tabelle di argomenti diversi |
  | G | valori generici, di formato o di servizio | `majority`, `swing`, `conservative`, punteggi `1–0` |
  | E | stesso valore ma tipo di entità diverso | `fort calgary` come area ricreativa e come sede di concerto |
  | D | stessa entità ma il join non aggiunge nulla (tabella duplicata o quasi) | la stessa lista copiata in due pagine |
  | A | altro (annotare il motivo nelle note del gruppo) | |

- **Metriche:** P@5, P@10, MAP (anche separate per query testuali e numeriche/date); quota di risultati con giudizio
  unanime; distribuzione delle categorie di falsi positivi. Posizioni mancanti di un top-10 più corto = non rilevanti.
- **Comando:** `java -jar mergelist/target/mergelist.jar eval e5a-prepare` (una volta: crea `results/e5a/judgments.csv`,
  300 risultati; non sovrascrive un file esistente), poi, a giudizi compilati, `java -jar mergelist/target/mergelist.jar eval e5a`.
- **Commit:** `301ee10` (metriche; giudizi definitivi in `35635d8`)
- **Output:** `results/e5a/judgments.csv` (giudizi), `per_query.csv`, `summary.csv`, `fp_categories.csv`; istruzioni per i giudici in `results/e5a/README.md`.
- **Risultati** (`results/e5a/summary.csv`, giudizi del 13/12/2026, decisione a maggioranza su 300 risultati):

  | Query | n | P@5 | P@10 | MAP |
  |---|---|---|---|---|
  | tutte | 30 | 0,300 | 0,263 | 0,399 |
  | testuali | 20 | 0,450 | 0,395 | 0,599 |
  | numeriche / date | 10 | 0,000 | 0,000 | 0,000 |

  Risultati rilevanti per maggioranza: 79 su 300 (`results/e5b/agreement.csv`: 39 + 40); giudizio unanime sul 68%
  dei risultati (`results/e5a/summary.csv`). Query con almeno un risultato rilevante: 12 su 30, tutte testuali
  (`results/e5a/per_query.csv`). Categorie dei falsi positivi: la colonna `categoria_fp` non è stata compilata
  (`results/e5a/fp_categories.csv` riporta 221 falsi positivi senza categoria): _da compilare_.
- **Interpretazione:**
  - **L'ipotesi è confermata sulle colonne numeriche:** nessuno dei 100 risultati delle 10 query numeriche o di date è
    rilevante. L'overlap nasce da anni e numeri che coincidono per caso.
  - **Sulle colonne testuali la precisione è media** (P@10 0,395): 8 query testuali su 20 non hanno nessun risultato
    rilevante, mentre 5 hanno P@10 = 1 (`per_query.csv`). MAP (0,599) più alta di P@10: quando ci sono risultati
    rilevanti, stanno spesso in cima.
  - **Il caso delle tabelle dello stesso template divide i giudici.** Nelle query 3 (partiti, `Lingga`) e 13
    (distretto elettorale di `Lethbridge`) tutti i risultati sono tabelle elettorali con gli stessi valori; due giudici
    su tre li hanno considerati rilevanti, uno no (`judgments.csv`). Per maggioranza contano come rilevanti: la regola
    "stesso template = tabelle unionabili, non joinabili", emersa durante il giudizio, non è stata applicata da tutti.
    Sono 20 dei 96 risultati senza giudizio unanime.
  - **Overlap alto non significa rilevante:** 23 dei 79 risultati rilevanti hanno overlap 1, e 23 dei 62 risultati
    con overlap 1 sono rilevanti; dei 38 risultati con overlap 8 ne è rilevante uno solo (conteggi da `judgments.csv`).
    Esempi: query 17 e 18 (allenatori, atlete di scherma), join veri con overlap 1–3.
- **Limiti:** 30 query sono poche (risultati indicativi); "testuale" approssima "colonna di entità"; i giudici
  sono i membri del gruppo, che conoscono il sistema.

## E5b — Efficacia (metrica automatica)
- **Obiettivo:** stimare l'efficacia su un campione ampio senza giudizio manuale, e verificare se una regola
  automatica sugli header può sostituire il giudizio umano di E5a.
- **Ipotesi:** la regola premia le colonne con lo stesso header, cioè spesso le tabelle dello stesso template
  (`Party`–`Party`, `Votes`–`Votes`), che in E5a sono giudicate non joinabili; e penalizza join veri con header
  diversi (`Replaced by`–`Manager`). Ci si aspetta quindi una concordanza bassa con E5a.
- **Criterio di rilevanza (fissato prima di vedere i risultati):** Jaccard sui token degli header ≥ 0,5.
  Token = header in minuscolo, diviso su tutto ciò che non è lettera o cifra (`Height (m / ft)` → {height, m, ft}).
  Header mancante (`column_<n>`, il nome dato dal Parser, o vuoto) = nessun token = mai rilevante.
- **Dati e parametri:** indice `full`, top-10 di MergeList; colonne visitate in ordine casuale (seme 42), si prendono
  le prime **500 con header** e **almeno un risultato** (senza header la regola non si applica; senza risultati non c'è
  nulla da valutare). Le query saltate sono contate in `summary.csv`.
- **Metriche:** P@5, P@10, MAP (anche per query testuali e numeriche/date); concordanza con E5a su tutti i 300
  risultati giudicati: tabella di contingenza, accordo e kappa di Cohen.
- **Comando:** `java -Xmx4g -jar mergelist/target/mergelist.jar eval e5b`; la concordanza è calcolata da `eval e5a`
  (servono i giudizi completi).
- **Commit:** `5bdeba2` (E5b); `301ee10` (concordanza con E5a)
- **Output:** `results/e5b/results.csv` (ogni risultato con Jaccard e giudizio), `per_query.csv`, `summary.csv`,
  `agreement.csv`.
- **Risultati** (`results/e5b/summary.csv`; 70 colonne saltate perché senza header, 37 senza risultati):

  | Query | n | P@5 | P@10 | MAP |
  |---|---|---|---|---|
  | tutte | 500 | 0,523 | 0,493 | 0,608 |
  | testuali | 401 | 0,587 | 0,542 | 0,681 |
  | numeriche / date | 99 | 0,265 | 0,297 | 0,315 |

  Dettaglio (`results/e5b/results.csv`): 4.723 risultati, 2.466 rilevanti per la regola, di cui 2.316 con header
  identico a quello della query (Jaccard = 1). Header delle query più presenti tra i rilevanti: `party` (565),
  `candidate` (254), `votes` (222).
  Concordanza con E5a sui 300 risultati giudicati (`results/e5b/agreement.csv`):

  | | regola: rilevante | regola: non rilevante |
  |---|---|---|
  | **giudici: rilevante** | 39 | 40 |
  | **giudici: non rilevante** | 90 | 131 |

  Accordo 56,7%, kappa di Cohen 0,072.
- **Interpretazione:** la regola giudica rilevante circa metà dei risultati, ma quasi sempre perché l'header è
  identico: per lo più tabelle dello stesso template (elezioni: `party`, `candidate`, `votes`). Il confronto con i
  giudici mostra che **non è un sostituto del giudizio umano**: kappa 0,07, cioè un accordo appena sopra il caso.
  Dei 129 risultati che la regola considera rilevanti, i giudici ne confermano 39 (30%); dei 79 rilevanti per i
  giudici, la regola ne trova 39 (49%). Gli errori vanno in entrambe le direzioni: header uguali su valori che
  coincidono per caso (numeri, anni), e join veri con header diversi (`Replaced by`–`Manager`) o mancanti
  (`column_1`). P@10 di E5b misura quindi la somiglianza di schema, non la joinabilità; i suoi valori assoluti
  (0,49) sovrastimano la precisione giudicata in E5a (0,26).
- **Limiti:** header spesso generici (`Name`, `Year`) o mancanti (7,2% delle tabelle senza header,
  `results/stats/anomalies.csv`); soglia arbitraria (fissata prima); metrica proxy della rilevanza.

---

## Sintesi dei risultati (per le slide)

| Esperimento | Risultato chiave | Grafico |
|---|---|---|
| E1 | 12/12 test superati; MergeList = brute force = BooleanQuery su 24/24 query del toy | — |
| E2 | 200/200 query con top-10 identico al brute force (indice `p10`) | — |
| E3 | indice completo: p50 1,78 ms MergeList contro 1,01 ms Lucene, p95 38,68 contro 7,72 ms; latenza proporzionale ai posting letti | `results/e3/*.png` |
| E4 | da 10% a 100%: posting letti ×11, latenza media MergeList ×6, Lucene ×2,4; indice lineare fino a 672 MB | `results/e4/*.png` |
| E5a | P@10 0,263 (testuali 0,395, numeriche 0); MAP 0,399; giudizio unanime sul 68% dei risultati | — |
| E5b | P@10 0,493 su 500 query, ma il 94% dei rilevanti ha header identico; accordo con E5a 56,7%, kappa 0,07 | — |
