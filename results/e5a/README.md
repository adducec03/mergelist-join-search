# E5a — Istruzioni per i giudici

File da compilare: `judgments.csv` (300 righe = 30 query × top-10 di MergeList sull'indice completo).
Generato con `java -jar mergelist/target/mergelist.jar eval e5a-prepare`; **non rigenerarlo** dopo aver iniziato a giudicare.

## Cosa contiene ogni riga

| Colonne | Significato |
|---|---|
| `query_no`, `query_type`, `query_page`, `query_header`, `query_values`, `query_sample` | la colonna query: pagina Wikipedia, header, n. valori, primi 5 valori |
| `rank`, `result_page`, `result_header`, `overlap` | il risultato: posizione, pagina, header, valori in comune |
| `shared_sample` | i primi 5 valori in comune (in ordine alfabetico) |
| `giudice1`, `giudice2`, `giudice3` | **da compilare**: ognuno la propria colonna |
| `categoria_fp` | **da compilare insieme** alla fine, solo per i risultati con maggioranza 0 |

I valori sono già normalizzati (minuscolo). I prefissi tipo `23x15px` sono residui delle bandierine di Wikipedia.

## Come giudicare

Scrivi **1** se le due colonne denotano **lo stesso tipo di entità** e il join **aggiunge attributi utili** alla
tabella query; altrimenti **0**. Nel dubbio apri la pagina: `https://en.wikipedia.org/wiki/<result_page>`.

Esempi:
- query "Recreation area" (parchi di Calgary), risultato "Venue" di un tour musicale con in comune `fort calgary` → **0**
- query anni di una lista di All-Star, risultato anni di un torneo di tennis → **0** (in comune solo gli anni)
- query nomi di città, risultato nomi di città con popolazione e regione → **1**

## Categorie di falso positivo (`categoria_fp`)

| Codice | Categoria |
|---|---|
| N | valori in comune numerici, anni o date |
| G | valori generici, di formato o di servizio (`majority`, `swing`, `conservative`, punteggi `1–0`) |
| E | stesso valore ma tipo di entità diverso |
| D | stessa entità ma il join non aggiunge nulla (tabella duplicata o quasi) |
| A | altro |

## Dopo

Si può salvare da Excel/Numbers/Google Sheets in CSV (virgola o punto e virgola), mantenendo nome e colonne.
Poi: `java -jar mergelist/target/mergelist.jar eval e5a` → `per_query.csv`, `summary.csv`, `fp_categories.csv`.
Il comando si ferma se trova un giudizio mancante o diverso da 0/1, indicando la riga.
