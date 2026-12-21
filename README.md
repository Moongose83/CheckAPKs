# Kontrola aplikací

Seznam známých závadných Android aplikací (`data/bad-apps.json`) a appka, která ho porovná s nainstalovanými aplikacemi. Seznam nainstalovaných aplikací se nikam neodesílá.

## Zprovoznění
1. Na GitHubu založ **veřejné** repository (např. `badapps`) a nahraj obsah této složky včetně skryté složky `.github`:
   `git init && git add . && git commit -m init && git branch -M main && git remote add origin https://github.com/TVUJ_UCET/badapps.git && git push -u origin main`
2. V záložce Actions povol workflows. Seznam se pak aktualizuje jednou denně.
   Pokud push z Actions selže, zapni Settings → Actions → General → Read and write permissions.
3. Do appky zadej `https://raw.githubusercontent.com/TVUJ_UCET/badapps/main/data/bad-apps.json` a dej „Aktualizovat seznam“.

## Přidání vlastní aplikace
Do `data/manual.json` přidej `{"package": "...", "name": "...", "category": "malware", "source": "odkaz na důkaz"}`.
Kategorie: `malware`, `spyware`, `stalkerware`, `watchware`, `infected` (poctivá aplikace, jejíž některá verze obsahovala škodlivý modul).

## Sestavení
`./build.sh` (potřebné balíčky jsou v komentáři skriptu), nebo v Actions spusť „Sestavení APK“.
Pro aktualizace appky musíš podepisovat stále stejným `debug.keystore`; Actions vytvoří pokaždé nový.

## Omezení
- Není to antivirus. Neshoda neznamená, že je telefon čistý.
- Porovnává se název balíčku (a certifikát u špionážních aplikací); autoři malwaru je mění.
- Pro Google Play je nutné obhájit oprávnění `QUERY_ALL_PACKAGES`.

## Zdroje dat
- [AssoEchap/stalkerware-indicators](https://github.com/AssoEchap/stalkerware-indicators), CC BY 4.0
- [mvt-project/mvt-indicators](https://github.com/mvt-project/mvt-indicators), MIT
- `data/manual.json`: odkaz na zdroj je u každé položky (Doctor Web, McAfee, Trend Micro, Zscaler, Zimperium). Doctor Web a Zimperium u svých repozitářů nemusí dávat volnou licenci; před zveřejněním ověř podmínky.

Názvy balíčků z těchto zdrojů jsou upravené do jednoho JSON.
