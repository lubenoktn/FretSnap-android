# FretSnap

Android aplikácia na nahrávanie riffov z USB zvukovej karty (ToneX Plug). ToneX číta priamo
cez USB vlastným ovládačom (zvukový systém Androidu ho na niektorých telefónoch nepustí).
Nahrávky ukladá ako 24-bitové WAV do Hudba/FretSnap.
Do verzie 1.12 sa volala Riffy (meno už používa iná aplikácia).

Stiahnuť poslednú verziu: https://github.com/lubenoktn/FretSnap-android/releases/latest/download/FretSnap.apk
Aplikácia si nové vydania (GitHub Releases) kontroluje sama raz denne.

Nové vydanie: zvýšiť `versionCode` a `versionName` v `app/build.gradle`, zostaviť a

    gh release create v<verzia> FretSnap.apk --title "FretSnap <verzia>" --notes "…"

APK musí byť podpísané tým istým kľúčom (ladiaci kľúč tohto Macu, `~/.android/debug.keystore`),
inak sa nenainštaluje cez starú verziu.

Zostavenie (Mac, Homebrew: openjdk@17, android-commandlinetools):

    export JAVA_HOME=/opt/homebrew/opt/openjdk@17/libexec/openjdk.jdk/Contents/Home
    ./gradlew assembleRelease --project-cache-dir ~/.cache/riffy-gradle
    cp ~/.cache/riffy-build/app/outputs/apk/release/app-release.apk FretSnap.apk

Výstupy zostavenia idú do `~/.cache/riffy-build`, mimo plochy synchronizovanej cez iCloud
(ten v nich vytváral kópie súborov „(1)“, ktoré pokazili zostavenie).

Zvuky bicích (`app/src/main/res/raw/d_*.pcm`) sú zo súpravy
[Virtuosity Drums](https://github.com/sfzinstruments/virtuosity_drums) od Versilian Studios
(licencia CC0): pre každý nástroj zmiešané mikrofóny kopáka, rytmičáka a nad súpravou,
mono 48 kHz 16 bit.

Návod pre používateľa je v aplikácii (? na hlavnej obrazovke, alebo Nastavenia → Návod);
jeho text je v `app/src/main/assets/navod.html` (po anglicky `navod-en.html`). Pri zmene funkcií treba upraviť oba.

Aplikácia je po slovensky a po anglicky (Nastavenia → Jazyk, predvolene podľa telefónu). Texty sú
v `app/src/main/res/values/strings.xml` (angličtina) a `values-sk/strings.xml` (slovenčina); nový jazyk
je ďalší priečinok `values-xx`. Názvy štýlov bicích sa do riffov ukladajú po slovensky (`Drums.STYLES`),
na obrazovke sa ukazujú preložené (`Drums.NAMES`).

Sprievod: basa `res/raw/b*.pcm` je zo [Growlybass](https://github.com/sfzinstruments/karoryfer.growlybass)
(Karoryfer Samples, CC0), klavír `res/raw/p*.pcm` z [VCSL](https://github.com/sgossner/VCSL) – Kawai grand
(Versilian Studios, CC0). Číslo v názve je MIDI tón; ostatné tóny sa dopočítajú posunutím výšky.

### Solo guitar recordings

The app includes derivatives of guitar-electric A3, Ds4, A4 and Ds5 from
[Nicholaus P. Brosowsky's tonejs-instruments](https://github.com/nbrosowsky/tonejs-instruments/tree/master/samples/guitar-electric)
(original recordings by Karoryfer Samples), licensed under
[Creative Commons Attribution 3.0 Unported](https://creativecommons.org/licenses/by/3.0/).
The samples were trimmed, faded and converted to mono 24 kHz signed 16-bit little-endian PCM
(lead57, lead63, lead69 and lead75). Pitch, articulations and amplifier effects are processed locally.
