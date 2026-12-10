# Valutazione sperimentale

> Sezione 3 della presentazione (traccia: *valutazione sperimentale, con descrizione chiara e precisa di obiettivi
> e metriche di ciascun esperimento*). Obiettivi e procedure vengono da SPEC §7.2 e PLAN §8.
> Si aggiorna **alla fine di ogni esperimento**. Ogni risultato riporta comando, commit e file di origine.

## Ambiente

| Voce | Valore |
|---|---|
| Macchina | _da compilare (modello, CPU, RAM, disco)_ |
| Sistema operativo | macOS _versione_ |
| JVM | OpenJDK _versione esatta (target Java 17), opzioni -Xmx_ |
| Lucene | 9.12.1 (`mergelist/pom.xml`) |
| Seme casuale | 42 |

## Metriche (definizioni)

| Metrica | Definizione |
|---|---|
| Overlap | `|Q ∩ X|`: numero di valori distinti normalizzati in comune tra colonna query Q e colonna X |
| Coincidenza top-k | il top-k di MergeList ha la stessa sequenza di overlap del brute force (i pareggi possono cambiare l'id ma non l'overlap) |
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
- **Obiettivo:** confermare la correttezza su query reali.
- **Ipotesi:** 100% delle query con top-10 coincidente con il brute force.
- **Dati e parametri:** sottoinsieme 10%, 200 query casuali, k = 10, seme 42.
- **Metriche:** % di query con top-k coincidente.
- **Comando / commit / output:** _da compilare_ · `results/e2/`
- **Risultati:** _da compilare_
- **Interpretazione:** _da compilare_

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
