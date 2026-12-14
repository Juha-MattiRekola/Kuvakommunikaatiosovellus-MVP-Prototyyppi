# Projektiohjeet: Suomenkielinen AAC-kuvakommunikaatiosovellus (MVP)

## Yleiskuvaus ja tavoite
Tämä on suomenkielinen, maksuton ja kevyt Android-pohjainen AAC-kuvakommunikaatiosovelluksen MVP-prototyyppi 3–18-vuotiaille lapsille ja nuorille sekä heidän rinnakkaiskäyttäjilleen (huoltajat, opettajat, avustajat). Kaikki käyttöliittymätekstit, valikot ja virheilmoitukset kirjoitetaan selkeällä suomen kielellä (selkokielen periaatteita noudattaen).

## Teknologiapino ja modernit käytännöt (pakolliset)
- **Kieli:** Kotlin (Coroutines, StateFlow, Flow).
- **Käyttöliittymä:** 100 % Jetpack Compose + Material 3. EI XML-layouteja eikä Fragmentteja.
- **Arkkitehtuuri:** Yhden aktiviteetin periaate (`MainActivity`) + Navigation Compose + Googlen 3-kerrosmalli:
    1. `ui/` – Käyttöliittymäkerros (Compose-näkymät, `ViewModel`-tilanhaltijat, yksisuuntainen tiedonkulku / UDF `StateFlow`-tilalla).
    2. `domain/` tai `service/` – Toimintalogiikka- ja palvelukerros (ääni- ja palautepalvelu, syötteen- ja skannauksenhallinta, kamera/media, muokkaustilan hallinta).
    3. `data/` – Tietokerros (Repository-malli, Single Source of Truth, **offline-first**).
- **Tallennus:**
    - Rakenteellinen data: **Room (SQLite)** (käytä KSP:tä, älä KAPT:ia).
    - Sovellus- ja saavutettavuusasetukset: **Preferences DataStore**.
    - Mediatiedostot (symbolit, valokuvat, äänitteet): sovelluksen sisäinen tallennustila (`context.filesDir`); Roomiin tallennetaan vain suhteelliset tiedostopolut.
    - Varmuuskopiointi: **Storage Access Framework (SAF)** (ZIP-vienti/tuonti Google Driveen tai laitteen muistiin).
- **Kuvat ja kamera:** Coil 3 (tai Coil Compose) kuvien lataamiseen, CameraX kuvanottoon.
- **Ääni ja palaute:** Android `TextToSpeech` (suomi `Locale("fi", "FI")`), `MediaRecorder` / `MediaPlayer` omille äänitteille (rajaustuella `audio_start_ms`–`audio_end_ms`), `AudioFocusRequest` (API 26+) muiden äänien vaimentamiseen, sekä haptinen palaute (`HapticFeedback` / `Vibrator`).
- **Riippuvuudet:** Käytä `gradle/libs.versions.toml` -versioluetteloa.

## Room-tietokannan rakenne (4 päätaulua)
Noudata täsmälleen seuraavaa tietomallia:
1. `Kansio` (`kansio`): `id` (PK), `parent_id` (FK -> `kansio.id`, nullable juuritasolla), `title`, `audio_path`, `audio_start_ms`, `audio_end_ms`, `bg_color`, `text_color`, `page_type` (`"GRID"` tai `"VSD"`), `vsd_bg_path`, `sort_order`, `is_deleted` (soft delete).
2. `Kuvakortti` (`kuvakortti`): `id` (PK), `folder_id` (FK -> `kansio.id`), `label`, `speech_text`, `audio_path`, `audio_start_ms`, `audio_end_ms`, `audio_volume`, `speech_rate`, `speech_pitch`, `bg_color`, `border_color`, `text_color`, `is_core_word`, `word_forms`, `sort_order`, `is_deleted` (soft delete).
3. `Kuvaresurssi` (`kuvaresurssi`): `id` (PK), `folder_id` (FK -> `kansio.id`, nullable), `card_id` (FK -> `kuvakortti.id`, nullable), `image_path`, `scale`, `offset_x`, `offset_y`, `sort_order`. (Yksi tietue liittyy aina joko kansioon tai kuvakorttiin.)
4. `Vsd_hotspot` (`vsd_hotspot`): `id` (PK), `folder_id` (FK -> `kansio.id`), `target_id` (FK -> `kansio.id`, nullable), `label`, `audio_path`, `shape_type` (`"RECT"`, `"CIRCLE"`, `"POLYGON"`; myös `"RECTANGLE"` ja `"FREEFORM"`), `coords_json`, `show_outline`, `scan_index`, `is_deleted` (soft delete), `word_forms` (nullable; sama taivutusmuotojen ja tavutuksen JSON kuin kuvakortilla). Room-versio 2 käyttää tietoja säilyttävää migraatiota 1 → 2. ZIP-arkiston versio säilyy 1:nä, ja vanhan arkiston puuttuva `word_forms` luetaan tyhjänä.

## Keskeiset toiminnalliset ja saavutettavuusvaatimukset (MVP)
- **Kaksi eristettyä tilaa:** Häiriötön **käyttötila** lapselle ja suojattu **muokkaustila** aikuiselle (suojaus: esim. PIN-koodi / kertolasku / kolmen sormen pyyhkäisy).
- **Saavutettavuus (WCAG 2.2 & Android Accessibility):**
    - Kaikkien kosketuskohteiden vähimmäiskoko **≥ 48 x 48 dp** (kuvakortit ja pääpainikkeet selvästi suurempia).
    - Kontrastisuhde vähintään **3:1** (tekstiväri lasketaan tarvittaessa automaattisesti taustaväristä).
    - Käytä Compose `Modifier.semantics` -määrityksiä (TalkBack- ja kytkinohjaustuki).
    - Pyyhkäisyeleille aina vaihtoehtoiset nuolipainikkeet asetuksista.
    - Käyttötilassa: säädettävä painalluksen vähimmäiskesto, tuplapainalluksen estoaika (debounce) ja päällekkäispainallusten esto. Muokkaustilassa nämä viiveet ohitetaan.
- **Käyttötila:**
    - Responsiivinen pysty- ja vaaka-asennossa (ei pakotettua vaakatilaa).
    - Kansiot (kansion välilehtimuoto) ja kuvakortit (pyöristetty kortti) erottuvat visuaalisesti; kuvan mittasuhde 1:1.
    - Kolminkertainen palaute: hetkellinen suurennus (säädettävä nopeus), haptinen värinä, puhe/äänite äänifokuksella.
    - Asetuksista näytettävä/piilotettava viestipalkki: korttien ketjutus, koko lauseen toisto palkkia koskettamalla, viimeisimmän poisto, tyhjennys ja **180° kääntö** keskustelukumppanille.
    - Navigaatio- ja ydinsanapalkki (sijainti asetettavissa: ala/ylä/vasen/oikea): koti, kuvallinen kategoriahaku, enintään 6 ydinsanaa (esim. Kyllä, Ei, Tarvitsen apua, Tein virheen), kontekstitietoinen kelluva takaisin-painike myös tilannekuvasivuilla.
- **Muokkaustila:**
    - Kelluva `+`-painike uuden kansion/kortin luontiin (sisäinen symbolikirjasto, galleria, kamera + tarkistus + nipistys/raahauskohdistus).
    - Kortin muokkaus tuplapainalluksella, reaaliaikainen esikatselu, automaattitallennus takaisin-painikkeella, peruutus punaisella rastilla.
    - Pehmeä poisto (`is_deleted = true`) erillisessä **Poista**-tilassa napauttamalla valitut kohteet ja vahvistamalla poisto; moniportainen **Kumoa**-toiminto. Pitkä painallus normaalitilassa aloittaa vain muokkausvalinnan.
- **Aloitussanasto:** Esitäytä Room-tietokanta ensimmäisellä käynnistyksellä valmiilla perussanastolla (muutama kansio ja ydinsanat), jotta sovellus on heti käyttövalmis.