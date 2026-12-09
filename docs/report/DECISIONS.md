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

### D10 — Percorsi in configurazione esterna (09/12/2026, fase F0)
- Contesto: il dataset estratto pesa ~15 GB e non sta nel repository; ogni membro lo tiene in un percorso diverso.
- Decisione: i percorsi (`dataset.path`, `index.dir`, `sample.dir`, `results.dir`) si leggono con precedenza
  argomento CLI > variabile d'ambiente `JOINSEARCH_*` > `config.local.properties` (non versionato) > default.
  Modello versionato: `config.example.properties`.
- Alternative scartate: dataset dentro `data/` (troppo pesante, diverso per ciascuno); percorsi solo da argomenti
  (scomodo, comandi lunghi).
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
