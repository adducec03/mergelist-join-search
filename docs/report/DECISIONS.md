# Registro delle decisioni

> Le scelte iniziali (D1–D9) sono riassunte in `docs/PLAN.md` §11 e non si ripetono qui.
> Qui si registrano, in ordine cronologico, le decisioni prese **durante** il lavoro (da D10 in poi):
> dettagli di implementazione, soglie, trattamento di casi particolari, cambi di rotta.
> Se una decisione cambia il PLAN, si aggiorna anche `docs/PLAN.md` §11; se tocca la SPEC, serve l'ok del gruppo.

## Modello di una voce

```
### Dn — Titolo (gg/mm/aaaa, fase F?)
- Contesto: cosa ha reso necessaria la scelta
- Decisione: cosa abbiamo scelto
- Alternative scartate: … e perché
- Effetto misurato: numero / grafico / test (percorso in results/), se c'è
- Collegamenti: sfida Cn (CHALLENGES.md), esperimento En (EXPERIMENTS.md)
```

## Decisioni

### D10 — Percorsi in un file di configurazione locale (09/12/2026, fase F0; semplificata il 10/12/2026)
- Contesto: il dataset estratto pesa ~15 GB e non sta nel repository; ogni membro lo tiene in un percorso diverso.
- Decisione: ognuno scrive i propri percorsi (`dataset.path`, `index.dir`) in `config.properties` nella radice del
  repository, non versionato; modello versionato: `config.example.properties`. La classe `Config` lo legge.
- Alternative scartate: dataset dentro `data/` (troppo pesante). Una prima versione con quattro livelli di precedenza
  (riga di comando, variabili d'ambiente, file, default) è stata tolta il 10/12: troppo complessa per l'uso reale.
- Effetto misurato: —
- Collegamenti: PLAN §2 "Configurazione", PLAN §11.

### D11 — Frequenza dei valori calcolata dall'indice (09/12/2026, fase F0)
- Contesto: la statistica sulla frequenza dei valori (lunghezza delle posting list) richiede di contare milioni di
  valori distinti su 43M celle.
- Decisione: le statistiche si dividono in `stats` (lettura del dataset) e `index-stats` (dall'indice Lucene,
  `docFreq` di ciascun termine del campo `values`), eseguito dopo F3.
- Alternative scartate: conteggio in memoria durante la lettura del dataset (memoria elevata, lavoro duplicato).
- Effetto misurato: —
- Collegamenti: PLAN §2 (pacchetto `stats`), PLAN §9 (`index-stats`).

### D12 — Maven, Java 17, Lucene 9.12.1 (10/12/2026, fase F0)
- Contesto: il progetto è stato inizializzato dal gruppo con Maven in `mergelist/` (Java 17, Lucene 9.12.1),
  mentre il PLAN prevedeva Gradle, Java 21 e Lucene 10.x.
- Decisione: si adottano le scelte del `pom.xml`; i documenti sono stati allineati. Aggiunte al pom le dipendenze
  previste (Jackson, XChart, JUnit 5) e i plugin surefire e shade (jar `target/mergelist.jar`).
- Alternative scartate: riportare il progetto a Gradle / Java 21 / Lucene 10.x.
- Effetto misurato: `mvn package` completato, `java -jar mergelist/target/mergelist.jar` si avvia.
  Le API usate da MergeList (`TermsEnum.seekExact`, `PostingsEnum`, `BooleanQuery`) sono presenti anche in Lucene 9.
- Collegamenti: PLAN §1, PLAN §11.

### D13 — Come si contano celle, colonne e valori nulli (10/12/2026, fase F1–F2)
- Contesto: servono righe e valori nulli per tabella (statistiche obbligatorie); il `Parser` restituiva solo le
  colonne con almeno un valore e non contava le celle.
- Decisione: `TableColumn` ha `cellCount` (celle non di header) e `nullCount` (di queste, quelle con testo vuoto);
  il `Parser` restituisce anche le colonne con sole celle vuote. Header = celle di header della riga 0.
  Le celle assenti dal file (celle unite o mancanti) non vengono ricostruite né contate. Le tabelle molto grandi
  non vengono filtrate.
- Alternative scartate: ricostruire la matrice completa da `maxDimensions` (più complesso, inventa celle vuote).
- Effetto misurato: 23.146 colonne senza valori ora contate (`results/stats/column_types.csv`); colonne massime
  1.000 invece delle 28.999 di `maxDimensions` (`results/stats/columns_distribution.csv`).
- Collegamenti: `docs/report/DATASET.md`.

### D14 — Celle header fuori dalla riga 0 scartate (11/12/2026, fase F2)
- Contesto: il conteggio delle anomalie (`results/stats/anomalies.csv`) mostra 884.710 celle header in righe
  successive alla 0, in 78.061 tabelle. Il `Parser` le scarta: non sono né header né valori della colonna.
  Da un controllo a campione sono soprattutto righe di header ripetute o su più livelli e righe riassuntive
  (es. `Win–Loss`), ma anche header di riga nella colonna 0 (es. tabelle `plainrowheaders`).
- Decisione: si mantiene lo scarto. Le righe di header ripetute e quelle riassuntive non sono dati; trattarle come
  valori aggiungerebbe valori frequenti e join casuali. Cambiare ora richiederebbe di ricostruire gli indici e
  ripetere E2–E4.
- Alternative scartate: usare come valori le celle header della colonna 0 (recupera le chiavi delle tabelle con
  header di riga, ma va distinto dagli altri casi).
- Effetto misurato: — (limite dichiarato nel report: alcune colonne chiave risultano più corte o vuote).
- Collegamenti: `docs/report/DATASET.md` (Anomalie), D13.
