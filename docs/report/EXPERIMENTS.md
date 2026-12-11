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
- **Obiettivo:** verificare che MergeList restituisca esattamente i top-k attesi.
- **Ipotesi:** MergeList, brute force e BooleanQuery coincidono con i risultati calcolati a mano.
- **Dati e parametri:** `data/toy/` (~12 tabelle scritte a mano).
- **Metriche:** test superati / test totali; coincidenza top-k.
- **Casi limite:** overlap 0, pareggi, duplicati nella query, maiuscole/spazi, nulli, k > candidati, esclusione della tabella query.
- **Comando / commit / output:** `mvn -f mergelist/pom.xml test` · _hash_ · report JUnit
- **Risultati:** _da compilare_
- **Interpretazione:** _da compilare_

## E2 — Correttezza su dati reali
- **Obiettivo:** confermare che MergeList è corretto anche su query reali, non solo sui casi costruiti a mano.
- **Ipotesi:** 100% delle query con top-10 coincidente con il brute force (l'oracolo).
- **Dati e parametri:** indice `p10` (prime 55.027 tabelle, 234.545 colonne indicizzate); 200 colonne query estratte
  a caso dall'indice (seme 42, senza ripetizioni); k = 10; la tabella della query è esclusa dai risultati.
  Valori per query: da 1 a 108, mediana 6 (`results/e2/queries.csv`).
- **Metriche:** coincidenza top-k (metrica ufficiale) e top-k identico; tempo medio per query, solo indicativo
  (nessun warm-up: le misure di efficienza sono in E3).
- **Comando / commit / output:** `java -Xmx4g -jar mergelist/target/mergelist.jar bench e2` · commit: _da compilare
  dopo il commit_ · `results/e2/queries.csv` (una riga per query), `results/e2/summary.csv`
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
  _da compilare dopo il commit_ · `results/e3/measures.csv` (una riga per query e metodo), `results/e3/summary.csv`,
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
- **Obiettivo:** capire come crescono i costi con la dimensione del data lake.
- **Ipotesi:** tempo e dimensione dell'indice ~ lineari nel numero di tabelle; latenza in crescita con la lunghezza delle posting list.
- **Dati e parametri:** prime N tabelle: 10/25/50/100%; stesse query per tutte le taglie.
- **Metriche:** tempo di indicizzazione, dimensione indice, n. termini, latenza media.
- **Comando / commit / output:** _da compilare_ · `results/e4/`
- **Risultati:** _da compilare_
- **Interpretazione:** _da compilare_

## E5a — Efficacia (giudizio manuale)
- **Obiettivo:** stabilire se le colonne con overlap alto danno join sensati.
- **Criterio di rilevanza:** le due colonne denotano lo stesso tipo di entità e il join aggiunge attributi utili alla tabella query (fissato prima di vedere i risultati).
- **Dati e parametri:** 30 colonne query scelte a mano (criterio di scelta: _da compilare_), top-10, 3 giudici, decisione a maggioranza.
- **Metriche:** P@5, P@10, MAP; distribuzione delle categorie di falsi positivi.
- **Comando / commit / output:** _da compilare_ · `results/e5a/judgments.csv`
- **Risultati:** _da compilare_
- **Interpretazione:** _da compilare_

## E5b — Efficacia (metrica automatica)
- **Obiettivo:** stimare l'efficacia su un campione ampio senza giudizio manuale.
- **Criterio di rilevanza:** Jaccard sui token degli header ≥ 0.5 (fissato prima di vedere i risultati).
- **Dati e parametri:** 500 query casuali, seme 42, top-10.
- **Metriche:** P@5, P@10, MAP; concordanza con E5a sulle 30 query comuni.
- **Comando / commit / output:** _da compilare_ · `results/e5b/`
- **Risultati:** _da compilare_
- **Interpretazione:** _da compilare_

---

## Sintesi dei risultati (per le slide)

| Esperimento | Risultato chiave | Grafico |
|---|---|---|
| E1 | | |
| E2 | | |
| E3 | | |
| E4 | | |
| E5a | | |
| E5b | | |
