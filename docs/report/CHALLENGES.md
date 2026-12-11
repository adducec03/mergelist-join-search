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
  valore, quindi score = overlap) restituisce gli stessi top-k di MergeList ma, in una prova preliminare sull'indice
  completo, è risultata molto più veloce. Serve capire perché, per non presentare il confronto come "MergeList è
  scritto male" né come "Lucene approssima".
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
- Evidenza: stessi risultati verificati da `LuceneBooleanSearcherTest` (esempio delle slide e 300 query casuali);
  tempi e posting letti: _da compilare_ con E3 (`results/e3/`).
- Decisioni collegate: D2 (MergeList esplicito su `PostingsEnum`, `BooleanQuery` come baseline).
