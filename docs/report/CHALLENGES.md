# Sfide tecniche e metodologiche

> Sezione 2 della presentazione (traccia: *le sfide tecniche e metodologiche affrontate*).
> Una voce per sfida, compilata **quando la si affronta**, non a fine progetto.
> Ogni voce rimanda a decisioni (`DECISIONS.md`) ed evidenze (`results/`).

## Modello di una voce

```
### Cn — Titolo
- Tipo: tecnica | metodologica
- Fase: F?
- Problema: cosa rendeva la cosa difficile (con un esempio concreto dal dataset)
- Soluzione adottata: cosa abbiamo fatto
- Alternative considerate: …
- Evidenza: numero, grafico o test che mostra l'effetto (percorso in results/)
- Decisioni collegate: D?
```

## Sfide

### C1 — MergeList è molto più lento della ricerca nativa di Lucene
- Tipo: metodologica
- Fase: F4 (da completare in F6 con E3)
- Problema: la baseline `LuceneBooleanSearcher` (una `BooleanQuery` con una clausola a punteggio costante per
  valore, quindi score = overlap) restituisce gli stessi top-k di MergeList ma è più veloce, soprattutto su alcune
  query. Serve capire perché, per non presentare il confronto come "MergeList è scritto male" né come "Lucene
  approssima". Nota: una prima prova informale mostrava un distacco enorme, dovuto in gran parte a un difetto della
  nostra implementazione (l'esclusione della tabella costava ~44 ms fissi a query, vedi E3): corretto quello, il
  distacco reale è quello misurato in E3.
- Soluzione adottata: spiegare la differenza di algoritmo invece di modificare MergeList (che per definizione deve
  leggere tutte le posting list, CLAUDE.md):
  - MergeList procede un valore alla volta (*term-at-a-time*), legge **per intero** ogni posting list della query,
    conta tutti i candidati e solo alla fine ordina: costo proporzionale a Σ L(fᵢ);
  - Lucene procede un documento alla volta (*document-at-a-time*) e, chiedendo solo i primi k, usa il *pruning*
    (MaxScore): quando la classifica dei top-k è piena, le posting list che da sole non bastano a superare il
    punteggio minimo diventano "non essenziali", non vengono scorse per cercare candidati e interi gruppi di
    documenti vengono saltati; si ferma quando nessun documento rimasto può entrare nei top-k;
  - è la stessa idea di JOSIE, presentato nelle slide del corso come miglioramento di MergeList.
- Alternative considerate: ottimizzare MergeList con pruning (non ammesso: non sarebbe più MergeList);
  confrontare solo con il brute force (si perderebbe il confronto con un sistema reale).
- Evidenza: stessi risultati verificati da `LuceneBooleanSearcherTest` (esempio delle slide e 300 query casuali) e
  in tutte le misure di E3. Sull'indice completo (`results/e3/summary.csv`): mediana 1,78 ms MergeList contro 1,01 ms
  Lucene, ma p95 38,68 contro 7,72 ms; il distacco si concentra sulle query con pochi valori molto frequenti
  (fascia 1–10: in media 121.450 posting letti da MergeList), come mostra `results/e3/latency_vs_query_size.png`;
  la latenza di MergeList cresce con i posting letti (`results/e3/mergelist_latency_vs_postings.png`).
- Decisioni collegate: D2 (MergeList esplicito su `PostingsEnum`, `BooleanQuery` come baseline).

### C2 — Dati reali, dati sporchi
- Tipo: tecnica
- Fase: F1–F2 (lettura del dataset), emersa di nuovo in F7 (giudizi)
- Problema: le tabelle di Wikipedia non sono matrici pulite. 78.061 tabelle hanno celle di intestazione fuori dalla
  prima riga (righe di intestazione ripetute, righe di totali, nomi di riga nella prima colonna); 39.732 non hanno
  intestazione; 562 dichiarano in `maxDimensions` dimensioni diverse dalle celle presenti (fino a 28.999 colonne);
  5.074 hanno esattamente 100 righe (contro 136 con 99), probabile troncamento dell'estrazione. Nei valori restano
  residui di Wikipedia: `23x15px` (bandierine), nomi scritti due volte (`mršić, stankostanko mršić`), segnaposto `tbd`.
- Soluzione adottata: parser tollerante che ricostruisce le colonne dalle coordinate reali delle celle e conta ogni
  anomalia senza mai fermarsi (`results/stats/anomalies.csv`); scelte dichiarate e misurate (D13: celle mancanti non
  ricostruite, outlier non filtrati; D14: intestazioni fuori dalla prima riga scartate). Normalizzazione "media"
  uguale per indice e query; nessuna pulizia specifica per Wikipedia, per non cambiare indici e risultati già misurati.
- Alternative considerate: ricostruire la matrice da `maxDimensions` (inventa celle vuote); usare come valori le
  intestazioni della colonna 0 (recupera chiavi, ma va distinto da righe ripetute e totali); ripulire i residui di
  Wikipedia (lavoro futuro).
- Evidenza: `results/stats/anomalies.csv`, `results/stats/rows_distribution.csv`; effetti sui risultati in
  `results/e5a/judgments.csv` (query 12: 8 falsi positivi su 10 da `23x15px tbd`; query 17 e 18: join veri con
  overlap basso perché gli stessi nomi sono scritti in modi diversi).
- Decisioni collegate: D13, D14.

### C3 — Valutare l'efficacia senza una verità di riferimento
- Tipo: metodologica
- Fase: F7
- Problema: per il dataset non esiste un elenco di join "giusti". Serve un criterio di rilevanza che non dipenda dai
  risultati e che tre persone applichino allo stesso modo; una regola automatica (header simili) va a sua volta
  validata.
- Soluzione adottata: criterio fissato prima di vedere i risultati ("stessa entità e join che aggiunge attributi"),
  query scelte a caso con criterio dichiarato, tre giudici indipendenti e decisione a maggioranza, categorie dei falsi
  positivi fissate prima. Le regole emerse giudicando (valore specifico o di categoria; stesso template = tabelle
  unionabili, non joinabili; numeri che coincidono per caso) sono state scritte e condivise, ma non applicate da
  tutti allo stesso modo: sulle tabelle dello stesso template i giudici si sono divisi. La regola automatica di E5b
  è confrontata con i giudizi (accordo e kappa di Cohen).
- Alternative considerate: affidarsi solo alla regola sugli header (non validata); usare un LLM come giudice (da
  validare a sua volta contro il giudizio umano, lavoro futuro).
- Evidenza: `results/e5a/judgments.csv`; `results/e5b/results.csv` (il 94% dei risultati "rilevanti" per la regola ha
  un header identico, soprattutto `party`, `candidate`, `votes`). Giudizio unanime sul 68% dei 300 risultati
  (`results/e5a/summary.csv`); le query 3 e 13 (tabelle elettorali dello stesso template) hanno voti 2 a 1 su tutti
  i 20 risultati (`judgments.csv`). La regola sugli header concorda con i giudici sul 56,7% dei risultati, kappa di
  Cohen 0,072 (`results/e5b/agreement.csv`): non può sostituire il giudizio umano. Lezione: il criterio "stesso
  template" andava scritto prima, non scoperto durante il giudizio.
- Decisioni collegate: scheda E5a ed E5b in `EXPERIMENTS.md`.
