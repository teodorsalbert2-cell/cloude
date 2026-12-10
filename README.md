# 🌊 Powódź – datapack do Minecraft 1.21+

Woda stopniowo podnosi się w całym świecie (wokół wszystkich graczy w Overworldzie), towarzyszy jej burza.

## Instalacja
1. Pobierz `powodz.zip` (albo skopiuj folder `powodz`).
2. Wrzuć do `.minecraft/saves/<twój_świat>/datapacks/`.
3. W grze wpisz `/reload` (potrzebne cheaty / uprawnienia OP).

## Komendy
| Komenda | Działanie |
|---|---|
| `/function powodz:start` | start powodzi od poziomu Twoich stóp |
| `/function powodz:auto` | **tryb pogodowy** – włącz/wyłącz (patrz niżej) |
| `/function powodz:stop` | zatrzymanie podnoszenia wody |
| `/function powodz:wznow` | wznowienie od obecnego poziomu |
| `/function powodz:szybciej` / `wolniej` | 2× szybciej / wolniej |
| `/function powodz:osusz` | usuwa wodę powodziową wokół Ciebie |
| `/function powodz:reset` | ustawienia domyślne |
| `/function powodz:pomoc` | lista komend w grze |

## 🌧 Tryb pogodowy (`/function powodz:auto`)
Powódź zależy od pogody (poziom bazowy = Twoje Y w chwili włączenia):
- **deszcz** – woda rośnie o 1 blok co `#predkosc` ticków,
- **burza** – woda rośnie 2× szybciej,
- **brak opadów** – woda powoli opada, aż wróci do poziomu bazowego.

Pogodę można wymusić: `/weather rain`, `/weather thunder`, `/weather clear`.
Woda opada tylko w promieniu `#promien` od graczy – w dalszych, niewczytanych miejscach może zostać.

## Ustawienia
`/scoreboard players set <nazwa> powodz <wartość>`

| Nazwa | Domyślnie | Opis |
|---|---|---|
| `#predkosc` | 200 | co ile ticków woda rośnie o 1 blok (20 = 1 s) |
| `#max` | 200 | maksymalny poziom wody (Y) |
| `#promien` | 32 | promień zalewania wokół gracza (max 48) |
| `#poziom` | – | obecny poziom wody (można zmienić ręcznie) |

## Jak to działa
Co `#predkosc` ticków poziom rośnie o 1, a co 2 sekundy datapack wypełnia wodą powietrze, trawę, kwiaty itp.
w kwadracie wokół każdego gracza (3 najwyższe warstwy powodzi). Dzięki temu woda pojawia się też tam,
gdzie gracz dopiero dojdzie. Bloki stałe nie są niszczone.

---

# 🌧 Plugin „Powódź” (Paper / Purpur 1.21.4 – 1.21.11) – prawdziwa fizyka wody

Pliki: `Powodz-2.0.0-mc1.21.4.jar` i `Powodz-2.0.0-mc1.21.11.jar` (kod w `powodz-plugin/`).
Oba działają tak samo; weź ten, który pasuje do wersji serwera.

## Instalacja
1. Wrzuć jar do folderu `plugins/` serwera Paper albo Purpur (Java 21).
2. Uruchom serwer – powstanie `plugins/Powodz/config.yml`.
3. Gracze **nie** potrzebują żadnego moda.

## Co robi
- **Woda jest skończona** – ma 8 warstw (po 1/8 bloku). Nie tworzy się z niczego; spływa w dół i wyrównuje się na boki.
- **Deszcz** dolewa po 1/8 bloku w losowych miejscach wokół graczy (tam, gdzie pada – nie na pustyni i nie w śniegu), **burza 3× więcej**.
- **Słońce** – cienkie warstwy powoli parują (morza i jeziora zostają).
- **Kanały** – woda sama szuka spadku do 6 bloków i spływa do rowów.
- **Odpływ** – woskowana miedziana krata o nazwie „Odpływ”. Połyka wodę, która na niego spłynie. Postaw go na dnie kanału.
  Crafting: kraty żelazne w rogach + lej na środku → 2 odpływy (albo `/powodz odplyw`).
  Zwykłe miedziane kraty nie są odpływami. Odpływ jest odporny na wybuchy i nie da się go przesunąć tłokiem.
- **Błotnista rzeka** – podczas burzy na powierzchni rzek unoszą się brązowe drobinki błota.
- **Erozja (tylko przy rzekach)** – podczas burzy woda wypłukuje brzegi (ziemia, piasek, żwir) i porywa
  kawałki domów (deski, drewno, szkło, drzwi, płoty, wełna, pochodnie…). Bloki wypadają jako przedmioty
  i płyną z nurtem rzeki. Kamień, cegły i beton są odporne.

![Erozja](zrzut-erozja.png)

## Komendy (`/powodz`, uprawnienie `powodz.admin`, domyślnie OP)
| Komenda | Działanie |
|---|---|
| `/powodz` lub `/powodz pomoc` | lista komend |
| `/powodz status` | ustawienia, pogoda, ile wody czeka na przeliczenie, ile odpływów |
| `/powodz burza [sekundy]` | wielka burza: woda rośnie 3×, błoto, erozja |
| `/powodz deszcz [sekundy]` | zwykły deszcz |
| `/powodz slonce [sekundy]` | koniec opadów – woda paruje |
| `/powodz sila <krople>` | siła deszczu (domyślnie 8) |
| `/powodz erozja <siła>` / `wylacz` | siła porywania bloków przy rzece (domyślnie 10) |
| `/powodz bloto burza\|zawsze\|nigdy` | kiedy rzeka jest błotnista |
| `/powodz parowanie <ile>` | parowanie przy słońcu (domyślnie 2) |
| `/powodz promien <bloki>` | zasięg deszczu i erozji wokół gracza |
| `/powodz fizyka wlacz\|wylacz` | skończona fizyka wody |
| `/powodz osusz [promień]` | usuwa całą wodę powyżej poziomu morza wokół Ciebie |
| `/powodz odplyw [ilość] [gracz]` | daje odpływy |
| `/powodz przeladuj` | wczytuje ponownie `config.yml` |

Komendy zapisują zmiany w `config.yml`. Tam jest też `limit-na-tick` (ile bloków wody plugin przelicza
na tick – ochrona przed lagiem) i `swiaty` (w których światach działa deszcz i erozja; pusta lista = wszystkie).

⚠ Uwaga: z włączoną fizyką woda z wiadra rozlewa się w cienką kałużę (nie ma nieskończonych źródeł).

## Budowanie
```bash
cd powodz-plugin && ./gradlew build && ./gradlew build -Pmc=1.21.11
```
Jary trafiają do `powodz-plugin/build/libs/`.
