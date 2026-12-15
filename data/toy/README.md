# Dataset giocattolo (`data/toy/tables.json`)

Piccolo dataset costruito a mano per verificare la correttezza di MergeList senza usare il dataset completo (~15 GB).
Ha lo stesso formato del dataset "tables" di Mentor: **JSON Lines**, un oggetto per riga, con i campi `_id`, `id`,
`cells[]` (con `Coordinates`, `cleanedText`, `isHeader`, `type`), `referenceContext`, `headersCleaned`, ecc.

## Contenuto

15 tabelle, 24 colonne. Medie sulla struttura del file: 8,33 righe per tabella (intestazione inclusa),
1,6 colonne, 0,27 celle vuote.

| Tabella | Colonne | A cosa serve |
|---|---|---|
| `Toy_Cities` | `city`, `region`, `sede_legale` | **tabella di query**; `city` ha 8 valori distinti più un duplicato (`roma`); `sede_legale` è uguale a `city` |
| `Toy_CitiesNear` | `city`, `abitanti` | overlap 7 |
| `Toy_Cities5` | `citta` | overlap 5 |
| `Toy_Municipalities` | `comune`, `codice` | 34 valori, overlap 4: overlap alto ma Jaccard basso |
| `Toy_Regions` | `regione`, `capoluogo` | `capoluogo` ha overlap 4 con `city`; `regione` ha overlap 4 con `region` |
| `Toy_Capitals`, `Toy_Fairs`, `Toy_Messy` | 1 colonna | tre pari merito a 3 |
| `Toy_Sparse` | `city`, `note` | celle `EMPTY` e celle assenti: overlap 2 |
| `Toy_OneRow` | `city` | tabella con una sola riga: overlap 1 |
| `Toy_RegionsSmall` | `regione` | overlap 2 con `region` |
| `Toy_Fruit`, `Toy_Years` | | nessun valore in comune con le città |
| `Toy_Ghost` | `luogo` | usata come query, non deve dare risultati |
| `Toy_Languages` | `Number`, `Arabic`, `Coptic` | stranezze del formato originale: cella `HEADER` nel corpo, `innerHTML` con `<i>`, cella assente |

## Casi coperti

- **Ordinamento e pari merito:** a parità di overlap vince il docId più basso (ordine del file: tabella, poi colonna).
- **Esclusione della tabella della query:** `Toy_Cities.sede_legale` avrebbe overlap 8 ma non deve comparire.
- **Insiemi di valori distinti:** il duplicato `roma` non aumenta |Q|, che resta 8.
- **Normalizzazione:** `Toy_Messy` contiene `ROMA`, `" roma "`, `Roma`, `MILANO`, `milano`, `"Torino "`. Dopo trim e minuscolo i valori distinti sono 3.
- **Valori vuoti:** non contano come valori.
- **Nessun match:** la query `Toy_Ghost` restituisce una lista vuota.

## Risultati attesi

Query `Toy_Cities`, colonna `city` (|Q| = 8), **k = 5**:

| # | Colonna | Overlap |
|---|---|---|
| 1 | `Toy_CitiesNear.city` | 7 |
| 2 | `Toy_Cities5.citta` | 5 |
| 3 | `Toy_Municipalities.comune` | 4 |
| 4 | `Toy_Regions.capoluogo` | 4 |
| 5 | `Toy_Capitals.capoluogo` | 3 |

Con k più grande seguono `Toy_Fairs.sede` (3), `Toy_Messy.city` (3), `Toy_Sparse.city` (2), `Toy_OneRow.city` (1).

Altre query:

- `Toy_Cities`, colonna `region`: `Toy_Regions.regione` (4), `Toy_RegionsSmall.regione` (2).
- `Toy_Messy`, colonna `city` (|Q| = 3): a 3 `Toy_Cities.city`, `Toy_Cities.sede_legale`, `Toy_CitiesNear.city`, `Toy_Cities5.citta`, `Toy_Capitals.capoluogo`, `Toy_Regions.capoluogo`; poi `Toy_Fairs.sede`, `Toy_Municipalities.comune`, `Toy_Sparse.city` a 2; `Toy_OneRow.city` a 1.
- `Toy_Ghost`: nessun risultato.

## Ipotesi dei risultati attesi

Il valore di una cella è `cleanedText`; le intestazioni non sono valori; la normalizzazione è trim più minuscolo.
Se il `Normalizer` fa altro, i numeri vanno ricalcolati.

## Uso

```properties
# config.properties
dataset.path = data/toy/tables.json
```

```bash
java -jar mergelist/target/mergelist.jar index full
java -jar mergelist/target/mergelist.jar search full "http://dbpedia.org/resource/Toy_Cities?dbpv=2016-10&nif=table&ref=7_1" 0 5
```