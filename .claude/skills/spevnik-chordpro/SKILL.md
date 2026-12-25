---
name: spevnik-chordpro
description: Spevník (songbook) webapp, ktorá načíta piesne vo formáte ChordPro (.cho) z priečinka a zobrazí ich na mobile - hamburger menu s vyhľadávaním piesní, prepínač Akordy pre gitaristu, odznak Capo. Použi, keď používateľ pridáva, upravuje alebo opravuje piesne/akordy v spevníku, rieši zobrazenie akordov nad textom (prekrývanie, medzery, zalamovanie), chce build samostatného spevnik.html, transpozíciu, alebo ďalší vývoj renderera. Songbook renderer for ChordPro files; use for adding songs, fixing chord alignment, transposing, building the standalone HTML.
---

# Spevník z ChordPro súborov

Webappka (jeden `index.html`, bez závislostí), ktorá zobrazuje piesne z priečinka `songs/*.cho`
rovnako ako pôvodný ručne písaný spevník (`assets/povodny-spevnik-rucny.html`):

- hore jeden riadok: ☰ (zľava sa vysunie zoznam piesní s vyhľadávaním), názov aktuálnej piesne, Akordy, A− / A+,
- vyhľadávanie ignoruje diakritiku a veľkosť písmen (`kralovna` nájde „Kráľovná“), hľadá v názve aj texte;
  zhody v názve sú prvé, pri zhode v texte sa ukáže riadok; Enter otvorí prvý výsledok, Esc zavrie panel,
- vždy sa zobrazuje len aktívna pieseň,
- spevák nechá akordy vypnuté, gitarista si zapne prepínač **Akordy** (zapamätá sa v localStorage),
- pri zapnutých akordoch sa ukáže aj odznak **Capo N** (zoznam použitých akordov sa zámerne nezobrazuje),
- refrén = béžový blok so zlatým pruhom vľavo, bridge = modrý blok, sloha bez pozadia; nadpis sekcie (1., Ref., Bridge) navrchu,
- tlačidlá **A− / A+** (len pri zapnutých akordoch) menia veľkosť akordov (5 stupňov, zapamätá sa v localStorage),
- tlač / PDF: vytlačí sa len aktívna pieseň bez lišty, vždy svetlé farby; `?akordy=1` / `?akordy=0` v adrese zapne/vypne akordy bez uloženia,
- svetlý/tmavý režim, safe-area pre iPhone, 2 stĺpce na desktope a 1 stĺpec na mobile.

## Štruktúra

```
<projekt>/
  piesne/*.cho                              piesne, poradie v menu = poradie podľa názvu súboru (01-, 02-, ...)
  udalosti/*.txt                            udalosti (omše...) s playlistom piesní, nepovinné
  index.html                                výstup buildu (samostatný, piesne vložené) = GitHub Pages
  .claude/skills/spevnik-chordpro/
    assets/index.html                       renderer (parser + CSS + app) – šablóna
    scripts/Build.java                      build + lint + vývojový server (Java 17+, bez kompilácie)
```

Piesne projektu sú v `piesne/` mimo skillu. Šablóna sa berie vždy zo skillu (`index.html` v koreni je výstup).
Projekt = git repo https://github.com/zborik-sar-sokolovce/zborik-sar-sokolovce.github.io → po push je web
na https://zborik-sar-sokolovce.github.io/ (asi o minútu).

## Typický postup (príkazy z koreňa projektu)

1. Pridať pieseň = nový súbor `piesne/NN-nazov.cho` (ChordPro, UTF-8).
2. `java .claude/skills/spevnik-chordpro/scripts/Build.java` – prekontroluje riadky (upozorní na príliš
   dlhé) a vytvorí samostatný `index.html` (funguje offline, aj otvorený z disku).
   Voľby: `--songs DIR`, `--events DIR`, `--template FILE`, `--out FILE`.
3. Vývoj: `java .claude/skills/spevnik-chordpro/scripts/Build.java --serve` (voliteľne `--port 8000`)
   a otvoriť `http://localhost:8000/` – každý refresh postaví stránku nanovo z aktuálnych `.cho`.
   S `--lan` počúva aj v lokálnej sieti a vypíše adresu pre telefón v rovnakej Wi-Fi (VPN rozhrania vynechá).
4. Zverejnenie: commit + push (`index.html` aj zdrojové `.cho`/udalosti).
5. PDF jednej piesne (adresa `#nazov-piesne`, staré `#s7` tiež funguje), Chrome bez okna – po zápise PDF sa niekedy neukončí, treba ho zastaviť:
   ```
   "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome" --headless=new --no-pdf-header-footer \
     --print-to-pdf="$PWD/pdf/07-nech-nas-chrani.pdf" "file://$PWD/index.html?akordy=1#nech-nas-chrani"
   ```
   Na telefóne: otvoriť pieseň → Zdieľať → Tlačiť → uložiť ako PDF.

## Udalosti (úvod, menu Udalosti)

Úvodná stránka (adresa bez `#`) ukazuje najbližšie udalosti (dátum ≥ dnes, s playlistom) a zoznam
minulých. Udalosť = súbor `udalosti/RRRR-MM-DD-nazov.txt`:

```
{title: Nepoškvrnené počatie Preblahoslavenej Panny Márie}
{date: 2026-12-08}              bez dátumu = medzi najbližšími, na konci
{time: 18:00}                 voliteľné
{comment: Spieva zbor SAR}    voliteľné, poznámka pod názvom

Vstup:
Oceány
Prijímanie:
Nech nás chráni
Dovoliť ti chcem
```

- `Časť omše:` (riadok končiaci dvojbodkou, alebo `{part: ...}`) = nadpis časti; pod ňou ľubovoľný počet piesní.
- Pieseň sa hľadá podľa názvu alebo súboru, bez ohľadu na diakritiku (`Nech nas chrani`, `07-nech-nas-chrani`).
  Build vypíše `POZOR`, ak pieseň nenájde alebo je zlý dátum.
- Adresy: `#udalost/<datum-nazov>`, `#<nazov-piesne>`. Pieseň otvorená z udalosti má lištu
  `← udalosť · časť · 2/5 ‹ ›` na prechod medzi piesňami playlistu.

## ChordPro konvencie v tomto projekte

Akord je `[X]` priamo pred slabikou/slovom, nad ktorým sa má zobraziť.

| Zápis | Význam |
|---|---|
| `{title: ...}` | názov (zoznam piesní, lišta, nadpis aj adresa `#nazov-piesne`) |
| `{key: E}` | tónina, len informácia v súbore (nezobrazuje sa) |
| `{youtube: https://...}` | nenápadný odkaz „▶ Nahrávka“ pod nadpisom, otvorí video v novom okne |
| `{artist:}` `{album:}` `{composer:}` `{tag:}` | meta riadok pod nadpisom (🎤 💿 ✍️ 🏷) |
| `{capo: 2}` | odznak "Capo 2" pod nadpisom (len pri zapnutých akordoch) |
| `{comment: ...}` hneď pod `{title}` (bez prázdneho riadku) | poznámka v meta riadku (napr. `orig. in A`) |
| `{comment: ...}` po prázdnom riadku | malý popisok sekcie (napr. Predohra); ak po ňom nasleduje riadok len s akordmi, skrýva sa spolu s ním, keď sú akordy vypnuté (okrem popisku s „Brumendo“, ten vidno vždy) |
| prázdny riadok | nová sekcia (medzera, nelámu sa naprieč stĺpcami) |
| `{start_of_chorus}` / `{end_of_chorus}` | podfarbený blok s pruhom vľavo (`bridge` modrý; `verse` bez pozadia) |
| `{start_of_verse: 1.}`, `{start_of_chorus: Ref.}`, `{start_of_bridge: Bridge}` | popisok sa zobrazí ako malý nadpis nad sekciou (čísla slôh/„Ref.“ nepíš do textu) |
| `{chorus}` / `{chorus: Ref.}` | „zopakuj refrén“ – na tomto mieste sa zobrazí celý posledný refrén aj s akordmi, text nekopíruj |
| `{verse: 2.}` / `{bridge: Bridge}` | zopakuje celú slohu/bridge s rovnakým popiskom, aký je v `{start_of_verse: 2.}`; vlastné rozšírenie, iné ChordPro aplikácie ho nepoznajú |
| `{column_break}` | vynúti začiatok nového stĺpca na desktope (na mobile sa ignoruje) |
| `{x_hidden: 1}` | pieseň zostane v priečinku, ale nezobrazí sa v menu |
| riadok len s akordmi `[C][F][G]` | predohra/medzihra, zobrazí sa len keď sú akordy zapnuté |
| akord bez textu na konci `... tvár. [C7]` | akord za koncom riadku (drží šírku, aby sa čipy neprekrývali) |
| `# ...` | komentár súboru, ignoruje sa |

Notácia akordov: mol `Am`, `F#m`, `C#m` (nie `a`, `fis`, `Ami`); `B` a `H` po slovensky (`B` = B♭, `H`);
zjednodušene bez sus, septím a lomeného basu. Akordy sa zobrazujú presne tak, ako sú napísané; žiadna automatická úprava.

## Dôležité pasce (prečítaj `references/rendering-notes.md` pred zmenou CSS/renderera)

- `.seg` je `inline-flex` stĺpec. **Medzera na konci takéhoto boxu sa orezáva** →
  renderer ju vždy vypíše mimo spanu. Nerozbi to.
- Akordy sú **v toku** (každý `.seg` je stĺpec: akord nad textom), takže zalomenie dlhého riadku je bezpečné –
  každý vizuálny riadok má akordy nad správnym textom. Dlhé riadky netreba ručne deliť.
- Cena za to: ak je akord širší ako text pod ním (`[F]si`), text sa o kúsok roztiahne.
- Pri transpozícii nezabudni na `{capo}`.

## Nápady na pokračovanie

- Transpozícia (tlačidlá −/+ a prepočet akordov v anglickej notácii, capo).
- Automatické delenie dlhých riadkov podľa šírky obrazovky (namiesto ručného delenia v `.cho`).
- Offline PWA (manifest + service worker) a vyhľadávanie v piesňach.
- Tlač/PDF s akordmi nad textom, režim "veľké písmo" pre pódium, automatické skrolovanie.
- Podpora `{start_of_grid}` a ďalších ChordPro direktív, import z textu "akordy nad riadkom".
