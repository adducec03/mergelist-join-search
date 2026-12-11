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
  | 200 | 200 (100%) | 200 (100%) | 9,9 ms | 66,0 ms |

  Fonte: `results/e2/summary.csv`.
- **Interpretazione:** l'ipotesi è confermata: su tutte le 200 query MergeList restituisce esattamente le stesse
  colonne, nello stesso ordine e con gli stessi overlap del brute force, che calcola l'overlap con ogni colonna senza
  usare l'indice. Insieme a E1 mostra che la lettura delle posting list, l'esclusione della tabella e l'ordinamento
  sono corretti.
- **Limiti / minacce alla validità:** query estratte da un solo indice (`p10`); le colonne con un solo valore (molto
  frequenti) sono query facili; i tempi non sono misure di efficienza affidabili (vedi E3).

## E3 — Efficienza
- **Obiettivo:** misurare il costo di indicizzazione e di query e confrontare MergeList con le baseline.
- **Ipotesi:** latenza di MergeList ~ lineare nei posting letti; BooleanQuery confrontabile; brute force di ordini di grandezza più lento.
- **Dati e parametri:** indice completo; 50 query per fascia di cardinalità (1–10, 11–50, 51–200, >200); 5 run di warm-up; k = 10; brute force solo sul 10%.
- **Metriche:** tempo di indicizzazione, dimensione indice, latenza (media, p50, p95), posting letti, candidati.
- **Comando / commit / output:** _da compilare_ · `results/e3/`
- **Risultati:** _da compilare_ (grafici: latenza vs |Q|, latenza vs posting letti)
- **Interpretazione:** _da compilare_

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
