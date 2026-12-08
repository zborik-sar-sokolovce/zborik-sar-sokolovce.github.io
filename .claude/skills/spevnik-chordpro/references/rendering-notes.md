# Poznámky k zobrazeniu akordov

História chýb, ktoré sa už vyriešili – neopakovať.

## 1. Percentá nefungujú
Pôvodná verzia dávala akord ako `left:42%` nad samostatným riadkom textu. Pozícia v % sa počíta z inej
šírky než skutočná šírka slova, takže na inom zariadení/písme akordy "ujdú". Správne: akord je súčasťou
segmentu textu, ktorý sa nad ním má zobraziť:

```html
<div class="line"><span class="seg"><span class="chord">F</span>Dovoliť ti chcem</span> ...</div>
```

Pôvodná ručná verzia (`povodny-spevnik-rucny.html`) mala `.chord` ako `position:absolute` nad `.seg`
a `padding-top` na `.line`. Renderer v `index.html` má akord **v toku**: `.seg{display:inline-flex;flex-direction:column}`,
akord je prvý riadok stĺpca. Text bez akordu je tiež `.seg` s neviditeľným akordom (`.chord.ghost`), aby výška sedela.

## 2. Zmizli medzery medzi slovami
Biele znaky na konci obsahu inline-block elementu prehliadač orezáva. Zápis
`<span class="seg">zmocniť </span><span class="seg">sa</span>` teda zlepí "zmocniťsa".
Medzera musí byť **medzi** spanmi: `<span class="seg">zmocniť</span> <span class="seg">sa</span>`.
`ChordPro.renderLine` to robí automaticky (`lead`/`trail`).

## 3. Akordy sa prekrývajú s textom nad nimi (vyriešené)
Pri absolútne pozicovaných akordoch `padding-top` rezervuje miesto len nad prvým vizuálnym riadkom; keď sa riadok
zalomil, akordy druhého riadku prekryli text vyššie (v ručnej verzii sa to riešilo ručným delením riadkov).
Renderer to rieši akordom v toku (pozri bod 1). Cena: ak je akord širší ako text pod ním, text sa roztiahne.

## 4. Riadok len s akordmi
Nemá text, ku ktorému by sa akordy "pripli". Renderuje sa ako `.line.instr` s `.chord.chord-static`
(`position:static`), skrytý keď sú akordy vypnuté.

## 5. Akord za koncom riadku
`[G]` bez textu → `.seg` s `&nbsp;`; ak za ním nasleduje ďalší akord, má 4× `&nbsp;`, aby sa čipy neprekrývali.

## 6. Mobil
`<meta viewport ... viewport-fit=cover>`, `env(safe-area-inset-*)` na body a sticky lište, zoznam piesní v bočnom paneli
(pôvodne taby – horizontálny scroll ich skrýval, zalamovanie zas zaberalo tretinu obrazovky), farby cez CSS premenné + `prefers-color-scheme`.
`window.scrollTo({behavior:'instant'})` po prepnutí piesne.

## 7. Slovo s akordom v strede sa rozdelilo na dva riadky
`vyvo[A]lená` dávalo dva susedné `.seg` bez medzery; medzi dvoma inline-flex boxmi prehliadač smie zalomiť,
takže na mobile vyšlo „vyvo“ / „lená“. Riešenie: časť slova pred akordom a časť za ním idú do vlastných `.seg`
a obalia sa do `<span class="w">` (`display:inline-flex`), ktorý sa nezalomí. Ostatný text dielu zostáva v jednom
`.seg` ako predtým – rozdeliť **každé** slovo do vlastného `.seg` nie je dobré: krátke slovo pod akordom
(`[d]a s ňou`) by sa roztiahlo na šírku akordu a vznikli by veľké medzery.

## 8. `{column_break}` na mobile skryl zvyšok piesne
`.divider` má `break-before:column`. Na mobile je `.columns{columns:1}`, ale stále je to multi-column kontajner,
takže vynútený zlom vytvoril druhý stĺpec vpravo **mimo obrazovky** (bez horizontálneho scrollu ho nebolo vidno).
Riešenie: v `@media (max-width:640px)` je `.divider{display:none}` – na mobile sa zlom ignoruje, na desktope funguje.

Pozor aj na opačný extrém: text za časťou slova (`vyvo[A]lená pre spásy plán,`) musí ostať v tom istom `.seg`
ako `lená`. Ako samostatný `.seg` s neviditeľným akordom (`.chord.ghost`) by po zalomení na nový riadok
vytvoril prázdny riadok vo výške akordu.

## 9. Vyhľadávací input na iPhone
`font-size` inputu musí byť aspoň 16px, inak Safari pri fokuse priblíži celú stránku. Pri otvorení panela sa
input fokusuje len pri `(pointer:fine)` (myš) – na mobile by klávesnica hneď zakryla zoznam piesní.
