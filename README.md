# AutoKit (CreatorS) – Fabric 1.21.4

Co 90 s (do zmiany): `/kit` → kit gracza (klata z kolczugi) → zielony barwnik w prawym dolnym rogu → shift-klik tylko perły kresu i koxy → zamknięcie GUI.

## Budowanie
Wrzuć cały folder do repo na GitHubie → zakładka Actions → workflow **build** → artefakt `autokit` (.jar). Wymaga Fabric API.

## Sterowanie
| Klawisz | Akcja |
|---|---|
| K | włącz / wyłącz |
| Numpad + | +15 s |
| Numpad - | -15 s |
| (nieprzypisany) | odbierz kit teraz |

Komendy: `/autokit`, `/autokit on|off`, `/autokit czas <sekundy>`, `/autokit dluzej <s>`, `/autokit krocej <s>`, `/autokit teraz`, `/autokit opoznienie <ticki>`, `/autokit hud`.
Ustawienia zapisują się w `config/autokit.json`.
