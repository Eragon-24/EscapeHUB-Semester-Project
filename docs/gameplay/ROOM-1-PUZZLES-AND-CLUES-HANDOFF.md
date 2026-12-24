# Room 1 puzzles and Room 2 clue handoff

## Room 1 puzzle implementations

Puzzle UI and validation live in Room 1. Walk close to the matching object and press **E** to focus its puzzle in the puzzle panel.

| Puzzle | Room 1 console | ID | Server answer / actions |
|---|---|---|---|
| 1 — Scientist notebook | Notebook on the bench | `element-sequence` | `1678`, from atomic numbers H, C, N, O. The UI links each element to Wikidata. |
| 2 — Wikimedia images | Old computer | `historical-images` | Wikimedia Commons images are fetched at runtime. Players order telescope 1608, Newcomen engine 1712, Babbage Difference Engine 1822, and ENIAC 1946; the last digits produce `8226`. |
| 4 — Electrical panel | Power console | `switch-sequence` | Four ordered actions: `switch-1`, `switch-3`, `switch-2`, `switch-4`. |
| 5 — Caesar message | Wall terminal | `caesar-secret` | `SECRET`, case-insensitive. |

The brief did not define Puzzle 3. These four IDs are on the Room 1 mission puzzle list. Clues are deliberately not displayed in Room 1.

## Room 2 clue handoff

The other room owner should add discoverable clue objects to Room 2 and expose these contents to the shared team journal or another shared evidence surface. Do not register these clue objects as puzzle definitions: the puzzle IDs above belong to Room 1.

| Room 1 puzzle | Clue content to add in Room 2 |
|---|---|
| `element-sequence` | The ordered element names: Hydrogen → Carbon → Nitrogen → Oxygen. The players look up atomic numbers in Wikidata. |
| `historical-images` | Identify the four canonical images: Hans Lippershey telescope, Newcomen atmospheric engine, Babbage Difference Engine, ENIAC. The Room 1 screen supplies the matching images and dates; sort oldest to newest. |
| `switch-sequence` | Symbol order Sun → Star → Moon → Lightning plus legend Sun=1, Moon=2, Star=3, Lightning=4. |
| `caesar-secret` | Ciphertext `VHFUHW` and a hint to use Caesar shift three letters backward. |

Puzzle 2 uses these canonical years: telescope 1608, Newcomen engine 1712, Difference Engine 1822, ENIAC 1946. Sources: [Oxford Cabinet on the telescope record](https://www.cabinet.ox.ac.uk/node/10904), [Science Museum on Newcomen](https://blog.sciencemuseum.org.uk/a-new-age/), [History of Science Museum on Babbage](https://www.hsm.ox.ac.uk/imagining-ai), and [Computer History Museum on ENIAC](https://www.computerhistory.org/tdih/February/).

## Three-player key puzzle and Room 1 doors

`triad-keys` requires three distinct players to activate stations physically. Press **Shift+E** at the experiment table, power console, and old computer, in that order. The server rejects an incorrect station order and counts distinct session usernames, so one player cannot satisfy the team requirement alone.

When all three actions are accepted, the server grants `STORAGE_KEY` and `OFFICE_KEY` to the shared inventory. Room 1 reads those authoritative shared keys and opens Door 2 (`door-left`, storage key) and Door 3 (`door-right`, office key) for every participant. The canvas door labels and shared door status update from the session state.
